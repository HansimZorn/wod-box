package com.hansimzorn.wodbox

import kotlinx.serialization.Serializable
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

enum class Sort(val label: String) { DURATION("Dauer"), NAME("Name") }

/** Alles außer „Mein Equipment“, das dauerhaft gespeichert ist. Leere Menge heißt: egal. */
@Serializable
data class Filter(
    val times: Set<TimeBucket> = emptySet(),
    val withSubstitute: Boolean = false,
    val focus: Set<Focus> = emptySet(),
    val types: Set<WodType> = emptySet(),
    val categories: Set<Category> = emptySet(),
    val participants: Set<Int> = emptySet(),
    val query: String = "",
    val sort: Sort = Sort.DURATION,
)

/** Ein Filter, der für null Treffer verantwortlich sein kann. */
enum class Facet(val label: String) {
    EQUIPMENT("Mein Equipment"),
    TIME("Zeit"),
    FOCUS("Schwerpunkt"),
    TYPE("Format"),
    CATEGORY("Kategorie"),
    PARTICIPANTS("Personen"),
    SEARCH("Suche"),
}

/** Treffer; [missing] ist das eine fehlende Gerät, wenn „Mit Ersatz“ ihn möglich macht. */
data class Hit(val wod: Wod, val missing: Equipment? = null)

private fun <T> Set<T>.allows(value: T) = isEmpty() || value in this

private fun Filter.allows(facet: Facet, wod: Wod, myEquipment: Set<String>): Boolean = when (facet) {
    Facet.EQUIPMENT -> wod.equipment.count { it !in myEquipment } <= if (withSubstitute) 1 else 0
    Facet.TIME -> times.allows(TimeBucket.of(wod.time.typicalMin))
    Facet.FOCUS -> focus.isEmpty() || wod.focus.any { it in focus }
    Facet.TYPE -> types.allows(wod.type)
    Facet.CATEGORY -> categories.allows(wod.category)
    Facet.PARTICIPANTS -> participants.allows(wod.participants)
    Facet.SEARCH -> searchable(query).let { q ->
        q in searchable(wod.name) || wod.blocks.any { block -> block.items.any { q in searchable(it.movement) } }
    }
}

fun Catalog.search(filter: Filter, myEquipment: Set<String>): List<Hit> {
    val byName = compareBy<Hit, String>(Collator.getInstance(Locale.GERMAN)) { it.wod.name }
    val order = when (filter.sort) {
        Sort.DURATION -> compareBy<Hit> { it.wod.time.typicalMin }.then(byName)
        Sort.NAME -> byName
    }
    return wods
        .filter { wod -> Facet.entries.all { filter.allows(it, wod, myEquipment) } }
        .map { wod -> Hit(wod, equipment.find { it.id in wod.equipment && it.id !in myEquipment }) }
        .sortedWith(order)
}

/** Filter, ohne die es Treffer gäbe, mit deren Anzahl. */
fun Catalog.blame(filter: Filter, myEquipment: Set<String>): Map<Facet, Int> =
    Facet.entries.associateWith { left ->
        wods.count { wod -> (Facet.entries - left).all { filter.allows(it, wod, myEquipment) } }
    }.filterValues { it > 0 }

/** „Mein Equipment“ bleibt unberührt: Das ist eine Angabe, kein Suchwunsch. */
fun Filter.without(facet: Facet): Filter = when (facet) {
    Facet.EQUIPMENT -> this
    Facet.TIME -> copy(times = emptySet())
    Facet.FOCUS -> copy(focus = emptySet())
    Facet.TYPE -> copy(types = emptySet())
    Facet.CATEGORY -> copy(categories = emptySet())
    Facet.PARTICIPANTS -> copy(participants = emptySet())
    Facet.SEARCH -> copy(query = "")
}

private val accents = Regex("\\p{Mn}+")

private fun searchable(text: String) =
    accents.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase().replace('-', ' ').trim()

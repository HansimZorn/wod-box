package com.hansimzorn.wodbox

import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.roundToInt

/** Eingaben des Editors, noch als Text. [id] ist null, solange das WOD nicht gespeichert ist. */
@Serializable
data class Draft(
    val id: String? = null,
    val name: String = "",
    val type: WodType = WodType.FOR_TIME,
    val minutes: String = "",
    /** Auch ein Runden-WOD kann eine feste Dauer haben, etwa das EMOM „Chelsea“. */
    val fixedRounds: Boolean = false,
    val timeCap: String = "",
    val participants: Int = 1,
    val blocks: List<DraftBlock> = listOf(DraftBlock()),
    val equipment: Set<String> = emptySet(),
    val optionalEquipment: Set<String> = emptySet(),
    val focus: Set<Focus> = emptySet(),
    val note: String = "",
) {
    companion object {
        fun edit(wod: Wod) = Draft(
            wod.id, wod.name, wod.type,
            minutes = numberLabel(wod.time.typicalMin),
            fixedRounds = wod.type == WodType.ROUNDS && wod.durationMin != null,
            timeCap = wod.timeCapMin?.toString().orEmpty(),
            wod.participants,
            wod.blocks.map { block ->
                DraftBlock(block.rounds.toString(), block.label.orEmpty(), block.repScheme.orEmpty(), block.items.map(::DraftItem))
            },
            wod.equipment.toSet(),
            wod.optionalEquipment.toSet(),
            wod.focus.toSet(),
            wod.note.orEmpty(),
        )

        fun copyOf(wod: Wod) = edit(wod).copy(id = null)
    }
}

@Serializable
data class DraftBlock(
    val rounds: String = "1",
    val label: String = "",
    val repScheme: String = "",
    val items: List<DraftItem> = listOf(DraftItem()),
)

@Serializable
data class DraftItem(
    val amount: String = "",
    val unit: Item.Unit = Item.Unit.REPS,
    val movement: String = "",
    val weight: String = "",
    /** Gewicht aus dem Katalog samt Originalangabe; gilt, solange [weight] nicht geändert wurde. */
    val source: Rx? = null,
) {
    constructor(item: Item) : this(
        item.amount?.let(::numberLabel).orEmpty(), item.unit, item.movement, item.rx?.metric.orEmpty(), item.rx,
    )

    val isBlank get() = movement.isBlank() && amount.isBlank() && weight.isBlank()

    fun toItem() = Item(
        amount.toNumber(),
        unit,
        movement.trim(),
        when {
            weight.isBlank() -> null
            weight == source?.metric -> source
            else -> Rx(weight.trim(), weight.trim())
        },
    )
}

private fun String.toNumber() = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

private fun String.isBadNumber() = isNotBlank() && toNumber() == null

private fun String.isBadCount() = isNotBlank() && (trim().toIntOrNull() ?: 0) < 1

fun Draft.problems(): List<String> {
    val items = blocks.flatMap { it.items }.filterNot { it.isBlank }
    return listOfNotNull(
        "Name fehlt".takeIf { name.isBlank() },
        "Dauer in Minuten fehlt".takeIf { minutes.toNumber() == null },
        "Mindestens eine Übung fehlt".takeIf { items.isEmpty() },
        "Bei einer Menge fehlt die Übung".takeIf { items.any { it.movement.isBlank() } },
        "Zeitlimit „$timeCap“ ist keine ganze Zahl".takeIf { timeCap.isBadCount() },
    ) + blocks.filter { it.rounds.isBadCount() }.map { "Runden „${it.rounds}“ ist keine ganze Zahl" } +
        items.filter { it.amount.isBadNumber() }.map { "Menge „${it.amount}“ ist keine Zahl" }
}

/** Nur aufrufen, wenn [problems] leer ist. */
fun Draft.toWod(): Wod {
    val typical = minutes.toNumber()!!
    val fixed = type == WodType.AMRAP || (type == WodType.ROUNDS && fixedRounds)
    val duration = typical.roundToInt().coerceAtLeast(1)
    return Wod(
        id = id ?: UUID.randomUUID().toString(),
        name = name.trim(),
        category = Category.CUSTOM,
        type = type,
        blocks = blocks.mapNotNull { block ->
            val items = block.items.filterNot { it.isBlank }.map { it.toItem() }
            if (items.isEmpty()) null
            else Block(
                block.rounds.trim().toIntOrNull() ?: 1,
                block.label.trim().ifEmpty { null },
                block.repScheme.trim().ifEmpty { null },
                items,
            )
        },
        equipment = equipment.toList(),
        optionalEquipment = optionalEquipment.toList(),
        focus = focus.toList(),
        time = if (fixed) WodTime(duration.toDouble(), basis = TimeBasis.FIXED) else WodTime(typical, basis = TimeBasis.ESTIMATE),
        durationMin = duration.takeIf { fixed },
        timeCapMin = timeCap.trim().toIntOrNull().takeIf { type != WodType.AMRAP },
        participants = participants,
        note = note.trim().ifEmpty { null },
    )
}

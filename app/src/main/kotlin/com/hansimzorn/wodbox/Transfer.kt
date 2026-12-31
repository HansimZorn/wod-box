package com.hansimzorn.wodbox

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

/** Bei jeder Änderung am Aufbau erhöhen, auch bei neuen Feldern: Ältere Apps lehnen Unbekanntes ab. */
private const val FORMAT_VERSION = 1
private const val FORMAT = "wod-box"

const val MAX_IMPORT_BYTES = 5 * 1024 * 1024

@Serializable
data class ExportFile(
    val format: String,
    val formatVersion: Int,
    val exportedAt: String,
    val favorites: List<String>,
    /** Vollständige Definitionen, damit der Import auch bei älterem Katalog klappt. */
    val wods: List<Wod>,
    val results: List<WorkoutResult> = emptyList(),
    val equipment: List<String>? = null,
)

/** [message] ist für die Anzeige bestimmt. */
class ImportException(message: String) : Exception(message)

/** Favoriten samt eigener WODs darunter, ohne Ergebnisse. */
fun exportShare(catalog: Catalog, user: UserState): String = export(catalog, user, user.favorites)

/** Alles, für den Handywechsel. */
fun exportBackup(catalog: Catalog, user: UserState): String = export(
    catalog, user,
    wodIds = user.favorites + user.wods.map { it.id } + user.results.map { it.wodId },
    results = user.results,
    equipment = user.equipment.toList(),
)

private fun export(
    catalog: Catalog,
    user: UserState,
    wodIds: Set<String>,
    results: List<WorkoutResult> = emptyList(),
    equipment: List<String>? = null,
): String {
    val definitions = (catalog.wods + user.wods).filter { it.id in wodIds }.distinctBy { it.id }
    val now = Instant.now().toString()
    return Json.encodeToString(
        ExportFile(FORMAT, FORMAT_VERSION, now, user.favorites.toList(), definitions, results, equipment)
    )
}

/** Liest höchstens [max] Bytes. InputStream.readNBytes gibt es erst ab Android 13. */
fun InputStream.readAtMost(max: Int): ByteArray {
    val buffer = ByteArray(max)
    var size = 0
    while (size < max) {
        val read = read(buffer, size, max - size)
        if (read < 0) break
        size += read
    }
    return buffer.copyOf(size)
}

fun readLimited(input: InputStream): String {
    val bytes = input.readAtMost(MAX_IMPORT_BYTES + 1)
    if (bytes.size > MAX_IMPORT_BYTES) throw ImportException("Die Datei ist größer als 5 MB und wird nicht importiert.")
    return bytes.decodeToString()
}

/** Prüft eine fremde Datei vollständig. Wirft [ImportException], bevor irgendetwas gespeichert ist. */
fun parseExport(text: String): ExportFile {
    val root: JsonElement? = try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    } catch (_: StackOverflowError) {
        null // absichtlich tief verschachtelt
    }
    val version = (root as? JsonObject)
        ?.takeIf { (it["format"] as? JsonPrimitive)?.content == FORMAT }
        ?.let { (it["formatVersion"] as? JsonPrimitive)?.intOrNull }
        ?: throw ImportException("Das ist keine WOD-Box-Datei, oder sie ist unvollständig.")
    if (version > FORMAT_VERSION) {
        throw ImportException("Die Datei stammt aus einer neueren Version der App. Bitte aktualisiere zuerst die WOD Box.")
    }
    val file = try {
        Json.decodeFromJsonElement<ExportFile>(root)
    } catch (_: IllegalArgumentException) { // auch SerializationException
        throw damaged()
    }
    if (!file.isValid()) throw damaged()
    return file
}

private fun damaged() = ImportException("Die Datei ist beschädigt. Es wurde nichts importiert.")

private val idPattern = Regex("[A-Za-z0-9-]{1,64}")
private val equipmentPattern = Regex("[a-z_]{1,40}")

private fun isUuid(id: String) = try {
    UUID.fromString(id).toString() == id
} catch (_: IllegalArgumentException) {
    false
}

private fun String?.fits(max: Int) = this == null || (isNotBlank() && length <= max)

private fun String?.isWebAddress() =
    this == null || (length <= 500 && (startsWith("https://") || startsWith("http://")))

private fun Double.isSane(max: Double) = isFinite() && this > 0 && this <= max

private fun ExportFile.isValid() =
    favorites.all { idPattern.matches(it) } &&
        wods.distinctBy { it.id }.size == wods.size && wods.all { it.isValid() } &&
        results.distinctBy { it.id }.size == results.size && results.all { it.isValid() } &&
        equipment.orEmpty().all { equipmentPattern.matches(it) }

private fun Wod.isValid() =
    // Eigene WODs haben eine UUID, Katalog-WODs nie.
    idPattern.matches(id) && isUuid(id) == (category == Category.CUSTOM) &&
        name.isNotBlank() && name.length <= MAX_NAME &&
        blocks.size in 1..50 && blocks.all { it.isValid() } &&
        (equipment + optionalEquipment).let { ids -> ids.size <= 50 && ids.all { equipmentPattern.matches(it) } } &&
        listOfNotNull(durationMin, timeCapMin).all { it in 1..100_000 } && participants in 1..2 &&
        note.fits(MAX_NOTE) && typicalScore.fits(MAX_NAME) && scoreSource.isWebAddress() &&
        time.typicalMin.isSane(100_000.0) &&
        listOfNotNull(time.rangeMin, time.rangeMax).all { it.isSane(100_000.0) } &&
        time.sources.size <= 20 &&
        time.sources.all { it.url.isWebAddress() && it.low.isSane(100_000.0) && it.high.isSane(100_000.0) }

private fun Block.isValid() =
    rounds in 1..1_000 && label.fits(MAX_NAME) && repScheme.fits(MAX_NAME) && items.size in 1..100 && items.all { item ->
        item.movement.isNotBlank() && item.movement.length <= MAX_NAME &&
            (item.amount == null || item.amount.isSane(10_000_000.0)) &&
            (item.rx == null || (item.rx.metric.fits(MAX_NAME) && item.rx.original.fits(MAX_NAME)))
    }

private fun WorkoutResult.isValid(): Boolean {
    val counts = listOf(seconds, rounds, reps)
    val oneKind = (seconds != null) != (rounds != null && reps != null) && (seconds == null || (rounds == null && reps == null))
    val dated = try {
        LocalDate.parse(date)
        true
    } catch (_: DateTimeParseException) {
        false
    }
    return idPattern.matches(id) && idPattern.matches(wodId) && dated && oneKind &&
        counts.filterNotNull().all { it in 0..10_000_000 } && note.length <= MAX_NOTE
}

/** Was ein Import ergänzen würde. Enthält nur Neues; Vorhandenes wird nie angefasst. */
data class ImportPlan(
    val favorites: List<String>,
    val wods: List<Wod>,
    val results: List<WorkoutResult>,
    /** Nur beim ersten Start, sonst bleibt „Mein Equipment“, wie es ist. */
    val equipment: Set<String>?,
    val summary: String,
) {
    val isEmpty get() = favorites.isEmpty() && wods.isEmpty() && results.isEmpty() && equipment == null
}

fun planImport(file: ExportFile, catalog: Catalog, user: UserState): ImportPlan {
    val catalogIds = catalog.wods.map { it.id }.toSet()
    val stored = user.wods.associateBy { it.id }
    val copies = mutableMapOf<String, String>()
    val newWods = file.wods.filter { it.id !in catalogIds }.mapNotNull { wod ->
        val existing = stored[wod.id]
        when {
            existing == null -> wod
            existing == wod || wod.category != Category.CUSTOM -> null
            else -> {
                // Die ID der Kopie folgt aus dem Inhalt, damit ein zweiter Import keine weitere anlegt.
                val copyId = UUID.nameUUIDFromBytes(Json.encodeToString(wod).toByteArray()).toString()
                copies[wod.id] = copyId
                wod.copy(id = copyId, name = wod.name.take(MAX_NAME - 8) + " (Kopie)").takeIf { copyId !in stored }
            }
        }
    }

    val known = catalogIds + stored.keys + file.wods.map { it.id }
    if ((file.favorites + file.results.map { it.wodId }).any { it !in known }) throw damaged()

    val favorites = file.favorites.map { copies[it] ?: it }.distinct()
    val newFavorites = favorites.filter { it !in user.favorites }
    val existingResults = user.results.map { it.id }.toSet()
    val newResults = file.results.filter { it.id !in existingResults }.map { it.copy(wodId = copies[it.wodId] ?: it.wodId) }
    val equipment = file.equipment?.toSet().takeIf { !user.asked }

    val own = file.wods.count { it.category == Category.CUSTOM }
    val newOwn = newWods.count { it.category == Category.CUSTOM }
    val newCopies = newWods.count { it.id in copies.values }
    val summary = listOfNotNull(
        "${file.favorites.size} ${if (file.favorites.size == 1) "Favorit" else "Favoriten"}, davon ${newFavorites.size} neu",
        ("$own ${if (own == 1) "eigenes WOD" else "eigene WODs"}, davon $newOwn neu" +
            if (newCopies > 0) " ($newCopies als Kopie, weil du eine andere Fassung hast)" else "").takeIf { own > 0 },
        "${file.results.size} ${if (file.results.size == 1) "Ergebnis" else "Ergebnisse"}, davon ${newResults.size} neu"
            .takeIf { file.results.isNotEmpty() },
        "Mein Equipment".takeIf { equipment != null },
    ).joinToString("; ")
    return ImportPlan(newFavorites, newWods, newResults, equipment, summary)
}

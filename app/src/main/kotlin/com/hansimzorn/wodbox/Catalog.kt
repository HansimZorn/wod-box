package com.hansimzorn.wodbox

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Catalog(val equipment: List<Equipment>, val wods: List<Wod>)

@Serializable
data class Equipment(val id: String, val name: String, val substitute: String)

@Serializable
data class Wod(
    val id: String,
    val name: String,
    val category: Category,
    val type: WodType,
    val blocks: List<Block>,
    val equipment: List<String>,
    val optionalEquipment: List<String> = emptyList(),
    val focus: List<Focus>,
    val time: WodTime,
    val durationMin: Int? = null,
    val timeCapMin: Int? = null,
    val participants: Int = 1,
    val note: String? = null,
    val typicalScore: String? = null,
    val scoreSource: String? = null,
)

/** [repScheme] wie „21-15-9“ gilt für alle Übungen des Blocks, die dann keine eigene Menge haben. */
@Serializable
data class Block(
    val rounds: Int,
    val label: String? = null,
    val repScheme: String? = null,
    val items: List<Item>,
)

/** Ohne [amount] und ohne Schema im Block: so viele Wiederholungen wie möglich. */
@Serializable
data class Item(val amount: Double? = null, val unit: Unit, val movement: String, val rx: Rx? = null) {
    @Serializable
    enum class Unit {
        @SerialName("reps") REPS,
        @SerialName("m") METERS,
        @SerialName("s") SECONDS,
        @SerialName("mile") MILES,
    }
}

/** Beide Werte in der Reihenfolge Männer/Frauen. */
@Serializable
data class Rx(val original: String, val metric: String)

@Serializable
data class WodTime(
    val typicalMin: Double,
    val rangeMin: Double? = null,
    val rangeMax: Double? = null,
    val basis: TimeBasis,
    val confidence: Confidence? = null,
    val sources: List<TimeSource> = emptyList(),
)

@Serializable
data class TimeSource(val low: Double, val high: Double, val url: String)

@Serializable
enum class TimeBasis {
    @SerialName("fixed") FIXED,
    @SerialName("benchmark") BENCHMARK,
    @SerialName("estimate") ESTIMATE,
}

@Serializable
enum class Confidence {
    @SerialName("low") LOW,
    @SerialName("medium") MEDIUM,
    @SerialName("high") HIGH,
}

@Serializable
enum class WodType(val label: String) {
    @SerialName("for_time") FOR_TIME("For Time"),
    @SerialName("amrap") AMRAP("AMRAP"),
    @SerialName("rounds") ROUNDS("Runden"),
}

@Serializable
enum class Category(val label: String) {
    @SerialName("hero") HERO("Hero"),
    @SerialName("girl") GIRL("Girl"),
    @SerialName("benchmark") BENCHMARK("Benchmark"),
    @SerialName("travel") TRAVEL("Travel"),
    @SerialName("custom") CUSTOM("Eigene"),
}

@Serializable
enum class Focus(val label: String) {
    @SerialName("cardio") CARDIO("Cardio"),
    @SerialName("kraft") STRENGTH("Kraft"),
    @SerialName("beine") LEGS("Beine"),
    @SerialName("oberkoerper") UPPER_BODY("Oberkörper"),
    @SerialName("core") CORE("Core"),
}

// Felder ohne Verwendung in der App (sourceImages, Versionen) werden überlesen.
val wodJson = Json { ignoreUnknownKeys = true }

fun parseCatalog(json: String): Catalog = wodJson.decodeFromString(json)

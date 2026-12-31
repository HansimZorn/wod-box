package com.hansimzorn.wodbox

import kotlin.math.roundToInt

enum class TimeBucket(val maxMin: Double, val short: String, val label: String) {
    UP_TO_10(10.0, "≤10", "bis 10 Minuten"),
    UP_TO_20(20.0, "10–20", "über 10 bis 20 Minuten"),
    UP_TO_30(30.0, "20–30", "über 20 bis 30 Minuten"),
    UP_TO_45(45.0, "30–45", "über 30 bis 45 Minuten"),
    OVER_45(Double.MAX_VALUE, ">45", "über 45 Minuten");

    companion object {
        fun of(minutes: Double) = entries.first { minutes <= it.maxMin }
    }
}

private fun Double.isWhole() = this % 1.0 == 0.0

fun clockLabel(seconds: Int): String =
    if (seconds < 3600) "%d:%02d".format(seconds / 60, seconds % 60)
    else "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)

/** 400 oder 1,5 */
fun numberLabel(value: Double) = if (value.isWhole()) value.toInt().toString() else value.toString().replace('.', ',')

/** „16–24 Min.“; sobald ein Wert Bruchteile hat, beide als m:ss. */
fun rangeLabel(low: Double, high: Double): String {
    val whole = low.isWhole() && high.isWhole()
    val format: (Double) -> String = { if (whole) it.toInt().toString() else clockLabel((it * 60).roundToInt()) }
    return if (low == high) "${format(low)} Min." else "${format(low)}–${format(high)} Min."
}

val WodTime.isApproximate get() = confidence == Confidence.LOW

fun WodTime.label() = (if (isApproximate) "ca. " else "") + rangeLabel(typicalMin, typicalMin)

fun Item.amountLabel(): String {
    if (amount == null) return ""
    val number = numberLabel(amount)
    return when (unit) {
        Item.Unit.REPS -> number
        Item.Unit.METERS -> "$number m"
        Item.Unit.SECONDS -> "$number s"
        Item.Unit.MILES -> if (amount == 1.0) "1 Meile" else "$number Meilen"
    }
}

fun Block.heading(): String? =
    listOfNotNull(label, repScheme, "$rounds Runden".takeIf { rounds > 1 }).joinToString(", ").ifEmpty { null }

fun Block.amountOf(item: Item) = if (item.amount == null && repScheme == null) "Max." else item.amountLabel()

fun Block.line(item: Item) = "${amountOf(item)} ${item.movement}".trim()

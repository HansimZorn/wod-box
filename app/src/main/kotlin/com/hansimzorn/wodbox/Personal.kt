package com.hansimzorn.wodbox

/** Katalog samt eigener WODs; wo es eigene Zeiten gibt, zählt deren Median statt des Katalogwerts. */
fun Catalog.personalized(user: UserState): Catalog {
    val seconds = user.results.filter { it.seconds != null }.groupBy({ it.wodId }, { it.seconds!! })
    // Importierte Katalog-WODs weichen, sobald der eigene Katalog sie kennt.
    return copy(wods = (wods + user.wods).distinctBy { it.id }.map { wod ->
        val mine = seconds[wod.id]
        if (mine == null || wod.durationMin != null) wod
        else wod.copy(time = wod.time.copy(typicalMin = median(mine) / 60, confidence = null))
    })
}

private fun median(values: List<Int>): Double {
    val sorted = values.sorted()
    return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2.0
}

fun WorkoutResult.score(): String = when {
    seconds != null -> clockLabel(seconds)
    reps == null || reps == 0 -> "$rounds Runden"
    else -> "$rounds Runden + $reps"
}

/** Bestes Ergebnis eines WODs. Skalierte zählen nur, wenn es keines nach Rx gibt. */
fun List<WorkoutResult>.best(): WorkoutResult? = filter { it.rx }.ifEmpty { this }.minWithOrNull(
    compareBy<WorkoutResult> { it.seconds ?: Int.MAX_VALUE }
        .thenByDescending { it.rounds ?: 0 }
        .thenByDescending { it.reps ?: 0 }
)

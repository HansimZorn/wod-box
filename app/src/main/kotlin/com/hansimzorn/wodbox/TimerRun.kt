package com.hansimzorn.wodbox

import kotlinx.serialization.Serializable

const val LEAD_IN_MS = 10_000L
private const val MINUTE_MS = 60_000L

enum class Signal { START, LAST_MINUTE, END }

/**
 * Ein laufendes oder gestopptes Workout. Gespeichert ist nur der Startpunkt aus
 * `SystemClock.elapsedRealtime()`; jede Anzeige wird daraus berechnet, nichts wird hochgezählt.
 */
@Serializable
data class TimerRun(
    val wodId: String,
    val startAt: Long,
    /** elapsedRealtime beginnt bei jedem Neustart des Handys von vorn. */
    val bootCount: Int,
    val limitMs: Long?,
    val countsDown: Boolean,
    val rounds: Int = 0,
    val stoppedAt: Long? = null,
) {
    fun isValid(bootCount: Int) = this.bootCount == bootCount

    fun isLeadIn(now: Long) = stoppedAt == null && now < startAt

    private fun elapsedMs(now: Long) =
        ((stoppedAt ?: now) - startAt).coerceIn(0, limitMs ?: Long.MAX_VALUE)

    fun elapsedSeconds(now: Long) = (elapsedMs(now) / 1000).toInt()

    fun isOver(now: Long) = stoppedAt != null || (limitMs != null && now - startAt >= limitMs)

    fun display(now: Long): String = when {
        isLeadIn(now) -> ceilSeconds(startAt - now).toString()
        countsDown && limitMs != null -> clockLabel(ceilSeconds(limitMs - elapsedMs(now)))
        else -> clockLabel(elapsedSeconds(now))
    }

    /** Signale, deren Zeitpunkt nach [from] und bis einschließlich [to] liegt. */
    fun signals(from: Long, to: Long): List<Signal> = buildList {
        add(Signal.START to startAt)
        if (limitMs != null) {
            if (limitMs > MINUTE_MS) add(Signal.LAST_MINUTE to startAt + limitMs - MINUTE_MS)
            add(Signal.END to startAt + limitMs)
        }
    }.filter { (_, at) -> at in (from + 1)..to }.map { it.first }

    companion object {
        fun start(wod: Wod, now: Long, bootCount: Int) = TimerRun(
            wod.id,
            startAt = now + LEAD_IN_MS,
            bootCount,
            limitMs = (wod.durationMin ?: wod.timeCapMin)?.let { it * MINUTE_MS },
            countsDown = wod.durationMin != null,
        )
    }
}

private fun ceilSeconds(ms: Long) = ((ms + 999) / 1000).toInt()

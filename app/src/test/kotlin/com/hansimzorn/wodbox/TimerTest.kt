package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerTest {
    private val pressed = 1_000_000L
    private val start = pressed + LEAD_IN_MS

    private fun run(id: String) = TimerRun.start(wod(id), now = pressed, bootCount = 7)

    @Test
    fun `zehn Sekunden Vorlauf und dann Stoppuhr`() {
        val run = run("fran")
        assertEquals("10", run.display(pressed))
        assertEquals("1", run.display(start - 1))
        assertEquals("0:00", run.display(start))
        assertEquals("1:05", run.display(start + 65_900))
        assertEquals("1:02:05", run.display(start + 3_725_000))
        assertFalse(run.isOver(start + 3_725_000))
    }

    @Test
    fun `For Time endet beim Zeitlimit`() {
        val run = run("dirty-thirty")
        assertFalse(run.isOver(start + 30 * 60_000 - 1))
        assertTrue(run.isOver(start + 30 * 60_000))
        assertEquals("30:00", run.display(start + 99 * 60_000))
        assertEquals(1800, run.elapsedSeconds(start + 99 * 60_000))
    }

    @Test
    fun `AMRAP zaehlt herunter`() {
        val run = run("cindy")
        assertEquals("20:00", run.display(start))
        assertEquals("0:01", run.display(start + 20 * 60_000 - 1))
        assertEquals("0:00", run.display(start + 20 * 60_000))
        assertTrue(run.isOver(start + 20 * 60_000))
    }

    @Test
    fun `Stopp haelt die Zeit fest und Weiter laesst die Uhr durchlaufen`() {
        val stopped = run("fran").copy(stoppedAt = start + 90_000)
        assertTrue(stopped.isOver(start + 200_000))
        assertEquals(90, stopped.elapsedSeconds(start + 200_000))
        assertEquals(200, stopped.copy(stoppedAt = null).elapsedSeconds(start + 200_000))
    }

    @Test
    fun `Signale bei Start letzter Minute und Ende je genau einmal`() {
        val run = run("cindy")
        val lastMinute = start + 19 * 60_000
        val end = start + 20 * 60_000
        assertEquals(listOf(Signal.START), run.signals(start - 50, start + 50))
        assertEquals(emptyList<Signal>(), run.signals(start + 50, start + 150))
        assertEquals(listOf(Signal.LAST_MINUTE), run.signals(lastMinute - 1, lastMinute))
        assertEquals(listOf(Signal.END), run.signals(end - 100, end + 100))
        assertEquals(emptyList<Signal>(), run("fran").signals(start + 1, start + 99 * 60_000))
    }

    @Test
    fun `nach einem Neustart des Handys ist der Lauf ungueltig`() {
        assertTrue(run("fran").isValid(bootCount = 7))
        assertFalse(run("fran").isValid(bootCount = 8))
    }
}

package com.hansimzorn.wodbox

import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Workout-Text wie auf einem WOD-Bild: als Block mittig, Mengen und Übungen je an einer Kante. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class WorkoutAlignmentTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun open(name: String) {
        rule.waitUntilAtLeastOneExists(hasScrollToNodeAction(), 5_000)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        rule.waitForIdle()
    }

    private fun bounds(vararg texts: String) = texts.flatMap { text ->
        rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            .also { assertTrue("„$text“ fehlt", it.isNotEmpty()) }
    }

    /** Die gemeinsame linke Kante aller Texte. */
    private fun edge(vararg texts: String): Float {
        val edges = bounds(*texts).map { it.left }.distinct()
        assertEquals("${texts.toList()} beginnen an $edges", 1, edges.size)
        return edges.single()
    }

    private val amounts = arrayOf("800\u00A0m", "10", "20", "30")
    private val movements = arrayOf("Run", "Pull-up", "Burpee", "Air Squat")

    @Test
    fun `Mengen Ueberschriften und Uebungen stehen je an einer Kante`() {
        open("Palmer")
        val left = edge(*amounts)
        assertEquals(left, edge("Buy-In", "5 Runden", "Buy-Out"))
        assertTrue(edge(*movements) > left)
    }

    @Test
    fun `der Block steht als Ganzes in der Mitte`() {
        open("Palmer")
        val all = bounds(*amounts, *movements)
        val middle = (all.minOf { it.left } + all.maxOf { it.right }) / 2
        assertEquals(rule.onRoot().fetchSemanticsNode().size.width / 2f, middle, 2f)
    }

    @Test
    fun `die Einrueckung richtet sich nach der breitesten Menge`() {
        open("Palmer")
        val wide = edge(*movements) - edge(*amounts)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        open("Michael")
        val narrower = edge("Run", "Back Extension", "Sit-up") - edge("800\u00A0m", "50")
        assertEquals(wide, narrower)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        open("Ryan")
        assertTrue(edge("Ring Muscle-up", "Burpee") - edge("7", "21") < wide)
    }

    @Test
    fun `ohne Mengen beginnen die Uebungen direkt unter dem Schema`() {
        open("JT")
        assertEquals(edge("21-15-9"), edge("Handstand Push-up", "Ring Dip", "Push-up"))
    }

    @Test
    fun `im Timer gilt dieselbe Ausrichtung`() {
        rule.waitUntilAtLeastOneExists(hasText("Mehr"), 5_000)
        val app = rule.activity.application as WodBoxApp
        // Vorlauf ist vorbei, sonst stünde auch auf der Uhr eine „10“.
        app.timer.value = TimerRun.start(wod("palmer-keith"), SystemClock.elapsedRealtime() - 15_000, app.bootCount)
        rule.waitUntilAtLeastOneExists(hasText("Stopp"), 5_000)
        val left = edge(*amounts)
        assertEquals(left, edge("Buy-In", "5 Runden", "Buy-Out"))
        assertTrue(edge(*movements) > left)
    }
}

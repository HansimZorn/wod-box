package com.hansimzorn.wodbox

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bedienung ab dem allerersten Start, wenn noch kein Equipment gespeichert ist. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class FilterScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) = rule.onNodeWithText(text).performClick()

    private fun awaitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    private fun start(vararg equipment: String) {
        awaitText("Was hast du da?")
        equipment.forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("WODs anzeigen", substring = true).performClick()
        awaitText("Mein Equipment")
    }

    @Test
    fun `erster Start fragt nach Equipment und merkt es sich`() {
        start("Kettlebell")
        awaitText("7 Treffer")

        rule.activityRule.scenario.recreate()
        awaitText("7 Treffer")
        tap("Mein Equipment")
        rule.onNodeWithText("Kettlebell").performScrollTo().assertIsOn()
    }

    @Test
    fun `Knopf der Equipment-Auswahl nennt die moeglichen WODs`() {
        awaitText("5 WODs anzeigen")
        rule.onNodeWithText("Kettlebell").performScrollTo().performClick()
        awaitText("7 WODs anzeigen")
    }

    @Test
    fun `Zeitstufen filtern und bleiben beim Oeffnen eines Workouts erhalten`() {
        start("Klimmzugstange", "Laufstrecke / Laufband")
        awaitText("22 Treffer")
        rule.onNodeWithContentDescription("über 20 bis 30 Minuten").performClick()
        rule.onNodeWithContentDescription("über 30 bis 45 Minuten").performClick()
        awaitText("10 Treffer")

        tap("Loredo")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Zurück").performClick()
        awaitText("10 Treffer")
        rule.onNodeWithContentDescription("über 20 bis 30 Minuten").assertIsOn()
    }

    @Test
    fun `mit Ersatz nennt den Ersatz in der Zeile`() {
        start("Kettlebell")
        tap("Mit Ersatz")
        rule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Statt Klimmzugstange: Ring Rows oder vorgebeugtes Rudern"))
    }

    @Test
    fun `Suche und weitere Filter`() {
        start("Kettlebell")
        tap("Mehr")
        tap("Core")
        awaitText("5 Treffer")
        rule.onNodeWithText("Name oder Übung").performTextInput("goblet")
        awaitText("1 Treffer")
    }

    @Test
    fun `null Treffer nennt den schuldigen Filter und laesst ihn entfernen`() {
        start()
        rule.onNodeWithContentDescription("über 45 Minuten").performClick()
        awaitText("0 Treffer")
        rule.onNodeWithText("Mit mehr Equipment: 7 Treffer").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Ohne Filter „Zeit“: 5 Treffer").performScrollTo().performClick()
        awaitText("5 Treffer")
    }

    @Test
    fun `Filter zuruecksetzen laesst Equipment stehen`() {
        start("Kettlebell")
        rule.onNodeWithText("Name oder Übung").performTextInput("gibt es nicht")
        awaitText("0 Treffer")
        rule.onNodeWithText("Filter zurücksetzen").performScrollTo().performClick()
        awaitText("7 Treffer")
    }

    @Test
    fun `Zufalls-WOD zieht aus den Treffern`() {
        start()
        rule.onNodeWithContentDescription("bis 10 Minuten").performClick()
        awaitText("1 Treffer")
        tap("Zufalls-WOD")
        awaitText("Benchmark, Runden")
    }
}

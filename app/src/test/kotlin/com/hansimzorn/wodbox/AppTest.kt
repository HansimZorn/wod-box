package com.hansimzorn.wodbox

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AppTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun scrollTo(name: String) {
        rule.waitUntilAtLeastOneExists(hasScrollToNodeAction(), 5_000)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
    }

    private fun open(name: String) {
        scrollTo(name)
        rule.onNodeWithText(name).performClick()
        rule.waitForIdle()
    }

    @Test
    fun `Zeile nennt Name Format Dauer und Equipment`() {
        scrollTo("Andi")
        rule.onNode(
            hasText("Andi") and hasText("For Time") and
                hasContentDescription("ca. 28 Min.") and hasContentDescription("Langhantel + Scheiben")
        ).assertIsDisplayed()
    }

    @Test
    fun `Tippen oeffnet das Workout und Zurueck fuehrt zur Liste`() {
        open("Lupo")
        rule.onNodeWithText("Cash-In").assertIsDisplayed()
        rule.onNodeWithText("Hero, For Time, Zeitlimit 50 Min., zu zweit").assertIsDisplayed()

        rule.onNodeWithContentDescription("Zurück").performClick()
        scrollTo("Lupo")
        rule.onNodeWithText("Cash-In").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h680dp-xhdpi")
    fun `auch ein langes Workout passt ohne Scrollen auf den Bildschirm`() {
        open("Lupo")
        rule.onNodeWithText("1967\u00A0m Row").assertIsDisplayed()
    }

    @Test
    fun `System-Zurueck fuehrt vom Workout zur Liste`() {
        open("Bert")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Bert").assertIsDisplayed()
        rule.onNodeWithContentDescription("Zurück").assertDoesNotExist()
    }

    @Test
    fun `geoeffnetes Workout bleibt beim Drehen offen`() {
        open("Lupo")
        rule.activityRule.scenario.recreate()
        rule.waitUntilAtLeastOneExists(hasText("Cash-In"), 5_000)
        rule.onNodeWithText("Cash-In").assertIsDisplayed()
    }

    @Test
    fun `Workout zeigt Gewichte Spanne Quelle Equipment und Hinweis`() {
        open("Andi")
        rule.onNodeWithText("100 Hang Power Snatch 29/20\u00A0kg (65/45\u00A0lb)").assertIsDisplayed()
        listOf(
            "Spanne 21–40 Min.",
            "21:00–24:15 Min., przilla.app",
            "Langhantel + Scheiben",
            "Eine Zeitquelle rechnet mit 75/55 lb statt 65/45 lb.",
        ).forEach { rule.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun `Weste ist als optional gekennzeichnet`() {
        open("Riley")
        rule.onNodeWithText("Gewichtsweste (optional)").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `WOD ohne Equipment sagt das`() {
        open("Super Legs")
        rule.onNodeWithText("Kein Equipment nötig").performScrollTo().assertIsDisplayed()
    }
}

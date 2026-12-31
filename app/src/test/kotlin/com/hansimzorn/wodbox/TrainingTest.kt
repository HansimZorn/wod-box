package com.hansimzorn.wodbox

import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibratorManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** Favoriten, Timer, Ergebnisse und eigene WODs aus Sicht der Bedienung. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class TrainingTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val dao get() = (rule.activity.application as WodBoxApp).userData.dao()
    private fun user() = runBlocking { dao.userState().first() }

    private fun awaitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    private fun tap(text: String) {
        awaitText(text)
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun open(name: String) {
        rule.waitUntilAtLeastOneExists(hasScrollToNodeAction(), 5_000)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
        tap(name)
    }

    private fun pass(seconds: Long) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        rule.mainClock.advanceTimeBy(300)
        rule.waitForIdle()
    }

    private fun type(label: String, text: String) =
        rule.onNodeWithText(label).performScrollTo().performTextReplacement(text)

    @Test
    fun `Stern im Workout setzt und loescht den Favoriten`() {
        open("Fran")
        rule.onNodeWithContentDescription("Favorit").performClick()
        // Auf die Anzeige warten: Sie folgt der Datenbank mit kleinem Abstand.
        rule.waitUntilAtLeastOneExists(hasContentDescription("Favorit") and isOn(), 5_000)
        assertEquals(setOf("fran"), user().favorites)
        rule.onNodeWithContentDescription("Favorit").performClick()
        rule.waitUntil(5_000) { user().favorites.isEmpty() }
    }

    @Test
    fun `Filter Nur Favoriten`() {
        runBlocking { dao.setFavorite("fran", true) }
        tap("Mehr")
        tap("Nur Favoriten")
        awaitText("1 Treffer")
    }

    @Test
    fun `For Time laeuft durch Drehen weiter und wird als Bestzeit gespeichert`() {
        open("Fran")
        tap("Starten")
        awaitText("10")
        pass(10 + 65)
        awaitText("1:05")

        rule.activityRule.scenario.recreate()
        pass(10)
        awaitText("1:15")

        tap("Stopp")
        pass(100)
        awaitText("1:15")
        rule.onNodeWithText("Notiz").performScrollTo().performTextInput("ging gut")
        tap("Speichern")
        awaitText("Bestzeit 1:15")

        val result = user().results.single()
        assertEquals(75, result.seconds)
        assertEquals("ging gut", result.note)
        assertEquals(true, result.rx)
        assertNull(runBlocking { dao.loadTimer() })
    }

    /** Ohne Zweck hält Android kurze Vibrationen für Tipp-Feedback, das viele abgeschaltet haben. */
    @Test
    fun `Startsignal vibriert als Wecker und nicht als Tipp-Feedback`() {
        open("Fran")
        tap("Starten")
        pass(9)
        repeat(15) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(100))
            rule.mainClock.advanceTimeBy(100)
        }
        val vibrator = shadowOf(rule.activity.getSystemService(VibratorManager::class.java).defaultVibrator)
        val attributes = vibrator.vibrationAttributesFromLastVibration as VibrationAttributes?
        assertEquals(VibrationAttributes.USAGE_ALARM, attributes?.usage)
    }

    @Test
    fun `laufender Timer ist fuer einen Prozess-Neustart gespeichert`() {
        open("Fran")
        val before = SystemClock.elapsedRealtime()
        tap("Starten")
        rule.waitUntil(5_000) { runBlocking { dao.loadTimer() } != null }
        val saved = runBlocking { dao.loadTimer()!! }
        assertEquals("fran", saved.wodId)
        // Die Testuhr läuft beim Warten ein paar Frames weiter.
        assertTrue(saved.startAt - before - LEAD_IN_MS in 0..1_000)
    }

    @Test
    fun `versehentlicher Stopp laesst sich zuruecknehmen`() {
        open("Fran")
        tap("Starten")
        pass(40)
        tap("Stopp")
        pass(20)
        tap("Weiterlaufen lassen")
        awaitText("0:50")
    }

    @Test
    fun `AMRAP zaehlt Runden und endet von selbst`() {
        open("Cindy")
        tap("Starten")
        pass(10)
        awaitText("20:00")
        tap("Runde fertig")
        tap("Runde fertig")
        awaitText("2 Runden")
        pass(20 * 60)
        awaitText("Zeit ist um")
        type("Zusätzliche Wiederholungen", "7")
        tap("Skaliert")
        tap("Speichern")
        awaitText("Bestes Ergebnis 2 Runden + 7, skaliert")
    }

    @Test
    fun `Verwerfen fragt nach und speichert nichts`() {
        open("Fran")
        tap("Starten")
        pass(30)
        tap("Stopp")
        tap("Verwerfen")
        awaitText("Ergebnis verwerfen?")
        tap("Ja, verwerfen")
        awaitText("Starten")
        assertEquals(emptyList<WorkoutResult>(), user().results)
    }

    @Test
    fun `Ergebnis loeschen fragt nach`() {
        runBlocking { dao.saveResult(timeResult("fran", 300)) }
        open("Fran")
        rule.waitUntilAtLeastOneExists(hasContentDescription("Ergebnis 5:00 löschen"), 5_000)
        rule.onNodeWithContentDescription("Ergebnis 5:00 löschen").performScrollTo().performClick()
        tap("Löschen")
        rule.waitUntil(5_000) { user().results.isEmpty() }
    }

    @Test
    fun `eigenes WOD anlegen bearbeiten und loeschen`() {
        rule.waitUntilAtLeastOneExists(hasContentDescription("Eigenes WOD anlegen"), 5_000)
        rule.onNodeWithContentDescription("Eigenes WOD anlegen").performClick()
        tap("Speichern")
        awaitText("Name fehlt")

        type("Name", "Garage")
        type("Dauer in Minuten", "12")
        type("Menge", "50")
        type("Übung", "Burpee")
        tap("Speichern")
        awaitText("Garage")
        rule.onNodeWithText("50 Burpee").assertIsDisplayed()

        tap("Bearbeiten")
        type("Name", "Garage 2")
        tap("Speichern")
        awaitText("Garage 2")
        assertEquals(listOf("Garage 2"), user().wods.map { it.name })

        tap("WOD löschen")
        tap("Löschen")
        rule.waitUntil(5_000) { user().wods.isEmpty() }
        awaitText("81 Treffer")
    }

    @Test
    fun `Katalog-WOD laesst sich nur kopieren`() {
        open("Palmer")
        rule.onNodeWithText("Bearbeiten").assertDoesNotExist()
        rule.onNodeWithText("WOD löschen").assertDoesNotExist()
        tap("Als eigenes WOD kopieren")
        type("Name", "Palmer kurz")
        tap("Speichern")
        awaitText("Palmer kurz")
        assertEquals(wod("palmer-keith").blocks, user().wods.single().blocks)
    }
}

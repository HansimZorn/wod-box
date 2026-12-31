package com.hansimzorn.wodbox

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.IntentCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.InputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class TransferScreenTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WodBoxApp>()
    private val dao get() = app.userData.dao()
    private fun state() = runBlocking { dao.userState().first() }

    private fun awaitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    private fun tap(text: String) {
        awaitText(text)
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** Eine Datei, wie WhatsApp sie beim Antippen übergibt. */
    private fun openWith(content: InputStream): Intent {
        val uri = Uri.parse("content://com.whatsapp.provider.media/item/1")
        shadowOf(app.contentResolver).registerInputStream(uri, content)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/json").setClass(app, MainActivity::class.java)
    }

    private val sharedFile = exportShare(testCatalog, UserState(emptySet(), favorites = setOf("murph", "fran")))

    @Test
    fun `Android bietet die App fuer JSON-Dateien an`() {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://x/1"), "application/json")
        val offered = app.packageManager.queryIntentActivities(view, 0).map { it.activityInfo.name }
        assertTrue(MainActivity::class.java.name in offered)
    }

    @Test
    fun `Oeffnen mit zeigt erst die Vorschau und uebernimmt nach Bestaetigung`() {
        runBlocking {
            dao.saveMyEquipment(emptySet())
            dao.setFavorite("fran", true)
        }
        ActivityScenario.launch<MainActivity>(openWith(sharedFile.byteInputStream())).use {
            awaitText("2 Favoriten, davon 1 neu")
            assertEquals(setOf("fran"), state().favorites)
            tap("Importieren")
            rule.waitUntil(5_000) { state().favorites == setOf("fran", "murph") }
            awaitText("Fertig, es ist alles da.")
        }
    }

    @Test
    fun `Abbrechen in der Vorschau aendert nichts`() {
        runBlocking { dao.saveMyEquipment(emptySet()) }
        ActivityScenario.launch<MainActivity>(openWith(sharedFile.byteInputStream())).use {
            tap("Abbrechen")
            awaitText("Mein Equipment")
            assertEquals(emptySet<String>(), state().favorites)
        }
    }

    @Test
    fun `kaputte Datei wird erklaert`() {
        ActivityScenario.launch<MainActivity>(openWith("Urlaubsfotos".byteInputStream())).use {
            awaitText("Das ist keine WOD-Box-Datei, oder sie ist unvollständig.")
            tap("OK")
            awaitText("Was hast du da?")
        }
    }

    @Test
    fun `Vollsicherung beim ersten Start ersetzt die Equipment-Frage`() {
        val backup = exportBackup(testCatalog, UserState(setOf("box"), setOf("fran"), results = listOf(timeResult("fran", 300))))
        ActivityScenario.launch<MainActivity>(openWith(backup.byteInputStream())).use {
            awaitText("Was hast du da?")
            rule.onNodeWithText("Sicherung einspielen").assertExists()
            tap("Importieren")
            tap("OK")
            awaitText("Mein Equipment")
            assertEquals(setOf("box"), state().equipment)
            assertEquals(1, state().results.size)
        }
    }

    @Test
    fun `Favoriten teilen uebergibt eine lesbare Datei an das Teilen-Menue`() {
        runBlocking {
            dao.saveMyEquipment(emptySet())
            dao.setFavorite("murph", true)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.waitUntilAtLeastOneExists(hasContentDescription("Einstellungen"), 5_000)
            rule.onNodeWithContentDescription("Einstellungen").performClick()
            tap("Favoriten teilen")
            scenario.onActivity { activity ->
                val chooser = shadowOf(activity).nextStartedActivity
                val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
                assertEquals(Intent.ACTION_SEND, send.action)
                assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
                assertEquals("content", uri.scheme)
                assertTrue(uri.lastPathSegment!!.matches(Regex("WOD-Box-Favoriten-\\d{4}-\\d{2}-\\d{2}\\.json")))
                val file = parseExport(readLimited((activity as Context).contentResolver.openInputStream(uri)!!))
                assertEquals(listOf("murph"), file.favorites)
            }
        }
    }
}

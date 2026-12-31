package com.hansimzorn.wodbox

import android.content.Intent
import android.content.pm.PackageInstaller
import android.provider.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class UpdateDialogTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as WodBoxApp
    private val info = UpdateInfo(10200, "1.2.0", "0".repeat(64), "Timer verbessert")

    private fun awaitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    @Test
    fun `Aenderungen werden gezeigt und Spaeter schliesst`() {
        app.update.value = UpdateState.Available(info)
        awaitText("Version 1.2.0 ist da")
        awaitText("Timer verbessert")
        rule.onNodeWithText("Später").performClick()
        rule.waitForIdle()
        assertNull(app.update.value)
    }

    @Test
    fun `ohne Erlaubnis fuehrt die App zur richtigen Einstellung`() {
        shadowOf(app.packageManager).setCanRequestPackageInstalls(false)
        app.update.value = UpdateState.Available(info)
        awaitText("Jetzt laden")
        rule.onNodeWithText("Jetzt laden").performClick()
        awaitText("Einstellung öffnen")
        rule.onNodeWithText("Einstellung öffnen").performClick()
        val opened = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, opened.action)
        assertEquals("package:${app.packageName}", opened.dataString)
    }

    @Test
    fun `waehrend eines Workouts erscheint kein Update`() {
        awaitText("Mehr") // erst dann ist ein gespeicherter Timer geladen
        app.timer.value = TimerRun.start(wod("fran"), 0, app.bootCount)
        app.update.value = UpdateState.Available(info)
        awaitText("Fran")
        rule.waitForIdle()
        rule.onNodeWithText("Version 1.2.0 ist da").assertDoesNotExist()
    }

    @Test
    fun `Android fragt vor der Installation nach`() {
        val confirm = Intent("bestaetigen")
        InstallReceiver().onReceive(
            app,
            Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
                .putExtra(Intent.EXTRA_INTENT, confirm),
        )
        assertEquals("bestaetigen", shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `Testversion prueft nie von selbst`() {
        app.checkForUpdate(manual = false)
        rule.waitForIdle()
        assertNull(runBlocking { app.userData.dao().lastUpdateCheck() })
    }
}

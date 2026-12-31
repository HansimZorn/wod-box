package com.hansimzorn.wodbox

import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Android hat die App beendet, während ein Timer lief. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TimerRestoreTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val savedRun = object : ExternalResource() {
        override fun before() = runBlocking {
            val app = ApplicationProvider.getApplicationContext<WodBoxApp>()
            val pressed = SystemClock.elapsedRealtime() - LEAD_IN_MS - 90_000
            app.userData.dao().saveTimer(TimerRun.start(wod("fran"), pressed, app.bootCount).copy(rounds = 2))
        }
    }

    @get:Rule(order = 2)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `die App kehrt zum laufenden Timer mit richtiger Zeit zurueck`() {
        rule.waitUntilAtLeastOneExists(hasText("1:30"), 5_000)
        rule.waitUntilAtLeastOneExists(hasText("Stopp"), 5_000)
    }
}

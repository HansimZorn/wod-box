package com.hansimzorn.wodbox

import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VibrationCheckTest {
    @get:Rule
    val rule = createAndroidComposeRule<VibrationCheckActivity>()

    @Test
    @Config(qualifiers = "w360dp-h900dp-xhdpi")
    fun `alle Versuche laufen und der Bericht landet in der Zwischenablage`() {
        listOf(
            "1 Wie im Timer, mit Ton", "2 Wecker ohne Ton", "3 Wecker, volle Stärke", "4 Wecker, pulsierend",
            "5 Wie ein Anruf", "6 Alte Methode, lang", "7 Tipp-Feedback",
        ).forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithContentDescription("6 Alte Methode, lang gespürt").performClick()
        rule.onNodeWithText("Bericht kopieren").performScrollTo().performClick()
        rule.waitForIdle()
        File("build/screenshots/vibration.png").apply { parentFile!!.mkdirs() }.outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val report = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
        println("BERICHT\n$report")
        assertTrue("6 Alte Methode, lang: gespürt" in report)
        assertTrue("nicht probiert" !in report && "Exception" !in report.lines().takeLast(7).joinToString())
    }
}

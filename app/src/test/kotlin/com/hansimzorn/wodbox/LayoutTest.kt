package com.hansimzorn.wodbox

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/** Kein Text darf abgeschnitten sein. Bilder zur Ansicht landen in build/screenshots. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayoutTest {
    @get:Rule(order = 0)
    val equipment = MyEquipmentRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun hell() = check("hell")

    @Test
    @Config(qualifiers = "w360dp-h740dp-night-xhdpi")
    fun dunkel() = check("dunkel")

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun `Schrift 200 Prozent`() = check("schrift200")

    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun quer() = check("quer")

    private fun check(variant: String) {
        rule.waitUntilAtLeastOneExists(hasText("Mehr"), 5_000)
        inspect("$variant-liste")
        rule.onNodeWithText("Mehr").performScrollTo().performClick()
        tap("Core")
        rule.onNodeWithContentDescription("über 45 Minuten").performSemanticsAction(SemanticsActions.OnClick)
        inspect("$variant-mehr")
        rule.onNodeWithText("Weniger").performScrollTo().performClick()
        inspect("$variant-null")
        rule.onNodeWithText("Filter zurücksetzen").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Einstellungen").performSemanticsAction(SemanticsActions.OnClick)
        inspect("$variant-einstellungen")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("Mein Equipment").performClick()
        inspect("$variant-equipment")
        rule.onNodeWithText("WODs anzeigen", substring = true).performClick()
        rule.waitForIdle()
        for (name in listOf("Lupo", "Palmer", "Super Legs", "Mogadishu Mile", "Linda", "Chad 1000X", "Lane", "Tommy Mac")) {
            rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
            rule.onNodeWithText(name).performClick()
            rule.waitForIdle()
            inspect("$variant-$name")
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun `Training hell`() = checkTraining("hell")

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun `Training Schrift 200 Prozent`() = checkTraining("schrift200")

    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun `Training quer`() = checkTraining("quer")

    private fun tap(text: String) {
        rule.waitUntilAtLeastOneExists(hasText(text), 5_000)
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun pass(seconds: Long) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        rule.mainClock.advanceTimeBy(300)
    }

    private fun checkTraining(variant: String) {
        rule.waitUntilAtLeastOneExists(hasText("Mehr"), 5_000)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Murph"))
        tap("Murph")
        tap("Starten")
        inspect("$variant-vorlauf")
        pass(10 + 3725)
        inspect("$variant-timer")
        tap("Stopp")
        inspect("$variant-ergebnis")
        tap("Speichern")
        rule.waitUntilAtLeastOneExists(hasText("Bestzeit 1:02:05"), 5_000)
        rule.onNodeWithText("Bestzeit 1:02:05").performScrollTo()
        inspect("$variant-bestzeit")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Cindy"))
        tap("Cindy")
        tap("Starten")
        pass(10 + 61)
        inspect("$variant-amrap")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        tap("Ja, abbrechen")
        tap("Als eigenes WOD kopieren")
        inspect("$variant-editor")
    }

    private fun inspect(name: String) {
        rule.waitForIdle()
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val hasLayout = SemanticsMatcher("hat Textlayout") { SemanticsActions.GetTextLayoutResult in it.config }
        val texts = mutableListOf<TextLayoutResult>()
        rule.onAllNodes(hasLayout, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val _ = node.config[SemanticsActions.GetTextLayoutResult].action!!(texts)
        }
        val clipped = texts.filter { it.isClipped() }.map { it.layoutInput.text.text }
        assertEquals(emptyList<String>(), clipped)
    }

    // hasVisualOverflow taugt hier nicht: Es vergleicht mit der verfügbaren statt der benutzten Breite.
    private fun TextLayoutResult.isClipped() =
        didOverflowHeight || breaksWord() || (0 until lineCount).any { getLineRight(it) > layoutInput.constraints.maxWidth + 1 }

    /** Zeilenende mitten in einem Wort, etwa „Stop|p“. */
    private fun TextLayoutResult.breaksWord() = (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        val text = layoutInput.text
        text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
}

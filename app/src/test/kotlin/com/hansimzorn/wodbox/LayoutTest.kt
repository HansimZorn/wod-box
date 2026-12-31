package com.hansimzorn.wodbox

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Kein Text darf abgeschnitten sein. Bilder zur Ansicht landen in build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayoutTest {
    @get:Rule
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
        inspect("$variant-liste")
        for (name in listOf("Danny", "Palmer")) {
            rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
            rule.onNodeWithText(name).performClick()
            inspect("$variant-$name")
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        }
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
        didOverflowHeight || (0 until lineCount).any { getLineRight(it) > layoutInput.constraints.maxWidth + 1 }
}

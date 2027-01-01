package com.hansimzorn.wodbox

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

private val unitSpace = Regex("(?<=\\d) (?=\\S)")

/** Zahl und Einheit bleiben beim Umbruch zusammen. */
private fun String.unbroken() = replace(unitSpace, "\u00A0")

/**
 * Das Workout in zwei Spalten: Mengen und Überschriften an der linken Kante, Übungen dahinter an einer
 * zweiten. Die Einrückung folgt der breitesten Menge dieses WODs. Der Block ist nur so breit wie sein
 * Inhalt, damit der Aufrufer ihn als Ganzes mittig setzen kann.
 */
@Composable
fun WorkoutText(wod: Wod, style: TextStyle, showOriginalWeights: Boolean, modifier: Modifier = Modifier) {
    val bold = style.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val indent = remember(wod, bold, density) {
        val widest = wod.blocks.flatMap { block -> block.items.map { block.amountOf(it).unbroken() } }
            .maxOf { if (it.isEmpty()) 0 else measurer.measure(it, bold, softWrap = false).size.width }
        with(density) { if (widest == 0) 0.dp else widest.toDp() + (style.fontSize * 0.45f).toDp() }
    }

    Column(modifier) {
        wod.blocks.forEachIndexed { index, block ->
            if (index > 0) Spacer(Modifier.height(14.dp))
            block.heading()?.let { Text(it, Modifier.semantics { heading() }, style = bold) }
            block.items.forEach { item ->
                Row(Modifier.semantics(mergeDescendants = true) {}) {
                    if (indent > 0.dp) Text(block.amountOf(item).unbroken(), Modifier.width(indent), softWrap = false, style = bold)
                    Text(
                        buildAnnotatedString {
                            append(item.movement)
                            item.rx?.let { rx ->
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(" ${rx.metric.unbroken()}") }
                                if (showOriginalWeights && rx.original != rx.metric) {
                                    withStyle(SpanStyle(MaterialTheme.colorScheme.onSurfaceVariant, 0.78.em)) {
                                        append(" (${rx.original.unbroken()})")
                                    }
                                }
                            }
                        },
                        style = style,
                    )
                }
            }
        }
    }
}

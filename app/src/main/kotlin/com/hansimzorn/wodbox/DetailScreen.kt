package com.hansimzorn.wodbox

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri

@Composable
fun DetailScreen(wod: Wod, equipment: List<Equipment>, onBack: () -> Unit) {
    val names = equipment.associate { it.id to it.name }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(bottom = 24.dp),
    ) {
        IconButton(onBack, Modifier.padding(4.dp)) { Icon(painterResource(R.drawable.ic_back), "Zurück") }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(wod.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Row(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimePlate(wod.time)
                Text(wod.summary(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }

            wod.blocks.forEach { BlockView(it) }
            if (wod.blocks.any { block -> block.items.any { it.rx != null } }) {
                Text(
                    "Gewichte und Höhen: Männer/Frauen",
                    Modifier.padding(top = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            wod.note?.let { Section("Hinweis") { Body(it) } }
            Section("Equipment") {
                if (wod.equipment.isEmpty()) Body("Kein Equipment nötig")
                wod.equipment.forEach { EquipmentLine(it, names.getValue(it)) }
                wod.optionalEquipment.forEach { EquipmentLine(it, "${names.getValue(it)} (optional)") }
            }
            Section("Dauer") { TimeDetails(wod) }
        }
    }
}

private fun Wod.summary() = listOfNotNull(
    category.label,
    durationMin?.let { "${type.label} $it Min." } ?: type.label,
    timeCapMin?.let { "Zeitlimit $it Min." },
    "zu zweit".takeIf { participants == 2 },
).joinToString(", ")

/** Wiederholte Blöcke tragen links eine Klammer, wie am Whiteboard in der Box. */
@Composable
private fun BlockView(block: Block) {
    val bracket = MaterialTheme.colorScheme.onSurface
    Spacer(Modifier.height(24.dp))
    block.heading()?.let {
        Text(it, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    }
    Column(
        Modifier
            .drawBehind {
                if (block.rounds > 1) {
                    val stroke = 3.dp.toPx()
                    val tick = 8.dp.toPx()
                    val x = stroke / 2
                    drawLine(bracket, Offset(x, 0f), Offset(x, size.height), stroke)
                    drawLine(bracket, Offset(0f, x), Offset(tick, x), stroke)
                    drawLine(bracket, Offset(0f, size.height - x), Offset(tick, size.height - x), stroke)
                }
            }
            .padding(start = if (block.rounds > 1) 16.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        block.items.forEach { ItemView(it) }
    }
}

@Composable
private fun ItemView(item: Item) = Column {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(item.amountLabel()) }
            append(" ${item.movement}")
        },
        style = MaterialTheme.typography.headlineLarge,
    )
    item.rx?.let {
        Text(
            buildAnnotatedString {
                append(it.metric)
                withStyle(
                    SpanStyle(MaterialTheme.colorScheme.onSurfaceVariant, 16.sp, FontWeight.Normal)
                ) { append(" (${it.original})") }
            },
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

@Composable
private fun TimeDetails(wod: Wod) {
    val time = wod.time
    Body(
        when (time.basis) {
            TimeBasis.FIXED -> "${time.label()}, fest vorgegeben"
            TimeBasis.BENCHMARK -> "${time.label()}, aus Vergleichswerten"
            TimeBasis.ESTIMATE -> "${time.label()}, geschätzt"
        }
    )
    if (time.rangeMin != null && time.rangeMax != null) Body("Spanne ${rangeLabel(time.rangeMin, time.rangeMax)}")
    time.sources.forEach { SourceLink("${rangeLabel(it.low, it.high)}, ", it.url) }
    wod.typicalScore?.let { Body("Typisches Ergebnis: $it") }
    wod.scoreSource?.let { SourceLink("", it) }
}

@Composable
private fun SourceLink(prefix: String, url: String) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = "Quelle im Browser öffnen") {
                try {
                    uriHandler.openUri(url)
                } catch (_: IllegalArgumentException) {
                    Toast.makeText(context, "Kein Browser gefunden", Toast.LENGTH_SHORT).show()
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append(prefix)
                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                    append(url.toUri().host.orEmpty().removePrefix("www."))
                }
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun EquipmentLine(id: String, label: String) = Row(
    Modifier.padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    EquipmentIcon(id, contentDescription = null)
    Body(label)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        Modifier.padding(top = 28.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
    )
    content()
}

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

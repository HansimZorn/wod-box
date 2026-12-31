package com.hansimzorn.wodbox

import android.widget.Toast
import androidx.activity.compose.LocalActivity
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat

/** Immer weiß auf dunklem Hintergrund, unabhängig vom Hell- oder Dunkelmodus. */
@Composable
fun DetailScreen(wod: Wod, equipment: List<Equipment>, onBack: () -> Unit) {
    val names = equipment.associate { it.id to it.name }
    LightStatusBarIcons()
    MaterialTheme(DarkColors, typography = MaterialTheme.typography) {
        Surface(Modifier.fillMaxSize().wodBackdrop(wod), color = Color.Transparent, contentColor = Color.White) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "Zurück") }
                    TimePlate(wod.time)
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Poster(wod)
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
    }
}

/** Dunkler Hintergrund im Ton der Zeitscheibe, darauf groß die ersten beiden Geräte des WODs. */
@Composable
private fun Modifier.wodBackdrop(wod: Wod): Modifier {
    val tone = lerp(DarkColors.background, TimeBucket.of(wod.time.typicalMin).plate.color, 0.35f)
    val gradient = Brush.verticalGradient(listOf(tone, DarkColors.background))
    val pictures = wod.equipment.take(2).map { painterResource(equipmentIcon(it)) }
    return drawBehind {
        drawRect(gradient)
        val faint = Color.White.copy(alpha = 0.08f)
        val side = size.minDimension
        if (pictures.isEmpty()) {
            // Ohne Equipment: die Scheibe selbst
            val center = Offset(size.width * 0.8f, size.height * 0.4f)
            drawCircle(faint, side * 0.55f, center, style = Stroke(side * 0.09f))
            drawCircle(faint, side * 0.2f, center)
        }
        val corners = listOf(Offset(size.width - side * 0.75f, side * 0.1f), Offset(-side * 0.25f, size.height - side * 0.9f))
        pictures.zip(corners).forEach { (picture, corner) ->
            translate(corner.x, corner.y) {
                rotate(-18f, Offset(side / 2, side / 2)) {
                    with(picture) { draw(Size(side, side), colorFilter = ColorFilter.tint(faint)) }
                }
            }
        }
    }
}

@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

@Composable
private fun Poster(wod: Wod) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
        wod.name,
        Modifier.semantics { heading() },
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displaySmall,
    )
    Text(wod.summary(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    wod.blocks.forEach { block ->
        Spacer(Modifier.height(14.dp))
        block.heading()?.let {
            Text(
                it,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
        block.items.forEach { ItemLine(block, it) }
    }
    if (wod.blocks.any { block -> block.items.any { it.rx != null } }) {
        Text(
            "Gewichte und Höhen: Männer/Frauen",
            Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun Wod.summary() = listOfNotNull(
    category.label,
    durationMin?.let { "${type.label} $it Min." } ?: type.label,
    timeCapMin?.let { "Zeitlimit $it Min." },
    "zu zweit".takeIf { participants == 2 },
).joinToString(", ")

/** Zahl und Einheit bleiben beim Umbruch zusammen. */
private fun String.unbroken() = replace(' ', '\u00A0')

@Composable
private fun ItemLine(block: Block, item: Item) = Text(
    buildAnnotatedString {
        val amount = block.amountOf(item).unbroken()
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(amount) }
        append(if (amount.isEmpty()) item.movement else " ${item.movement}")
        item.rx?.let {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(" ${it.metric.unbroken()}") }
            withStyle(SpanStyle(MaterialTheme.colorScheme.onSurfaceVariant, 14.sp)) { append(" (${it.original.unbroken()})") }
        }
    },
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.headlineMedium,
)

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

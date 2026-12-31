package com.hansimzorn.wodbox

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@DrawableRes
fun equipmentIcon(id: String): Int = when (id) {
    "barbell" -> R.drawable.eq_barbell
    "dumbbells" -> R.drawable.eq_dumbbells
    "kettlebell" -> R.drawable.eq_kettlebell
    "pullup_bar" -> R.drawable.eq_pullup_bar
    "box" -> R.drawable.eq_box
    "rings" -> R.drawable.eq_rings
    "ghd" -> R.drawable.eq_ghd
    "rower" -> R.drawable.eq_rower
    "wallball" -> R.drawable.eq_wallball
    "jump_rope" -> R.drawable.eq_jump_rope
    "running" -> R.drawable.eq_running
    "bench" -> R.drawable.eq_bench
    "rope" -> R.drawable.eq_rope
    "vest" -> R.drawable.eq_vest
    else -> R.drawable.eq_unknown // Gerät aus einem neueren Katalog, per Import
}

/** Symbol in Texthöhe, wächst mit der Schriftgröße. */
@Composable
fun EquipmentIcon(id: String, contentDescription: String?) = Icon(
    painterResource(equipmentIcon(id)),
    contentDescription,
    Modifier.size(with(LocalDensity.current) { 26.sp.toDp() }),
)

@Composable
fun EquipmentIcons(equipment: List<Equipment>) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    equipment.forEach { EquipmentIcon(it.id, it.name) }
}

@Composable
fun FavoriteButton(favorite: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    IconToggleButton(favorite, onToggle, modifier) {
        Icon(painterResource(if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline), "Favorit")
    }

@Composable
fun ConfirmDialog(question: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(question) },
    confirmButton = {
        TextButton({
            onDismiss()
            onConfirm()
        }) { Text(confirm) }
    },
    dismissButton = { TextButton(onDismiss) { Text("Zurück") } },
)

fun Modifier.plate(plate: Plate, edge: Color) = drawBehind {
    val r = size.minDimension / 2
    drawCircle(plate.color, r)
    if (plate == Plate.WHITE) drawCircle(edge, r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
    drawCircle(plate.onColor.copy(alpha = 0.55f), r - 4.dp.toPx(), style = Stroke(1.5.dp.toPx()))
}

/** Dauer als Hantelscheibe. Wächst mit der Schriftgröße, damit die Zahl immer hineinpasst. */
@Composable
fun TimePlate(time: WodTime, modifier: Modifier = Modifier) {
    val plate = TimeBucket.of(time.typicalMin).plate
    val diameter = with(LocalDensity.current) { 26.sp.toDp() * 1.5f + 12.sp.toDp() * 3f }
    val description = time.label()
    Box(
        modifier
            .size(diameter)
            .plate(plate, MaterialTheme.colorScheme.onSurfaceVariant)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val small = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 13.sp)
            if (time.isApproximate) Text("ca.", color = plate.onColor, style = small)
            Text(
                time.typicalMin.roundToInt().toString(),
                color = plate.onColor,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, lineHeight = 26.sp),
            )
            Text("Min.", color = plate.onColor, style = small)
        }
    }
}

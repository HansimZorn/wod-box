package com.hansimzorn.wodbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp

private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value

private fun Filter.mine() =
    setOfNotNull(Facet.FAVORITES.takeIf { favoritesOnly }, Facet.NEVER_DONE.takeIf { neverDone })

/** Equipment und Zeit, immer sichtbar. */
@Composable
fun MainFilters(
    catalog: Catalog,
    myEquipment: Set<String>,
    filter: Filter,
    onFilter: (Filter) -> Unit,
    onEditEquipment: () -> Unit,
    onCreate: () -> Unit,
    onSettings: () -> Unit,
) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .clickable(onClickLabel = "Equipment ändern", role = Role.Button, onClick = onEditEquipment)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Mein Equipment", style = MaterialTheme.typography.titleLarge)
            val mine = catalog.equipment.filter { it.id in myEquipment }
            if (mine.isEmpty()) {
                Text("Nichts, nur WODs ohne Equipment", style = MaterialTheme.typography.bodyLarge)
            } else {
                EquipmentIcons(mine)
            }
        }
        IconButton(onCreate) { Icon(painterResource(R.drawable.ic_add), "Eigenes WOD anlegen") }
        IconButton(onSettings, Modifier.padding(end = 4.dp)) { Icon(painterResource(R.drawable.ic_settings), "Einstellungen") }
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TimeBucket.entries.forEach { bucket ->
            TimeToggle(
                bucket,
                checked = bucket in filter.times,
                // Ohne Auswahl gelten alle Zeiten, deshalb sind dann alle Scheiben farbig.
                active = filter.times.isEmpty() || bucket in filter.times,
                onToggle = { onFilter(filter.copy(times = filter.times.toggle(bucket))) },
            )
        }
    }
}

@Composable
private fun TimeToggle(bucket: TimeBucket, checked: Boolean, active: Boolean, onToggle: () -> Unit) {
    val diameter = max(56.dp, with(LocalDensity.current) { 16.sp.toDp() * 3.7f })
    val edge = MaterialTheme.colorScheme.onSurfaceVariant
    val plate = bucket.plate
    Box(
        Modifier
            .size(diameter)
            .clip(CircleShape)
            .toggleable(checked, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = bucket.label }
            .then(
                if (active) {
                    Modifier.plate(plate, edge)
                } else {
                    Modifier.drawBehind { drawCircle(edge, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.dp.toPx())) }
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            bucket.short,
            Modifier.clearAndSetSemantics { },
            color = if (active) plate.onColor else edge,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp, lineHeight = 20.sp),
        )
    }
}

@Composable
fun MoreFilters(filter: Filter, onFilter: (Filter) -> Unit) = Column(Modifier.padding(horizontal = 16.dp)) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        filter.query,
        { onFilter(filter.copy(query = it)) },
        Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text("Name oder Übung") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
    val active = listOf(filter.focus, filter.types, filter.categories, filter.participants, filter.mine()).count { it.isNotEmpty() }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .toggleable(filter.withSubstitute, role = Role.Switch) { onFilter(filter.copy(withSubstitute = it)) }
                .heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(filter.withSubstitute, onCheckedChange = null)
            Text("Mit Ersatz", style = MaterialTheme.typography.bodyLarge)
        }
        TextButton({ expanded = !expanded }) {
            Text(
                when {
                    expanded -> "Weniger"
                    active > 0 -> "Mehr ($active aktiv)"
                    else -> "Mehr"
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    if (expanded) {
        ChipGroup("Schwerpunkt", Focus.entries, Focus::label, filter.focus) { onFilter(filter.copy(focus = it)) }
        ChipGroup("Format", WodType.entries, WodType::label, filter.types) { onFilter(filter.copy(types = it)) }
        ChipGroup("Kategorie", Category.entries, Category::label, filter.categories) { onFilter(filter.copy(categories = it)) }
        ChipGroup("Personen", listOf(1, 2), { if (it == 1) "allein" else "zu zweit" }, filter.participants) {
            onFilter(filter.copy(participants = it))
        }
        ChipGroup("Meine", listOf(Facet.FAVORITES, Facet.NEVER_DONE), Facet::label, filter.mine()) {
            onFilter(filter.copy(favoritesOnly = Facet.FAVORITES in it, neverDone = Facet.NEVER_DONE in it))
        }
    }
}

@Composable
fun <T> ChipGroup(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: Set<T>,
    onChange: (Set<T>) -> Unit,
) {
    Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                option in selected,
                onClick = { onChange(selected.toggle(option)) },
                label = { Text(label(option)) },
            )
        }
    }
}

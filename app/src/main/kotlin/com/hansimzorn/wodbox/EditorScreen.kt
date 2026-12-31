package com.hansimzorn.wodbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

const val MAX_NAME = 100
const val MAX_NOTE = 1000

private val Item.Unit.label
    get() = when (this) {
        Item.Unit.REPS -> "Wdh."
        Item.Unit.METERS -> "Meter"
        Item.Unit.SECONDS -> "Sekunden"
        Item.Unit.MILES -> "Meilen"
    }

private fun <T> List<T>.replace(index: Int, value: T) = mapIndexed { i, old -> if (i == index) value else old }

private fun <T> List<T>.without(index: Int) = filterIndexed { i, _ -> i != index }

@Composable
fun EditorScreen(
    draft: Draft,
    equipment: List<Equipment>,
    onChange: (Draft) -> Unit,
    onSave: (Wod) -> Unit,
    onDiscard: () -> Unit,
) {
    var showProblems by rememberSaveable { mutableStateOf(false) }
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    BackHandler { askDiscard = true }
    if (askDiscard) {
        ConfirmDialog("Eingaben verwerfen?", "Ja, verwerfen", onDiscard, onDismiss = { askDiscard = false })
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        IconButton({ askDiscard = true }, Modifier.padding(4.dp)) { Icon(painterResource(R.drawable.ic_back), "Zurück") }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (draft.id == null) "Eigenes WOD" else "WOD bearbeiten",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            Field("Name", draft.name, MAX_NAME) { onChange(draft.copy(name = it)) }
            ChipGroup("Format", WodType.entries, WodType::label, setOf(draft.type)) { chosen ->
                (chosen - draft.type).firstOrNull()?.let { onChange(draft.copy(type = it)) }
            }
            Field("Dauer in Minuten", draft.minutes, 5, keyboard = KeyboardType.Decimal) { onChange(draft.copy(minutes = it)) }
            if (draft.type != WodType.AMRAP) {
                Field("Zeitlimit in Minuten", draft.timeCap, 4, keyboard = KeyboardType.Number) { onChange(draft.copy(timeCap = it)) }
            }

            draft.blocks.forEachIndexed { index, block ->
                BlockEditor(
                    index, block,
                    several = draft.blocks.size > 1,
                    onChange = { onChange(draft.copy(blocks = draft.blocks.replace(index, it))) },
                    onDelete = { onChange(draft.copy(blocks = draft.blocks.without(index))) },
                )
            }
            OutlinedButton({ onChange(draft.copy(blocks = draft.blocks + DraftBlock())) }) { Text("Weiteren Abschnitt anlegen") }
            HorizontalDivider()
            Text("Alles Weitere ist freiwillig.", style = MaterialTheme.typography.bodyLarge)
            ChipGroup("Equipment", equipment, Equipment::name, equipment.filter { it.id in draft.equipment }.toSet()) { chosen ->
                onChange(draft.copy(equipment = chosen.map { it.id }.toSet()))
            }
            ChipGroup("Schwerpunkt", Focus.entries, Focus::label, draft.focus) { onChange(draft.copy(focus = it)) }
            ChipGroup("Personen", listOf(1, 2), { if (it == 1) "allein" else "zu zweit" }, setOf(draft.participants)) { chosen ->
                (chosen - draft.participants).firstOrNull()?.let { onChange(draft.copy(participants = it)) }
            }
            Field("Hinweis", draft.note, MAX_NOTE, singleLine = false) { onChange(draft.copy(note = it)) }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val problems = draft.problems()
            if (showProblems) {
                problems.forEach {
                    Text(
                        it,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            BigButton("Speichern") { if (problems.isEmpty()) onSave(draft.toWod()) else showProblems = true }
        }
    }
}

@Composable
private fun BlockEditor(index: Int, block: DraftBlock, several: Boolean, onChange: (DraftBlock) -> Unit, onDelete: () -> Unit) {
    HorizontalDivider()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (several) "Abschnitt ${index + 1}" else "Übungen",
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        if (several) TextButton(onDelete) { Text("Abschnitt entfernen") }
    }
    Field("Runden", block.rounds, 3, keyboard = KeyboardType.Number) { onChange(block.copy(rounds = it)) }
    Field("Schema, z. B. 21-15-9", block.repScheme, 40) { onChange(block.copy(repScheme = it)) }
    if (several || block.label.isNotEmpty()) {
        Field("Name, z. B. Buy-In", block.label, 40) { onChange(block.copy(label = it)) }
    }
    block.items.forEachIndexed { i, item ->
        ItemEditor(
            item,
            onChange = { onChange(block.copy(items = block.items.replace(i, it))) },
            onDelete = { onChange(block.copy(items = block.items.without(i))) },
        )
    }
    OutlinedButton({ onChange(block.copy(items = block.items + DraftItem())) }) { Text("Weitere Übung") }
}

@Composable
private fun ItemEditor(item: DraftItem, onChange: (DraftItem) -> Unit, onDelete: () -> Unit) = Row {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field("Menge", item.amount, 7, Modifier.weight(1f), KeyboardType.Decimal) { onChange(item.copy(amount = it)) }
            var expanded by remember { mutableStateOf(false) }
            Box {
                TextButton({ expanded = true }) { Text(item.unit.label) }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    Item.Unit.entries.forEach { unit ->
                        DropdownMenuItem(
                            text = { Text(unit.label) },
                            onClick = {
                                expanded = false
                                onChange(item.copy(unit = unit))
                            },
                        )
                    }
                }
            }
        }
        Field("Übung", item.movement, MAX_NAME) { onChange(item.copy(movement = it)) }
        Field("Gewicht oder Höhe", item.weight, 40) { onChange(item.copy(weight = it)) }
    }
    IconButton(onDelete) { Icon(painterResource(R.drawable.ic_delete), "Übung ${item.movement} entfernen") }
}

@Composable
private fun Field(
    label: String,
    value: String,
    maxLength: Int,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value,
    { onChange(it.take(maxLength)) },
    modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = singleLine,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
)

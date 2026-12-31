package com.hansimzorn.wodbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** [current] ist null beim ersten Start. */
@Composable
fun EquipmentScreen(catalog: Catalog, current: Set<String>?, onImport: () -> Unit, onDone: (Set<String>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(current.orEmpty()) }
    BackHandler(enabled = current != null) { onDone(chosen) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            Text(
                if (current == null) "Was hast du da?" else "Mein Equipment",
                Modifier.padding(horizontal = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                "Du siehst nur WODs, für die du alles hast. Das kannst du jederzeit ändern.",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (current == null) {
                TextButton(onImport, Modifier.padding(horizontal = 4.dp)) { Text("Sicherung einspielen") }
            }
            catalog.equipment.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(item.id in chosen, role = Role.Checkbox) {
                            chosen = if (it) chosen + item.id else chosen - item.id
                        }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EquipmentIcon(item.id, contentDescription = null)
                    Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Checkbox(item.id in chosen, onCheckedChange = null)
                }
            }
        }
        Button(
            onClick = { onDone(chosen) },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 56.dp),
        ) {
            Text(
                "${catalog.search(Filter(), UserState(chosen)).size} WODs anzeigen",
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

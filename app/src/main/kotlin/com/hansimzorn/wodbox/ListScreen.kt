package com.hansimzorn.wodbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun ListScreen(catalog: Catalog, state: LazyListState, onOpen: (Wod) -> Unit) {
    val equipmentNames = catalog.equipment.associate { it.id to it.name }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = WindowInsets.safeDrawing.asPaddingValues()) {
        item {
            Text(
                "WOD Box",
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
        }
        items(catalog.wods, key = { it.id }) { wod ->
            WodRow(wod, equipmentNames, onClick = { onOpen(wod) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun WodRow(wod: Wod, equipmentNames: Map<String, String>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimePlate(wod.time)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(wod.name, style = MaterialTheme.typography.titleLarge)
            Text(wod.type.label, color = muted, style = MaterialTheme.typography.bodyLarge)
            if (wod.equipment.isEmpty()) {
                Text("Ohne Equipment", color = muted, style = MaterialTheme.typography.bodyMedium)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    wod.equipment.forEach { EquipmentIcon(it, equipmentNames[it]) }
                }
            }
        }
    }
}

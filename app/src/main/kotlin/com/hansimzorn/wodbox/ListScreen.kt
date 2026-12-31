package com.hansimzorn.wodbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun ListScreen(
    catalog: Catalog,
    user: UserState,
    filter: Filter,
    state: LazyListState,
    onFilter: (Filter) -> Unit,
    onEditEquipment: () -> Unit,
    onCreate: () -> Unit,
    onSettings: () -> Unit,
    onFavorite: (Wod, Boolean) -> Unit,
    onOpen: (Wod) -> Unit,
) {
    val hits = remember(catalog, filter, user) { catalog.search(filter, user) }
    val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()

    val mainFilters = @Composable {
        MainFilters(
            catalog, user.equipment, filter,
            onFilter = {
                state.requestScrollToItem(0)
                onFilter(it)
            },
            onEditEquipment,
            onCreate,
            onSettings,
        )
    }

    @Composable
    fun Results(modifier: Modifier, header: @Composable () -> Unit) = LazyColumn(
        modifier,
        state,
        // Platz, damit der Zufalls-Knopf die letzte Zeile nicht verdeckt
        contentPadding = PaddingValues(bottom = bottomInset.calculateBottomPadding() + 96.dp),
    ) {
        item {
            header()
            ResultHeader(hits.size, filter.sort, onSort = { onFilter(filter.copy(sort = it)) })
            HorizontalDivider()
            if (hits.isEmpty()) NoHits(catalog.blame(filter, user), filter, onFilter, onEditEquipment)
        }
        items(hits, key = { it.wod.id }) { hit ->
            WodRow(
                hit, catalog.equipment,
                favorite = hit.wod.id in user.favorites,
                onFavorite = { onFavorite(hit.wod, it) },
                onClick = { onOpen(hit.wod) },
            )
            HorizontalDivider()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BoxWithConstraints {
            if (maxWidth > maxHeight && maxWidth >= 480.dp) {
                Row {
                    Column(Modifier.weight(0.45f).verticalScroll(rememberScrollState()).padding(bottomInset)) {
                        mainFilters()
                        MoreFilters(filter, onFilter)
                    }
                    Results(Modifier.weight(0.55f)) {}
                }
            } else {
                Column {
                    mainFilters()
                    HorizontalDivider()
                    Results(Modifier.weight(1f)) { MoreFilters(filter, onFilter) }
                }
            }
        }
        if (hits.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = { onOpen(hits.random().wod) },
                Modifier.align(Alignment.BottomEnd).padding(bottomInset).padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Text("Zufalls-WOD", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
private fun ResultHeader(count: Int, sort: Sort, onSort: (Sort) -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(
        "$count Treffer",
        Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        style = MaterialTheme.typography.titleLarge,
    )
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) { Text("Nach ${sort.label} sortiert") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            Sort.entries.forEach {
                DropdownMenuItem(text = { Text(it.label) }, onClick = { expanded = false; onSort(it) })
            }
        }
    }
}

@Composable
private fun NoHits(
    blame: Map<Facet, Int>,
    filter: Filter,
    onFilter: (Filter) -> Unit,
    onEditEquipment: () -> Unit,
) = Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
        if (blame.isEmpty()) "Mehrere Filter schließen sich zusammen aus." else "Mit einer dieser Änderungen gibt es Treffer:",
        style = MaterialTheme.typography.bodyLarge,
    )
    blame.forEach { (facet, count) ->
        if (facet == Facet.EQUIPMENT) {
            OutlinedButton(onEditEquipment) { Text("Mit mehr Equipment: $count Treffer") }
        } else {
            OutlinedButton({ onFilter(filter.without(facet)) }) { Text("Ohne Filter „${facet.label}“: $count Treffer") }
        }
    }
    Button({ onFilter(Filter(sort = filter.sort)) }) { Text("Filter zurücksetzen") }
}

@Composable
private fun WodRow(
    hit: Hit,
    equipment: List<Equipment>,
    favorite: Boolean,
    onFavorite: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val wod = hit.wod
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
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
                EquipmentIcons(equipment.filter { it.id in wod.equipment })
            }
            hit.missing?.let {
                Text("Statt ${it.name}: ${it.substitute}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        FavoriteButton(favorite, onFavorite)
    }
}

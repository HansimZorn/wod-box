package com.hansimzorn.wodbox

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class WodBoxApp : Application() {
    // shortcut: liest 46 KB beim Start im Hauptthread, auslagern, falls der Katalog stark wächst
    val catalog by lazy { parseCatalog(assets.open("wods.json").bufferedReader().use { it.readText() }) }
    val userData by lazy { openUserData(this) }

    /** Speichern überlebt Drehen und Schließen des Bildschirms. */
    val scope = MainScope()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as WodBoxApp
        setContent { WodBoxTheme { WodBox(app) } }
    }
}

private val filterSaver = Saver<Filter, String>({ Json.encodeToString(it) }, { Json.decodeFromString(it) })

/** Unterscheidet „noch nicht gelesen“ (null) von „noch nie beantwortet“ (equipment ist null). */
private class Loaded(val equipment: Set<String>?)

@Composable
private fun WodBox(app: WodBoxApp) {
    val catalog = app.catalog
    val dao = app.userData.dao()
    val loaded by remember { dao.myEquipment().map { Loaded(it) } }.collectAsState(null)
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var editEquipment by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable(stateSaver = filterSaver) { mutableStateOf(Filter()) }
    val listState = rememberLazyListState()

    Surface(Modifier.fillMaxSize()) {
        val myEquipment = (loaded ?: return@Surface).equipment
        val open = catalog.wods.find { it.id == openId }
        when {
            myEquipment == null || editEquipment -> EquipmentScreen(
                catalog,
                myEquipment,
                onDone = { chosen ->
                    app.scope.launch { dao.saveMyEquipment(chosen) }
                    editEquipment = false
                    listState.requestScrollToItem(0)
                },
            )

            open != null -> {
                BackHandler { openId = null }
                DetailScreen(open, catalog.equipment, onBack = { openId = null })
            }

            else -> ListScreen(
                catalog, myEquipment, filter, listState,
                onFilter = { filter = it },
                onEditEquipment = { editEquipment = true },
                onOpen = { openId = it.id },
            )
        }
    }
}

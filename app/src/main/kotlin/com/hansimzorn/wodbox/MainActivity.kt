package com.hansimzorn.wodbox

import android.app.Application
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class WodBoxApp : Application() {
    // shortcut: liest 150 KB beim Start im Hauptthread, auslagern, falls der Katalog stark wächst
    val catalog by lazy { parseCatalog(assets.open("wods.json").bufferedReader().use { it.readText() }) }
    val userData by lazy { openUserData(this) }

    /** Speichern überlebt Drehen und Schließen des Bildschirms. */
    val scope = MainScope()

    val bootCount by lazy { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0) }

    /** Der laufende Timer. Jede Änderung landet der Reihe nach in der Datenbank. */
    val timer = MutableStateFlow<TimerRun?>(null)

    /** Holt einen Lauf zurück, den Android samt App beendet hat. */
    val timerRestored = scope.async(start = CoroutineStart.LAZY) {
        val dao = userData.dao()
        timer.value = dao.loadTimer()?.takeIf { it.isValid(bootCount) }
        scope.launch { timer.drop(1).collect { dao.saveTimer(it) } }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        val app = application as WodBoxApp
        setContent { WodBoxTheme { WodBox(app) } }
    }
}

private inline fun <reified T> jsonSaver() = Saver<T, String>({ Json.encodeToString(it) }, { Json.decodeFromString<T>(it) })

/** Unterscheidet „noch nicht gelesen“ (null) von „noch nie beantwortet“ (user ist null). */
private class Loaded(val user: UserState?)

@Composable
private fun WodBox(app: WodBoxApp) {
    val dao = app.userData.dao()
    val loaded by remember {
        flow {
            app.timerRestored.await()
            emitAll(dao.userState().map { Loaded(it) })
        }
    }.collectAsState(null)
    val timer by app.timer.collectAsState()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var editEquipment by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = jsonSaver<Draft?>()) { mutableStateOf(null) }
    var filter by rememberSaveable(stateSaver = jsonSaver<Filter>()) { mutableStateOf(Filter()) }
    val listState = rememberLazyListState()

    Surface(Modifier.fillMaxSize()) {
        val user = (loaded ?: return@Surface).user
        val catalog = remember(user) { if (user == null) app.catalog else app.catalog.personalized(user) }
        val run = timer
        val running = run?.let { catalog.wods.find { wod -> wod.id == it.wodId } }
        val open = catalog.wods.find { it.id == openId }
        val editing = draft
        when {
            user == null || editEquipment -> EquipmentScreen(
                app.catalog,
                user?.equipment,
                onDone = { chosen ->
                    app.scope.launch { dao.saveMyEquipment(chosen) }
                    editEquipment = false
                    listState.requestScrollToItem(0)
                },
            )

            run != null && running != null -> TimerScreen(
                running, run,
                onChange = { app.timer.value = it },
                onSave = { result ->
                    app.scope.launch { dao.saveResult(result) }
                    openId = running.id
                    app.timer.value = null
                },
            )

            editing != null -> EditorScreen(
                editing, app.catalog.equipment,
                onChange = { draft = it },
                onSave = { wod ->
                    app.scope.launch { dao.saveWod(wod) }
                    openId = wod.id
                    draft = null
                },
                onDiscard = { draft = null },
            )

            open != null -> {
                BackHandler { openId = null }
                DetailScreen(
                    open, catalog.equipment, user,
                    onBack = { openId = null },
                    onFavorite = { app.scope.launch { dao.setFavorite(open.id, it) } },
                    onStart = {
                        app.timer.value = TimerRun.start(open, SystemClock.elapsedRealtime(), app.bootCount)
                    },
                    onDeleteResult = { app.scope.launch { dao.deleteResult(it.id) } },
                    // Kopiert und bearbeitet wird das Original, nicht die Fassung mit eigenem Median.
                    onCopy = { draft = Draft.copyOf(original(app, user, open.id)) },
                    onEdit = { draft = Draft.edit(original(app, user, open.id)) },
                    onDelete = {
                        app.scope.launch { dao.deleteWod(open.id) }
                        openId = null
                    },
                )
            }

            else -> ListScreen(
                catalog, user, filter, listState,
                onFilter = { filter = it },
                onEditEquipment = { editEquipment = true },
                onCreate = { draft = Draft() },
                onFavorite = { wod, favorite -> app.scope.launch { dao.setFavorite(wod.id, favorite) } },
                onOpen = { openId = it.id },
            )
        }
    }
}

private fun original(app: WodBoxApp, user: UserState, id: String) = (app.catalog.wods + user.wods).first { it.id == id }

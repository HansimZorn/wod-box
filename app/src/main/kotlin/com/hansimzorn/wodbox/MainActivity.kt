package com.hansimzorn.wodbox

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException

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

    val import = MutableStateFlow<ImportState?>(null)

    /** Liest und prüft die Datei. Gespeichert wird erst nach der Bestätigung in der Vorschau. */
    fun openImport(uri: Uri) = scope.launch {
        import.value = try {
            val file = withContext(Dispatchers.IO) {
                val input = contentResolver.openInputStream(uri) ?: throw IOException()
                parseExport(input.use(::readLimited))
            }
            ImportState.Preview(planImport(file, catalog, userData.dao().userState().first()))
        } catch (e: ImportException) {
            ImportState.Message(e.message!!)
        } catch (_: IOException) {
            ImportState.Message(UNREADABLE)
        } catch (_: SecurityException) {
            ImportState.Message(UNREADABLE)
        }
    }

    fun confirmImport(plan: ImportPlan) = scope.launch {
        userData.dao().applyImport(plan)
        import.value = ImportState.Message("Fertig, es ist alles da.")
    }

    private val updater by lazy { Updater(this) }
    val update = MutableStateFlow<UpdateState?>(null)

    /** Die Testversion hat eine andere Signatur und bekommt keine Updates. */
    val isTestVersion get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Von selbst höchstens einmal täglich und ohne Netz still; auf Knopfdruck immer mit Antwort. */
    fun checkForUpdate(manual: Boolean) = scope.launch {
        val dao = userData.dao()
        val now = System.currentTimeMillis()
        if (!manual && (isTestVersion || update.value != null || !isUpdateCheckDue(dao.lastUpdateCheck(), now))) return@launch
        try {
            val info = withContext(Dispatchers.IO) {
                updater.cleanUp()
                updater.check()
            }
            dao.saveUpdateCheck(now)
            if (info != null) update.value = UpdateState.Available(info)
            else if (manual) update.value = UpdateState.Message("Du hast die neueste Version.")
        } catch (_: IOException) {
            if (manual) update.value = UpdateState.Message("GitHub ist gerade nicht erreichbar. Prüfe deine Internetverbindung.")
        }
    }

    fun loadUpdate(info: UpdateInfo) = scope.launch {
        if (!packageManager.canRequestPackageInstalls()) {
            update.value = UpdateState.NeedsPermission(info)
            return@launch
        }
        update.value = UpdateState.Loading(0)
        try {
            withContext(Dispatchers.IO) {
                updater.download(info) { update.value = UpdateState.Loading(it) }
                updater.install()
            }
        } catch (e: UpdateException) {
            update.value = UpdateState.Message(e.message!!)
        } catch (_: IOException) {
            update.value = UpdateState.Message("Der Download wurde unterbrochen. Versuch es später noch einmal.")
        }
    }
}

private const val UNREADABLE = "Die Datei ließ sich nicht öffnen."

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        val app = application as WodBoxApp
        // Nicht nach dem Drehen und nicht aus der App-Übersicht: Da wäre es dieselbe Datei noch einmal.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openFile(intent)
        setContent { WodBoxTheme { WodBox(app) } }
    }

    override fun onStart() {
        super.onStart()
        (application as WodBoxApp).checkForUpdate(manual = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFile(intent)
    }

    private fun openFile(intent: Intent) {
        val uri = intent.data
        if (intent.action == Intent.ACTION_VIEW && uri != null) (application as WodBoxApp).openImport(uri)
    }
}

private inline fun <reified T> jsonSaver() = Saver<T, String>({ Json.encodeToString(it) }, { Json.decodeFromString<T>(it) })

@Composable
private fun WodBox(app: WodBoxApp) {
    val dao = app.userData.dao()
    val user by remember {
        flow {
            app.timerRestored.await()
            emitAll(dao.userState())
        }
    }.collectAsState(null as UserState?)
    val timer by app.timer.collectAsState()
    val import by app.import.collectAsState()
    val update by app.update.collectAsState()
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> if (uri != null) app.openImport(uri) }
    // Alle Dateitypen, weil manche Apps JSON mit falschem Typ ablegen und Android sie sonst ausgraut.
    val pickImport = { picker.launch(arrayOf("*/*")) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var editEquipment by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = jsonSaver<Draft?>()) { mutableStateOf(null) }
    var filter by rememberSaveable(stateSaver = jsonSaver<Filter>()) { mutableStateOf(Filter()) }
    val listState = rememberLazyListState()

    Surface(Modifier.fillMaxSize()) {
        import?.let { ImportDialog(it, app::confirmImport, onClose = { app.import.value = null }) }
        // Während eines Workouts stört kein Update.
        if (timer == null) {
            update?.let { UpdateDialog(it, onLoad = app::loadUpdate, onClose = { app.update.value = null }) }
        }
        val user = user ?: return@Surface
        val catalog = remember(user) { app.catalog.personalized(user) }
        val run = timer
        val running = run?.let { catalog.wods.find { wod -> wod.id == it.wodId } }
        val open = catalog.wods.find { it.id == openId }
        val editing = draft
        when {
            !user.asked || editEquipment -> EquipmentScreen(
                app.catalog,
                user.equipment.takeIf { user.asked },
                onImport = pickImport,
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

            settings -> SettingsScreen(
                app.catalog, user,
                onImport = pickImport,
                onCheckUpdate = if (app.isTestVersion) null else fun() { app.checkForUpdate(manual = true) },
                onBack = { settings = false },
            )

            else -> ListScreen(
                catalog, user, filter, listState,
                onFilter = { filter = it },
                onEditEquipment = { editEquipment = true },
                onCreate = { draft = Draft() },
                onSettings = { settings = true },
                onFavorite = { wod, favorite -> app.scope.launch { dao.setFavorite(wod.id, favorite) } },
                onOpen = { openId = it.id },
            )
        }
    }
}

private fun original(app: WodBoxApp, user: UserState, id: String) = (app.catalog.wods + user.wods).first { it.id == id }

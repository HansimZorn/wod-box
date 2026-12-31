package com.hansimzorn.wodbox

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Was gerade importiert werden soll oder schiefging. */
sealed interface ImportState {
    data class Preview(val plan: ImportPlan) : ImportState
    data class Message(val text: String) : ImportState
}

private fun fileName(backup: Boolean) = "WOD-Box-${if (backup) "Sicherung" else "Favoriten"}-${LocalDate.now()}.json"

private fun Context.share(name: String, text: String) {
    val folder = File(cacheDir, "export")
    folder.deleteRecursively()
    folder.mkdirs()
    val file = File(folder, name).apply { writeText(text) }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(name, uri)
    startActivity(Intent.createChooser(send, null))
}

private fun Context.save(uri: Uri, text: String) {
    val message = try {
        contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        "Gespeichert"
    } catch (_: IOException) {
        "Speichern hat nicht geklappt. Wähle bitte einen anderen Ort."
    }
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}

@Composable
fun SettingsScreen(
    catalog: Catalog,
    user: UserState,
    onImport: () -> Unit,
    /** null in der Testversion, die keine Updates bekommt. */
    onCheckUpdate: (() -> Unit)?,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    fun content(backup: Boolean) = if (backup) exportBackup(catalog, user) else exportShare(catalog, user)

    var savingBackup by rememberSaveable { mutableStateOf(false) }
    val saver = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) context.save(uri, content(savingBackup))
    }
    fun save(backup: Boolean) {
        savingBackup = backup
        saver.launch(fileName(backup))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 24.dp)) {
        IconButton(onBack, Modifier.padding(4.dp)) { Icon(painterResource(R.drawable.ic_back), "Zurück") }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Einstellungen", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)

            Heading("Favoriten")
            val hasFavorites = user.favorites.isNotEmpty()
            Explanation(
                if (hasFavorites) "Deine Favoriten samt eigener WODs darunter. Ergebnisse sind nicht dabei."
                else "Markiere zuerst WODs mit dem Stern."
            )
            WideButton("Favoriten teilen", hasFavorites) { context.share(fileName(false), content(false)) }
            WideOutlinedButton("Favoriten als Datei speichern", hasFavorites) { save(backup = false) }

            Heading("Vollsicherung")
            Explanation("Alles für den Handywechsel: Favoriten, eigene WODs, Ergebnisse und dein Equipment.")
            WideButton("Sicherung teilen") { context.share(fileName(true), content(true)) }
            WideOutlinedButton("Sicherung als Datei speichern") { save(backup = true) }

            Heading("Importieren")
            Explanation("Eine Datei von einem anderen Handy übernehmen. Was du schon hast, bleibt unverändert.")
            WideButton("Datei wählen", onClick = onImport)

            Heading("Version")
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            Explanation("WOD Box $version")
            if (onCheckUpdate == null) Explanation("Das ist eine Testversion. Sie aktualisiert sich nicht selbst.")
            else WideButton("Nach Updates suchen", onClick = onCheckUpdate)
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 20.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

@Composable
private fun Explanation(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun WideButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled) { Text(text, style = MaterialTheme.typography.bodyLarge) }

@Composable
private fun WideOutlinedButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }

@Composable
fun ImportDialog(state: ImportState, onConfirm: (ImportPlan) -> Unit, onClose: () -> Unit) {
    val plan = (state as? ImportState.Preview)?.plan?.takeUnless { it.isEmpty }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Import") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is ImportState.Message -> Explanation(state.text)
                    is ImportState.Preview -> {
                        state.plan.summary.split("; ").forEach { Explanation(it) }
                        Explanation(if (plan == null) "Du hast schon alles aus dieser Datei." else "Was du schon hast, bleibt unverändert.")
                    }
                }
            }
        },
        confirmButton = {
            if (plan != null) TextButton({ onConfirm(plan) }) { Text("Importieren") } else TextButton(onClose) { Text("OK") }
        },
        dismissButton = { if (plan != null) TextButton(onClose) { Text("Abbrechen") } },
    )
}

@Composable
fun UpdateDialog(state: UpdateState, onLoad: (UpdateInfo) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        // Ein laufender Download soll nicht durch Danebentippen verschwinden.
        onDismissRequest = { if (state !is UpdateState.Loading) onClose() },
        title = { Text(if (state is UpdateState.Available) "Version ${state.info.versionName} ist da" else "Update") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is UpdateState.Available -> Explanation(state.info.changes)
                    is UpdateState.Loading -> {
                        Explanation("Wird geladen und geprüft: ${state.percent} %")
                        LinearProgressIndicator({ state.percent / 100f }, Modifier.fillMaxWidth())
                    }
                    is UpdateState.Message -> Explanation(state.text)
                    is UpdateState.NeedsPermission -> {
                        Explanation("Android lässt die WOD Box noch keine Updates installieren. So erlaubst du es:")
                        Explanation("1. Tippe auf „Einstellung öffnen“.\n2. Schalte „Dieser Quelle vertrauen“ ein.\n3. Geh zurück und tippe auf „Weiter“.")
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton({ onLoad(state.info) }) { Text("Jetzt laden") }
                is UpdateState.NeedsPermission -> TextButton({ onLoad(state.info) }) { Text("Weiter") }
                is UpdateState.Message -> TextButton(onClose) { Text("OK") }
                is UpdateState.Loading -> Unit
            }
        },
        dismissButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClose) { Text("Später") }
                is UpdateState.NeedsPermission -> TextButton({
                    val settings = Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
                    context.startActivity(Intent(settings, "package:${context.packageName}".toUri()))
                }) { Text("Einstellung öffnen") }
                else -> Unit
            }
        },
    )
}

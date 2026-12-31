package com.hansimzorn.wodbox

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.core.content.IntentCompat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val RELEASES = "https://github.com/HansimZorn/wod-box/releases"
private const val MAX_INFO_BYTES = 100_000
private const val MAX_APK_BYTES = 200_000_000L
private const val DAY_MS = 24 * 3_600_000L

/** Inhalt der update.json, die die GitHub Action zu jedem Release legt. */
@Serializable
data class UpdateInfo(val versionCode: Long, val versionName: String, val sha256: String, val changes: String)

/** Das Update ist nicht vertrauenswürdig. [message] ist für die Anzeige bestimmt. */
class UpdateException(message: String) : Exception(message)

sealed interface UpdateState {
    data class Available(val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Loading(val percent: Int) : UpdateState
    data class Message(val text: String) : UpdateState
}

/** Liegt der letzte Zeitpunkt in der Zukunft, wurde die Uhr verstellt; dann lieber prüfen. */
fun isUpdateCheckDue(lastCheck: Long?, now: Long) = lastCheck == null || now - lastCheck !in 0 until DAY_MS

private val updateJson = Json { ignoreUnknownKeys = true }

/** Alle Funktionen blockieren und gehören nicht in den Hauptthread. */
class Updater(private val context: Context, private val releases: String = RELEASES) {
    val file = File(context.cacheDir, "update/wod-box.apk")

    private val packages = context.packageManager
    private val installed get() = packages.getPackageInfo(context.packageName, signingFlags)

    /** null, wenn es nichts Neueres gibt. Wirft [IOException] ohne Netz oder bei unbrauchbarer Antwort. */
    fun check(): UpdateInfo? {
        val connection = open("$releases/latest/download/update.json")
        if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null // noch kein Release
        val bytes = connection.checkedStream().use { it.readAtMost(MAX_INFO_BYTES) }
        val info = try {
            updateJson.decodeFromString<UpdateInfo>(bytes.decodeToString())
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }
        // versionName wird Teil der Download-Adresse.
        if (!info.versionName.matches(Regex("\\d+\\.\\d+\\.\\d+")) || !info.sha256.matches(Regex("[0-9a-f]{64}"))) {
            throw IOException("update.json ist ungültig")
        }
        return info.takeIf { it.versionCode > installed.longVersionCode }
    }

    /** Lädt und prüft die APK. Was die Prüfung nicht besteht, wird sofort gelöscht. */
    fun download(info: UpdateInfo, onProgress: (Int) -> Unit): File {
        file.parentFile!!.mkdirs()
        try {
            val connection = open("$releases/download/v${info.versionName}/wod-box-${info.versionName}.apk")
            val total = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            connection.checkedStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        size += read
                        if (size > MAX_APK_BYTES) throw UpdateException("Das Update ist unerwartet groß und wurde verworfen.")
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        if (total > 0) onProgress((size * 100 / total).toInt())
                    }
                }
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (sha256 != info.sha256) {
                throw UpdateException("Die Prüfsumme stimmt nicht. Der Download ist beschädigt und wurde verworfen.")
            }
            verify(info)
            return file
        } catch (e: Exception) {
            cleanUp()
            throw e
        }
    }

    private fun verify(info: UpdateInfo) {
        val archive = packages.getPackageArchiveInfo(file.path, signingFlags)
        if (archive == null || archive.packageName != context.packageName) {
            throw UpdateException("Die geladene Datei ist nicht die WOD Box und wurde verworfen.")
        }
        if (archive.signers().isEmpty() || archive.signers() != installed.signers()) {
            throw UpdateException("Die Signatur gehört nicht zu dieser App. Das Update wurde verworfen.")
        }
        if (archive.longVersionCode != info.versionCode) {
            throw UpdateException("Die geladene Version ist nicht die angekündigte und wurde verworfen.")
        }
    }

    /** Übergibt die geprüfte Datei an Android. Jede Installation wird dort einzeln bestätigt. */
    fun install() {
        val installer = packages.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("wod-box", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // Veränderlich, weil Android den Status und den Bestätigungsdialog hineinschreibt.
            val status = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(status.intentSender)
        }
    }

    fun cleanUp() {
        file.delete()
    }
}

private const val signingFlags = PackageManager.GET_SIGNING_CERTIFICATES

private fun PackageInfo.signers() = signingInfo?.apkContentsSigners.orEmpty().toSet()

private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
    connectTimeout = 15_000
    readTimeout = 15_000
}

private fun HttpURLConnection.checkedStream() =
    if (responseCode == HttpURLConnection.HTTP_OK) inputStream else throw IOException("HTTP $responseCode")

/** Empfängt von Android, wie es mit der Installation weitergeht. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WodBoxApp
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                app.update.value = null
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> app.update.value = null
            else -> app.update.value = UpdateState.Message(
                "Android hat das Update nicht installiert: " +
                    (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unbekannter Grund")
            )
        }
    }
}

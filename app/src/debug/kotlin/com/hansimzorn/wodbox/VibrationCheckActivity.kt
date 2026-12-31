package com.hansimzorn.wodbox

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Nur in der Testversion: grenzt ein, warum der Timer auf einem Handy nicht vibriert. */
class VibrationCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WodBoxTheme { Surface(Modifier.fillMaxSize()) { VibrationCheck(this) } } }
    }
}

private fun read(value: () -> Any?) = try {
    value().toString()
} catch (e: Exception) {
    e.javaClass.simpleName
}

private fun Context.facts(): List<String> {
    val vibrators = getSystemService(VibratorManager::class.java)
    val vibrator = vibrators.defaultVibrator
    val audio = getSystemService(AudioManager::class.java)
    fun system(key: String) = read { Settings.System.getString(contentResolver, key) }
    return listOf(
        "Gerät: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})",
        "App: " + read { packageManager.getPackageInfo(packageName, 0).versionName },
        "Motor vorhanden: ${vibrator.hasVibrator()}, regelbar: ${vibrator.hasAmplitudeControl()}, IDs: ${vibrators.vibratorIds.toList()}",
        "Berechtigung: ${checkSelfPermission(android.Manifest.permission.VIBRATE) == PackageManager.PERMISSION_GRANTED}",
        "Vom System erlaubt (0 = ja): " + read {
            getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow("android:vibrate", Process.myUid(), packageName)
        },
        "Hauptschalter: ${system("vibrate_on")}, Wecker: ${system("alarm_vibration_intensity")}, " +
            "Tippen: ${system("haptic_feedback_enabled")} / ${system("haptic_feedback_intensity")}",
        "Klingelmodus (0 stumm, 1 vibrieren, 2 laut): ${audio.ringerMode}",
        "Nicht stören (1 = aus): " + read { getSystemService(NotificationManager::class.java).currentInterruptionFilter },
        "Energiesparen: ${getSystemService(PowerManager::class.java).isPowerSaveMode}",
        "Laden (0 = nein, 4 = kabellos): " + read {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        },
    )
}

@Suppress("DEPRECATION")
private fun Context.attempts(view: View): List<Pair<String, () -> Any?>> {
    val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
    fun usage(usage: Int) = AudioAttributes.Builder().setUsage(usage).build()
    val alarm = usage(AudioAttributes.USAGE_ALARM)
    val pulses = VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1)
    return listOf(
        "1 Wie im Timer, mit Ton" to { Signaler(this).play(Signal.START) },
        "2 Wecker ohne Ton" to { vibrator.vibrate(VibrationEffect.createOneShot(1000, VibrationEffect.DEFAULT_AMPLITUDE), alarm) },
        "3 Wecker, volle Stärke" to { vibrator.vibrate(VibrationEffect.createOneShot(1000, 255), alarm) },
        "4 Wecker, pulsierend" to { vibrator.vibrate(pulses, alarm) },
        "5 Wie ein Anruf" to { vibrator.vibrate(pulses, usage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)) },
        "6 Alte Methode, lang" to { vibrator.vibrate(1500) },
        "7 Tipp-Feedback" to { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) },
    )
}

@Composable
private fun VibrationCheck(context: Context) {
    val view = LocalView.current
    val facts = remember { context.facts() }
    val attempts = remember { context.attempts(view) }
    val outcome = remember { mutableStateMapOf<String, String>() }
    val felt = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        Modifier.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Vibrationstest", style = MaterialTheme.typography.displaySmall)
        Text(
            "Tippe die sieben Knöpfe nacheinander an. Setz rechts den Haken, wenn du etwas gespürt hast. " +
                "Kopiere am Ende den Bericht in unseren Chat.",
            style = MaterialTheme.typography.bodyLarge,
        )
        attempts.forEach { (name, run) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button({ outcome[name] = read(run) }, Modifier.weight(1f)) { Text(name) }
                Checkbox(
                    felt[name] == true,
                    { felt[name] = it },
                    Modifier.semantics { contentDescription = "$name gespürt" },
                )
            }
        }
        BigButton("Bericht kopieren") {
            val report = facts + attempts.map { (name, _) ->
                "$name: ${if (felt[name] == true) "gespürt" else "nichts"} (${outcome[name] ?: "nicht probiert"})"
            }
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Vibrationstest", report.joinToString("\n")))
        }
        facts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

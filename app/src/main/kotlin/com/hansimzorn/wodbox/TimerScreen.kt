package com.hansimzorn.wodbox

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.util.UUID

/** Ton über die Medienlautstärke, dazu Vibration. */
internal class Signaler(context: Context) {
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

    // Ohne Zweck gelten Vibrationen bis 1 s als Tipp-Feedback und entfallen, wenn das abgeschaltet ist.
    // AudioAttributes statt VibrationAttributes, weil es diese Variante erst ab Android 13 gibt.
    private val asAlarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()

    // Der Konstruktor wirft, wenn das System gerade keinen Tonkanal frei hat. Dann bleibt die Vibration.
    private val tone = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
    } catch (_: RuntimeException) {
        null
    }

    @Suppress("DEPRECATION")
    fun play(signal: Signal) {
        val ms = when (signal) {
            Signal.START -> 700
            Signal.LAST_MINUTE -> 300
            Signal.END -> 1500
        }
        tone?.startTone(ToneGenerator.TONE_DTMF_D, ms)
        vibrator.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE), asAlarm)
    }

    fun release() = tone?.release()
}

@Composable
fun TimerScreen(wod: Wod, run: TimerRun, onChange: (TimerRun?) -> Unit, onSave: (WorkoutResult) -> Unit) {
    val context = LocalContext.current
    val signaler = remember { Signaler(context) }
    DisposableEffect(Unit) { onDispose { signaler.release() } }

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(run.startAt, run.stoppedAt) {
        while (true) {
            val next = SystemClock.elapsedRealtime()
            // Nach einer Lücke, etwa im Hintergrund, keine verspäteten Signale nachholen.
            if (next - now < 1_000) run.signals(now, next).forEach(signaler::play)
            now = next
            if (run.isOver(next)) break
            delay(100)
        }
    }
    val display by remember(run) { derivedStateOf { run.display(now) } }
    val over by remember(run) { derivedStateOf { run.isOver(now) } }
    val leadIn by remember(run) { derivedStateOf { run.isLeadIn(now) } }

    var askAbort by rememberSaveable { mutableStateOf(false) }
    BackHandler { askAbort = true }
    if (askAbort) {
        ConfirmDialog(
            if (over) "Ergebnis verwerfen?" else "Workout abbrechen?",
            confirm = if (over) "Ja, verwerfen" else "Ja, abbrechen",
            onConfirm = { onChange(null) },
            onDismiss = { askAbort = false },
        )
    }

    WodSurface(wod, Modifier.keepScreenOn()) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
            val wide = maxWidth > maxHeight
            val clock = @Composable { modifier: Modifier ->
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(wod.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when {
                            run.stoppedAt != null -> "Gestoppt"
                            over -> "Zeit ist um"
                            leadIn -> "Gleich geht es los"
                            run.limitMs != null && !run.countsDown -> "Zeitlimit ${clockLabel((run.limitMs / 1000).toInt())}"
                            else -> "Läuft"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    BasicText(
                        display,
                        Modifier.fillMaxWidth().heightIn(max = 200.dp),
                        style = MaterialTheme.typography.displaySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            lineHeight = TextUnit.Unspecified,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 170.sp, stepSize = 2.sp),
                    )
                }
            }
            val rest = @Composable { modifier: Modifier ->
                if (over) {
                    ResultForm(wod, run, now, modifier, onChange, onSave, onDiscard = { askAbort = true })
                } else {
                    RunningControls(wod, run, leadIn, modifier, onChange)
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    clock(Modifier.weight(1f).align(Alignment.CenterVertically))
                    rest(Modifier.weight(1f))
                }
            } else {
                Column {
                    clock(Modifier.fillMaxWidth())
                    rest(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RunningControls(
    wod: Wod, run: TimerRun, leadIn: Boolean, modifier: Modifier, onChange: (TimerRun?) -> Unit,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Groß genug, um es aus zwei Metern zu lesen
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        wod.blocks.forEach { block ->
            block.heading()?.let {
                Text(
                    it,
                    Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            block.items.forEach { item ->
                Text(
                    listOfNotNull(block.line(item), item.rx?.metric).joinToString(" "),
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
    }
    if (leadIn) {
        BigButton("Abbrechen", primary = false) { onChange(null) }
    } else {
        val countRounds = wod.type != WodType.FOR_TIME
        if (countRounds) Text("${run.rounds} Runden", style = MaterialTheme.typography.displaySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (countRounds) {
                BigButton("Runde fertig", Modifier.weight(3f)) { onChange(run.copy(rounds = run.rounds + 1)) }
            }
            BigButton("Stopp", Modifier.weight(2f), primary = !countRounds) {
                onChange(run.copy(stoppedAt = SystemClock.elapsedRealtime()))
            }
        }
    }
}

@Composable
private fun ResultForm(
    wod: Wod,
    run: TimerRun,
    now: Long,
    modifier: Modifier,
    onChange: (TimerRun?) -> Unit,
    onSave: (WorkoutResult) -> Unit,
    onDiscard: () -> Unit,
) = Column(
    modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    var rx by rememberSaveable { mutableStateOf(true) }
    var rounds by rememberSaveable { mutableStateOf(run.rounds.toString()) }
    var reps by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val byRounds = wod.durationMin != null

    if (byRounds) {
        NumberField("Runden", rounds, 4) { rounds = it }
        NumberField("Zusätzliche Wiederholungen", reps, 4) { reps = it }
    }
    ChipGroup("Gewicht und Ausführung", listOf(true, false), { if (it) "Rx" else "Skaliert" }, setOf(rx)) { chosen ->
        rx = (chosen - rx).firstOrNull() ?: rx
    }
    OutlinedTextField(note, { note = it.take(MAX_NOTE) }, Modifier.fillMaxWidth(), label = { Text("Notiz") })
    BigButton("Speichern") {
        onSave(
            WorkoutResult(
                id = UUID.randomUUID().toString(),
                wodId = wod.id,
                date = LocalDate.now().toString(),
                seconds = run.elapsedSeconds(now).takeUnless { byRounds },
                rounds = (rounds.toIntOrNull() ?: 0).takeIf { byRounds },
                reps = (reps.toIntOrNull() ?: 0).takeIf { byRounds },
                rx = rx,
                note = note.trim(),
            )
        )
    }
    if (run.stoppedAt != null) TextButton({ onChange(run.copy(stoppedAt = null)) }) { Text("Weiterlaufen lassen") }
    TextButton(onDiscard) { Text("Verwerfen") }
}

@Composable
private fun NumberField(label: String, value: String, digits: Int, onChange: (String) -> Unit) = OutlinedTextField(
    value,
    { text -> onChange(text.filter { it.isDigit() }.take(digits)) },
    Modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)

/** Für verschwitzte Hände: volle Breite, 72 dp hoch. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    val size = modifier.fillMaxWidth().heightIn(min = 72.dp)
    val label = @Composable { Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center) }
    // Schmaler Rand, damit kurze Wörter auch bei großer Schrift nicht umbrechen
    val padding = PaddingValues(8.dp)
    if (primary) Button(onClick, size, contentPadding = padding) { label() }
    else OutlinedButton(onClick, size, contentPadding = padding) { label() }
}

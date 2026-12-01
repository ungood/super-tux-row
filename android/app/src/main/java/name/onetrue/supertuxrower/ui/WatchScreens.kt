package name.onetrue.supertuxrower.ui

import android.media.AudioManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import name.onetrue.supertuxrower.workout.WorkoutRunner
import name.onetrue.supertuxrower.watch.WatchActions
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import name.onetrue.supertuxrower.model.formatClock
import name.onetrue.supertuxrower.model.formatSplit
import name.onetrue.supertuxrower.model.penguinName
import name.onetrue.supertuxrower.watch.Watching
import name.onetrue.supertuxrower.workout.Effort
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.WorkoutView
import kotlin.math.roundToInt

/** Heights and widths of the overlay's windows, which the service sizes. */
const val WATCH_STRIP_DP = BAR_HEIGHT
const val WATCH_METER_DP = 96

/**
 * Over the video app: the games' top bar with where you are in the workout, and under it, when
 * needed, the settings or the stats at the end.
 */
@Composable
fun WatchOverlay(actions: WatchActions) {
    val v = Watching.view
    val context = LocalContext.current
    val volume = remember { SystemVolume(context) }
    var smoothing by remember { mutableStateOf(Effort.DEFAULT_WINDOW) }
    var battery by remember { mutableStateOf(5.0) }
    var saved by remember { mutableStateOf(true) }
    if (Watching.appInFront || v == null) return
    val runner = Watching.runner
    Column {
        GameBar(
            DarkBar, volume.level, volume.muted, onVolume = volume::set, onMute = volume::toggleMute,
            paused = Watching.held, onPause = actions::pause, onResume = actions::resume,
            onSettings = {
                runner?.effort?.let { smoothing = it.window; battery = it.capacity }
                saved = true
                actions.openSettings()
            },
            onEnd = actions::end,
            canPause = v.phase != Phase.DONE,
        ) {
            val paused = pausedBecause(v)
            if (paused != null) {
                Text("Paused", style = numbers(30, FontWeight.Bold, Accent))
                Text(paused, style = numbers(24, color = InkMuted))
            } else {
                Progress(v)
            }
            Spacer(Modifier.weight(1f))
            if (v.phase != Phase.READY) {
                Text(formatSplit(v.speed), style = numbers(34, FontWeight.Bold, v.band.color()))
                Text("${v.spm.roundToInt()} spm", style = numbers(24))
                Text(formatClock(v.elapsed), style = numbers(24, color = InkMuted))
            }
        }
        when {
            v.phase == Phase.DONE && runner != null -> Over { Finished(runner, actions::keepWatching, actions::finish) }
            Watching.settingsOpen -> Over {
                SettingsPanel(
                    smoothing, battery,
                    onSmoothing = { smoothing = it; runner?.effort?.window = it; saved = false },
                    onBattery = { battery = it; runner?.effort?.capacity = it; saved = false },
                    saved = saved,
                    onSave = { actions.saveSettings(smoothing, battery); saved = true },
                    onClose = actions::resume,
                )
            }
        }
    }
}

/** The end of a workout over the video, which has paused for it. */
@Composable
private fun Finished(runner: WorkoutRunner, onKeepWatching: () -> Unit, onFinish: () -> Unit) {
    val banded = runner.results.filter { it.seconds > 0 && it.piece.band != null }
    val inBand = if (banded.isEmpty()) null else banded.sumOf { it.inBand } / banded.sumOf { it.seconds }
    Column(
        Modifier.width(720.dp).background(PanelColor, RoundedCornerShape(20.dp))
            .border(2.dp, Ice.copy(alpha = 0.7f), RoundedCornerShape(20.dp)).padding(horizontal = 36.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Label("Workout complete")
        Text(runner.workout.name, style = numbers(52, FontWeight.Bold))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Figure("Time", formatClock(runner.elapsed))
            Figure("Distance", "${runner.distance.roundToInt()} m")
            Figure("Split", if (runner.elapsed > 0) formatSplit(runner.distance / runner.elapsed) else "–")
            inBand?.let { Figure("In band", "${(it * 100).roundToInt()}%") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onKeepWatching) { Text("Keep watching (just row)", fontSize = 20.sp) }
            OutlinedButton(onFinish) { Text("Finish", fontSize = 20.sp) }
        }
    }
}

/** Why the video is waiting, if it is. */
private fun pausedBecause(v: WorkoutView): String? = when {
    v.phase == Phase.DONE -> null
    Watching.stopped -> "Take a stroke to carry on"
    Watching.videoPaused -> v.piece?.band?.let { "Row in ${it.penguinName()} to recharge" } ?: "Row harder to recharge"
    else -> null
}

/**
 * Tux Row 2D's power ladder, down the left of the video: your power, the band to row in, and in
 * a rest, the band coming up.
 */
@Composable
fun WatchMeter() {
    val v = Watching.view
    if (Watching.appInFront || v == null) return
    val target = if (v.phase == Phase.WORK) v.piece?.band else null
    val upcoming = when (v.phase) {
        Phase.READY -> v.piece?.band
        Phase.REST -> v.nextPiece?.band
        else -> null
    }
    // Only for the target's pulse and the upcoming band's blink.
    val clock by rememberInfiniteTransition(label = "meter").animateFloat(
        0f, 3600f, infiniteRepeatable(tween(3_600_000, easing = LinearEasing)), label = "clock",
    )
    val m = Watching.meter
    Canvas(Modifier.fillMaxSize()) {
        drawPowerGauge(
            m.average, target, top = 8f, bottom = size.height - 8f, left = 14.dp.toPx(), width = 28.dp.toPx(),
            clock = clock.toDouble(), upcoming = upcoming, instant = m.instant, battery = m.battery, flat = m.flat,
        )
    }
}

@Composable
private fun Progress(v: WorkoutView) {
    val piece = v.piece
    when (v.phase) {
        Phase.READY -> Text("Pick a video, then pull to start", style = numbers(28))
        Phase.WORK -> {
            Text("${v.pieceNumber}/${v.pieceCount}", style = numbers(24, color = InkMuted))
            Swatch(piece?.band)
            Text(piece?.band?.penguinName() ?: "Free", style = numbers(26))
            Text(v.goalLeft, style = numbers(30))
            v.pieceInBand?.let { Text("${(it * 100).roundToInt()}% in band", style = numbers(24, color = InkMuted)) }
        }
        Phase.REST -> {
            Text("Rest", style = numbers(26, color = InkMuted))
            Text(v.restLeft ?: "", style = numbers(30))
            v.nextPiece?.let {
                Swatch(it.band)
                Text("Next: ${it.band?.penguinName() ?: "Free"}", style = numbers(24, color = InkMuted))
            }
        }
        Phase.DONE -> Text("Workout complete", style = numbers(28))
    }
}

/** The app while a video workout runs: the workout in full, and the way back to the video. */
@Composable
fun WatchingScreen(onVideo: () -> Unit, onEnd: () -> Unit) {
    val v = Watching.view ?: return
    Column(
        Modifier.fillMaxSize().background(Deep).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(Watching.runner?.workout?.name ?: "", style = MaterialTheme.typography.displaySmall, color = Ink)
        pausedBecause(v)?.let { Text("Paused: ${it.replaceFirstChar(Char::lowercase)}", style = numbers(32, FontWeight.Bold, Accent)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Progress(v)
        }
        if (v.phase != Phase.READY) {
            Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                Figure("Split", formatSplit(v.speed))
                Figure("Watts", "${v.watts.roundToInt()}")
                Figure("Rate", "${v.spm.roundToInt()} spm")
                Figure("Distance", "${v.distance.roundToInt()} m")
                Figure("Time", formatClock(v.elapsed))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onVideo) { Text(if (v.phase == Phase.DONE) "Keep watching" else "Back to the video", fontSize = 24.sp) }
            Button(onEnd, colors = ButtonDefaults.buttonColors(containerColor = PanelColor, contentColor = Ink)) {
                Text(if (v.phase == Phase.DONE) "See your stats" else "End workout", fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column {
        Label(label)
        Text(value, style = numbers(48, FontWeight.Bold))
    }
}

package name.onetrue.supertuxrower.watch

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import name.onetrue.supertuxrower.model.formatClock
import name.onetrue.supertuxrower.model.formatSplit
import name.onetrue.supertuxrower.model.targetName
import name.onetrue.supertuxrower.ui.Accent
import name.onetrue.supertuxrower.ui.BAR_HEIGHT
import name.onetrue.supertuxrower.ui.DarkBar
import name.onetrue.supertuxrower.ui.Deep
import name.onetrue.supertuxrower.ui.GameBar
import name.onetrue.supertuxrower.ui.Ice
import name.onetrue.supertuxrower.ui.Ink
import name.onetrue.supertuxrower.ui.InkMuted
import name.onetrue.supertuxrower.ui.Label
import name.onetrue.supertuxrower.ui.Over
import name.onetrue.supertuxrower.ui.PanelColor
import name.onetrue.supertuxrower.ui.SettingsPanel
import name.onetrue.supertuxrower.ui.Swatch
import name.onetrue.supertuxrower.ui.SystemVolume
import name.onetrue.supertuxrower.ui.color
import name.onetrue.supertuxrower.ui.drawPowerGauge
import name.onetrue.supertuxrower.ui.numbers
import name.onetrue.supertuxrower.watch.WatchActions
import name.onetrue.supertuxrower.watch.Watching
import name.onetrue.supertuxrower.workout.Effort
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.WorkoutRunner
import name.onetrue.supertuxrower.workout.WorkoutView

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
    Watching.videoPaused -> v.piece?.takeIf { it.band != null }?.let { "Row in ${it.targetName()} to recharge" } ?: "Row harder to recharge"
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
    // Only for the target's pulse and the upcoming band's blink.
    val clock by rememberInfiniteTransition(label = "meter").animateFloat(
        0f, 3600f, infiniteRepeatable(tween(3_600_000, easing = LinearEasing)), label = "clock",
    )
    val m = Watching.meter
    Canvas(Modifier.fillMaxSize()) {
        drawPowerGauge(m, top = 8f, bottom = size.height - 8f, left = 14.dp.toPx(), width = 28.dp.toPx(), clock = clock.toDouble())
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
            Text(piece?.targetName() ?: "Free", style = numbers(26))
            Text(v.goalLeft, style = numbers(30))
            v.pieceInBand?.let { Text("${(it * 100).roundToInt()}% in band", style = numbers(24, color = InkMuted)) }
        }
        Phase.REST -> {
            Text("Rest", style = numbers(26, color = InkMuted))
            Text(v.restLeft ?: "", style = numbers(30))
            v.nextPiece?.let {
                Swatch(it.band)
                Text("Next: ${it.targetName()}", style = numbers(24, color = InkMuted))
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

package name.onetrue.supertuxrower.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import name.onetrue.supertuxrower.model.Band
import name.onetrue.supertuxrower.model.formatClock
import name.onetrue.supertuxrower.model.formatSplit
import name.onetrue.supertuxrower.model.targetName
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.WorkoutView
import kotlin.math.roundToInt

/**
 * Where you are in the workout, for the top bar, the same in every game: the piece and what's
 * left of it, or the rest and the piece after it. [ready] is what to do before the first stroke;
 * [paused], why the workout is waiting, if it is.
 */
@Composable
fun RowScope.WorkoutProgress(v: WorkoutView, ready: String = "Pull to start", paused: String? = null) {
    if (paused != null) {
        Text("Paused", style = numbers(30, FontWeight.Bold, Accent))
        Text(paused, style = numbers(24, color = InkMuted))
        return
    }
    val piece = v.piece
    when (v.phase) {
        Phase.READY -> Text(ready, style = numbers(28))
        Phase.WORK -> {
            Text("${v.pieceNumber}/${v.pieceCount}", style = numbers(24, color = InkMuted))
            Swatch(piece?.band)
            Text(piece?.targetName() ?: "Free", style = numbers(26))
            Text(v.goalLeft, style = numbers(30))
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

/**
 * Your numbers, for the right of the top bar, the same in every game: split (in the colour of
 * your band), stroke rate, time in band if there's a band to be in, and time.
 */
@Composable
fun RowScope.RowingNumbers(speed: Double, spm: Double, band: Band, elapsed: Double, inBand: Double? = null) {
    Text(formatSplit(speed), style = numbers(34, FontWeight.Bold, band.color()))
    Text("${spm.roundToInt()} spm", style = numbers(24))
    inBand?.let { Text("${(it * 100).roundToInt()}% in band", style = numbers(24, color = InkMuted)) }
    Text(formatClock(elapsed), style = numbers(24, color = InkMuted))
}

/** Both, as video mode and Tux Row 2D show them. */
@Composable
fun RowScope.WorkoutStrip(v: WorkoutView, simulated: Boolean, ready: String = "Pull to start", paused: String? = null) {
    if (simulated) SimulatedBadge()
    WorkoutProgress(v, ready, paused)
    Spacer(Modifier.weight(1f))
    if (v.phase != Phase.READY) RowingNumbers(v.speed, v.spm, v.band, v.elapsed, v.pieceInBand)
}

package name.onetrue.supertuxrower.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import name.onetrue.supertuxrower.workout.Effort
import kotlin.math.roundToInt

/**
 * The smoothing slider, the same in every game and the profile editor: how many seconds your
 * power is averaged over to judge the band, from 3 (sharp) to 30 (forgiving).
 */
@Composable
fun SmoothingSlider(seconds: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier, label: Boolean = true) {
    Column(modifier) {
        if (label) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text("SMOOTHING", color = InkMuted, fontSize = 14.sp, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text(smoothingText(seconds), style = numbers(18))
            }
        }
        Slider(
            seconds.toFloat(), { onChange(it.roundToInt().toDouble()) },
            valueRange = Effort.MIN_WINDOW.toFloat()..Effort.MAX_WINDOW.toFloat(),
        )
    }
}

fun smoothingText(seconds: Double) = "${seconds.roundToInt()} s · " + when {
    seconds <= 6 -> "sharp"
    seconds <= 15 -> "steady"
    else -> "forgiving"
}

/** Difficulty: how many seconds out of the band empty the battery, 3–15. */
@Composable
fun DifficultySlider(seconds: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("DIFFICULTY", color = InkMuted, fontSize = 14.sp, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            Text("battery lasts ${seconds.roundToInt()} s out of the band", style = numbers(18))
        }
        Slider(
            seconds.toFloat(), { onChange(it.roundToInt().toDouble()) },
            valueRange = Effort.MIN_BATTERY.toFloat()..Effort.MAX_BATTERY.toFloat(),
        )
    }
}

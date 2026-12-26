package name.onetrue.supertuxrower.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colours for the [GameBar], so each game can keep its own look. */
data class BarStyle(val background: Color, val content: Color, val button: Color, val buttonContent: Color)

val IceBar = BarStyle(Ice, Deep, Deep, Ink)
val DarkBar = BarStyle(PanelColor, Ink, Deep, Ink)

/**
 * The bar across the top of every game: its own [title] on the left, then volume, settings,
 * pause and end, in the same place in all three. Volume is inline rather than in a menu, as the
 * video overlay's window can't open pop-ups.
 */
@Composable
fun GameBar(
    style: BarStyle,
    volume: Float,
    muted: Boolean,
    onVolume: (Float) -> Unit,
    onMute: () -> Unit,
    paused: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSettings: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
    canPause: Boolean = true,
    endLabel: String = "End",
    title: @Composable RowScope.() -> Unit,
) {
    val buttons = ButtonDefaults.buttonColors(containerColor = style.button, contentColor = style.buttonContent)
    Row(
        modifier.fillMaxWidth().height(BAR_HEIGHT.dp).background(style.background).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        title()
        Speaker(muted || volume == 0f, style.content, Modifier.size(44.dp).clickable(onClick = onMute).padding(8.dp))
        Slider(
            if (muted) 0f else volume, { onVolume(it) }, Modifier.width(180.dp),
            colors = SliderDefaults.colors(thumbColor = style.content, activeTrackColor = style.content, inactiveTrackColor = style.content.copy(alpha = 0.25f)),
        )
        Button(onSettings, colors = buttons) { Text("Settings", fontSize = 18.sp) }
        if (canPause) {
            if (paused) Button(onResume) { Text("Resume", fontSize = 18.sp) }
            else Button(onPause) { Text("Pause", fontSize = 18.sp) }
        }
        Button(onEnd, colors = buttons) { Text(endLabel, fontSize = 18.sp) }
    }
}

const val BAR_HEIGHT = 64

/** A speaker, crossed out when [muted]. Drawn, as the app has no icon set. */
@Composable
private fun Speaker(muted: Boolean, colour: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawPath(
            Path().apply {
                moveTo(0f, h * 0.35f); lineTo(w * 0.25f, h * 0.35f); lineTo(w * 0.55f, h * 0.1f)
                lineTo(w * 0.55f, h * 0.9f); lineTo(w * 0.25f, h * 0.65f); lineTo(0f, h * 0.65f); close()
            },
            colour,
        )
        val stroke = w * 0.08f
        if (muted) {
            drawLine(colour, Offset(w * 0.68f, h * 0.32f), Offset(w, h * 0.68f), stroke, StrokeCap.Round)
            drawLine(colour, Offset(w * 0.68f, h * 0.68f), Offset(w, h * 0.32f), stroke, StrokeCap.Round)
        } else {
            drawArc(colour, -45f, 90f, false, Offset(w * 0.45f, h * 0.25f), androidx.compose.ui.geometry.Size(w * 0.35f, h * 0.5f), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(colour, -45f, 90f, false, Offset(w * 0.4f, h * 0.08f), androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.84f), style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/**
 * The smoothing and grace settings, over the paused game. Changes apply to this workout; [onSave] keeps
 * them on the profile too.
 */
@Composable
fun SettingsPanel(
    smoothing: Double,
    battery: Double,
    onSmoothing: (Double) -> Unit,
    onBattery: (Double) -> Unit,
    saved: Boolean,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.width(680.dp).background(PanelColor, RoundedCornerShape(20.dp))
            .border(2.dp, InkMuted.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = Ink)
        Text("Paused. These apply to this workout; save them to keep them for next time.", color = InkMuted, fontSize = 18.sp)
        SmoothingSlider(smoothing, onSmoothing, Modifier.fillMaxWidth())
        GraceSlider(battery, onBattery, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            var didSave by remember { mutableStateOf(false) }
            OutlinedButton({ onSave(); didSave = true }, enabled = !saved) {
                Text(if (saved && didSave) "Saved to profile" else "Save to profile", fontSize = 18.sp)
            }
            Spacer(Modifier.weight(1f))
            Button(onClose) { Text("Done", fontSize = 18.sp) }
        }
    }
}

/** A dimmed backdrop over the whole screen with [content] in the middle, for cards over a paused game. */
@Composable
fun Over(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Deep.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        content()
    }
}

/** Android's media volume, for the video and Bob's voice: the tablet has no volume buttons. */
class SystemVolume(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    var level by mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max)
        private set
    var muted by mutableStateOf(audio.isStreamMute(AudioManager.STREAM_MUSIC))
        private set

    fun set(to: Float) {
        level = to.coerceIn(0f, 1f)
        if (muted && level > 0f) toggleMute()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).toInt().coerceIn(0, max), 0)
    }

    fun toggleMute() {
        muted = !muted
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
    }
}

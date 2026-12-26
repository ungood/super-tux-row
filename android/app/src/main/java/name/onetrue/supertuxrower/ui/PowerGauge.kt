package name.onetrue.supertuxrower.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import name.onetrue.supertuxrower.model.Band
import name.onetrue.supertuxrower.workout.PowerMeter
import kotlin.math.sin

/** The meter's width, and its distance from the edge of the screen, the same in every game. */
val GaugeWidth = 28.dp
val GaugeInset = 14.dp

/**
 * The power meter, the same in every game: a slim ladder of the bands. The marker is your judged
 * average power; a smaller pointer follows each stroke, with a trail from the average showing which
 * way it's being pulled. The target band shows the battery: full colour charged, fading halfway to
 * grey as it drains, its outline blinking when flat; with an open top, the glow and outline take
 * in every band above it too, since they count. The band coming up has a dashed edge. Between
 * pieces the ladder is grey, all but the band coming up. [clock] makes the target band pulse.
 */
internal fun DrawScope.drawPowerGauge(
    meter: PowerMeter, top: Float, bottom: Float, left: Float = 24f, width: Float = 22f, clock: Double = 0.0,
) {
    val target = meter.target
    val upcoming = meter.upcoming
    val instant = meter.instant
    val bandHeight = (bottom - top) / Band.entries.size
    val markerY = (bottom - meter.average * bandHeight).coerceIn(top, bottom)
    val pad = 6f
    // A frosted frame to sit the ladder in.
    drawRoundRect(Deep.copy(alpha = 0.55f), Offset(left - pad, top - pad), Size(width + pad * 2, bottom - top + pad * 2), CornerRadius(12f))
    drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(left - pad, top - pad), Size(width + pad * 2, bottom - top + pad * 2), CornerRadius(12f), style = Stroke(width = 2f))

    val pulse = (0.5f + 0.5f * sin(clock * 4).toFloat())
    val charge = meter.battery.coerceIn(0f, 1f)
    val blink = !meter.flat || (clock * 2) % 1.0 < 0.5
    // The bands that count: the target, and with an open top everything above it.
    val counted = target?.let { bottom - (if (meter.openTop) Band.entries.size else it.ordinal + 1) * bandHeight..bottom - it.ordinal * bandHeight }
    if (target != null && counted != null) {
        val glow = lerp(grey(target.color()), target.color(), 0.5f + 0.5f * charge)
        drawRoundRect(
            glow.copy(alpha = (0.25f + 0.2f * pulse) * charge),
            Offset(left - 5f, counted.start - 3f), Size(width + 10f, counted.endInclusive - counted.start + 6f), CornerRadius(10f),
        )
    }
    Band.entries.forEach { band ->
        val bandTop = bottom - (band.ordinal + 1) * bandHeight
        val lit = band == target
        // The target band is the battery: its colour fades towards grey, and its glow with it, but
        // only halfway, so an empty band is still plainly the band it is.
        val colour = when {
            lit -> lerp(grey(band.color()), band.color(), 0.5f + 0.5f * charge)
            meter.resting && band != upcoming -> grey(band.color())
            else -> band.color()
        }
        val segment = Offset(left, bandTop + 2f)
        val segmentSize = Size(width, bandHeight - 4f)
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(colour.copy(alpha = if (lit) 0.65f + 0.35f * charge else 0.35f), colour.copy(alpha = if (lit) 0.45f + 0.3f * charge else 0.2f)),
                startX = left, endX = left + width,
            ),
            segment, segmentSize, CornerRadius(6f),
        )
        // Your power fills the ladder from the bottom, brighter than the band behind it.
        val filled = (bandTop + bandHeight - 2f - markerY).coerceIn(0f, segmentSize.height)
        if (filled > 0f) {
            drawRoundRect(colour.copy(alpha = 0.9f), Offset(left + 4f, segment.y + segmentSize.height - filled), Size(width - 8f, filled), CornerRadius(4f))
        }
        // The band coming up has a steady dashed edge, so you can get ready for it.
        // Steady, because blinking means a flat battery.
        if (band == upcoming && band != target) {
            drawRoundRect(colour.copy(alpha = 0.45f), Offset(left - 5f, bandTop - 3f), Size(width + 10f, bandHeight + 6f), CornerRadius(10f))
            drawRoundRect(
                Color.White, Offset(left - 5f, bandTop - 3f), Size(width + 10f, bandHeight + 6f), CornerRadius(10f),
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
            )
        }
    }

    // One outline round all the bands that count.
    if (counted != null) {
        drawRoundRect(
            Color.White.copy(alpha = if (blink) 1f else 0.25f), Offset(left, counted.start + 2f),
            Size(width, counted.endInclusive - counted.start - 4f), CornerRadius(6f), style = Stroke(width = 2.5f),
        )
    }

    // The pull: a trail from the average towards your power right now, brighter the further apart.
    val instantY = (bottom - instant * bandHeight).coerceIn(top, bottom)
    run {
        val gap = kotlin.math.abs(instantY - markerY)
        // Lightened, so even Rest's grey shows against the water.
        val colour = lerp(Band.entries[instant.toInt().coerceIn(0, Band.entries.lastIndex)].color(), Color.White, 0.35f)
        val strength = (gap / bandHeight).coerceIn(0f, 1f)
        if (gap > 2f) {
            drawLine(
                Brush.verticalGradient(listOf(colour.copy(alpha = 0.15f), colour.copy(alpha = 0.6f + 0.4f * strength)), startY = markerY, endY = instantY),
                Offset(left + width + 12f, markerY), Offset(left + width + 12f, instantY), 8f + 6f * strength, StrokeCap.Round,
            )
        }
    }

    // The marker: a line across the ladder and a glowing pointer.
    val here = Band.entries[meter.average.toInt().coerceIn(0, Band.entries.lastIndex)].color()
    drawLine(Color.White, Offset(left - 4f, markerY), Offset(left + width + 4f, markerY), 3f)
    drawCircle(here.copy(alpha = 0.35f), 18f, Offset(left + width + 14f, markerY))
    drawPath(
        Path().apply {
            moveTo(left + width + 4f, markerY)
            lineTo(left + width + 24f, markerY - 12f)
            lineTo(left + width + 24f, markerY + 12f)
            close()
        },
        Color.White,
    )
    // Your power right now: a small pointer in its band's colour, over the trail.
    run {
        val colour = Band.entries[instant.toInt().coerceIn(0, Band.entries.lastIndex)].color()
        drawPath(
            Path().apply {
                moveTo(left + width + 6f, instantY)
                lineTo(left + width + 20f, instantY - 8f)
                lineTo(left + width + 20f, instantY + 8f)
                close()
            },
            colour,
        )
        drawPath(
            Path().apply {
                moveTo(left + width + 6f, instantY)
                lineTo(left + width + 20f, instantY - 8f)
                lineTo(left + width + 20f, instantY + 8f)
                close()
            },
            Deep, style = Stroke(width = 2f),
        )
    }
}

/** [colour] with its saturation gone, at the same lightness. */
private fun grey(colour: Color): Color {
    val l = 0.3f * colour.red + 0.59f * colour.green + 0.11f * colour.blue
    return Color(l, l, l, colour.alpha)
}

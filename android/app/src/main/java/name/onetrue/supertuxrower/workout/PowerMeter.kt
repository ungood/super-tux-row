package name.onetrue.supertuxrower.workout

import name.onetrue.supertuxrower.model.Band

/**
 * What the power meter shows, the same in every game: your power ([average], which is judged, and
 * the [instant] pointer, as band positions 0–6), the band to row in and the [battery], and the
 * band coming up. Between pieces ([resting]) the ladder is greyed out, all but the band coming up.
 */
data class PowerMeter(
    val average: Float = 0f,
    val instant: Float = 0f,
    val battery: Float = 1f,
    val flat: Boolean = false,
    val target: Band? = null,
    val openTop: Boolean = false,
    val upcoming: Band? = null,
    val resting: Boolean = false,
)

fun Effort.meter(target: Band?, openTop: Boolean = false, upcoming: Band? = null, resting: Boolean = false) =
    PowerMeter(averagePosition.toFloat(), instantPosition.toFloat(), battery.toFloat(), flat, target, openTop, upcoming, resting)

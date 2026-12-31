package name.onetrue.supertuxrower.workout

import name.onetrue.supertuxrower.model.Band
import name.onetrue.supertuxrower.model.Profile
import kotlin.math.min

/**
 * Your power as all three games judge it.
 *
 * Single strokes wobble too much to hold a band by (about 12% stroke to stroke), but a heavily
 * smoothed number feels sluggish, so there are two: [instant], which follows each stroke, and
 * [average], over [window] seconds (the profile's smoothing, 3–30 s), which decides the band.
 * While you're getting into a band (a new one, or with the battery flat) the average follows
 * over [FAST] seconds instead, so changing bands stays quick without the marker leaping.
 * Outside pieces, where nothing is judged, it follows over [BETWEEN] seconds, so it settles to
 * nothing in a rest and isn't left behind to leap when the next piece starts.
 *
 * Being out of the band drains a [battery] rather than counting against you at once: full at the
 * start of each band, it empties over the profile's [Profile.battery] seconds out of it (the
 * grace setting) and refills at [CHARGE] of that rate in it, so holding the band two thirds of the
 * time keeps it up. While your power is in the band but the average hasn't caught up yet
 * ([arriving]: into a new band, or back after a dip), it counts as in the band, for the battery
 * and time in band: you're there, the average just hasn't arrived. Each game decides
 * what a [flat] battery costs.
 */
class Effort(private val profile: Profile, var window: Double = DEFAULT_WINDOW) {
    private val tracker = BandTracker(profile)

    /** Watts as of the last stroke or so, eased a little so the meter doesn't jump. */
    var instant = 0.0
        private set
    /** The watts the band is judged on. */
    var average = 0.0
        private set
    /** The band [average] is in, with hysteresis at the edges. */
    val band: Band get() = tracker.band
    /**
     * Whether [average] is in the target band (above Rest, without one). Getting in takes being
     * inside its edges, where the meter shows it; once in, you stay in until [MARGIN] past one.
     */
    var inBand = false
        private set
    /** 1 is full, 0 empty. */
    var battery = 1.0
        private set
    /** Ran empty, and your power hasn't yet been back in the band for [SETTLE] seconds. */
    var flat = false
        private set
    /** Your power is in the band, but the average is still on its way there. */
    var arriving = false
        private set
    /** In the band, or [arriving] in it: what time in band counts. */
    val counts: Boolean get() = inBand || arriving
    /** Whether the average is chasing your power quickly, to show it being pulled. */
    var catchingUp = true
        private set

    private var target: Band? = null
    private var working = false
    private var openTop = false
    private var inFor = 0.0
    private var backFor = 0.0
    /** Seconds out of the band that empty a full battery; starts as the profile's, and Settings can change it. */
    var capacity = profile.battery

    /** Positions on the band scale (0–6), for the meter. */
    val instantPosition: Double get() = Band.position(profile.fraction(instant))
    val averagePosition: Double get() = Band.position(profile.fraction(average))

    /**
     * Takes your smoothed power, the band to row in (null for none), whether anything above it
     * counts too ([openTop]) and whether a piece is on; the battery only drains in one.
     */
    fun update(dt: Double, watts: Double, target: Band?, working: Boolean, openTop: Boolean = false) {
        if (target != this.target || working != this.working || openTop != this.openTop) {
            this.target = target
            this.working = working
            this.openTop = openTop
            battery = 1.0
            flat = false
            catchingUp = true
            inBand = false
            inFor = 0.0
            backFor = 0.0
        }
        instant += (watts - instant) * min(1.0, dt / EASE)
        if (flat || !working) catchingUp = true
        val follow = when {
            !working -> BETWEEN
            catchingUp -> FAST
            else -> window
        }
        average += (watts - average) * min(1.0, dt / follow)
        tracker.update(average)
        inBand = within(target, average, if (inBand) MARGIN else 0.0)
        // You're there once the average has been in the band a moment and your power is near it
        // too: passing through on the way past it isn't getting there.
        inFor = if (inBand && near(target, instant)) inFor + dt else 0.0
        if (inFor >= SETTLE) catchingUp = false
        arriving = working && !inBand && within(target, instant, 0.0)
        backFor = if (counts) backFor + dt else 0.0
        if (backFor >= SETTLE) flat = false
        battery = when {
            !working -> 1.0
            counts -> min(1.0, battery + CHARGE * dt / capacity)
            else -> (battery - dt / capacity).coerceAtLeast(0.0)
        }
        if (battery == 0.0) flat = true
    }

    /** Whether [watts] is in [target] (above Rest, without one), or within [slack] of its edges. */
    private fun within(target: Band?, watts: Double, slack: Double): Boolean {
        val fraction = profile.fraction(watts)
        return when {
            target == null -> fraction >= Band.UT2.floor - slack
            openTop || target == Band.AN -> fraction >= target.floor - slack
            else -> fraction >= target.floor - slack && fraction < target.ceiling + slack
        }
    }

    /** Coming back from a pause: a full battery, and the average quick to catch up, as at a new band. */
    fun resume() {
        battery = 1.0
        flat = false
        catchingUp = true
        inFor = 0.0
        backFor = 0.0
    }

    private fun near(target: Band?, watts: Double): Boolean {
        val fraction = profile.fraction(watts)
        return when {
            target == null -> fraction >= Band.UT2.floor - NEAR
            openTop -> fraction >= target.floor - NEAR
            else -> fraction in target.floor - NEAR..target.ceiling + NEAR
        }
    }

    companion object {
        const val MIN_WINDOW = 3.0
        const val MAX_WINDOW = 30.0
        const val DEFAULT_WINDOW = 10.0
        /** Seconds the average follows over while you're getting into a band. */
        const val FAST = 3.0
        /** Seconds the average follows over between pieces. */
        const val BETWEEN = 1.0
        /** Seconds in the band that count as being there. */
        const val SETTLE = 1.0
        /** Seconds out of the band that empty a full battery, the grace setting's range. */
        const val MIN_BATTERY = 3.0
        const val MAX_BATTERY = 15.0
        /** How far past a band's edges, as a fraction of 2k power, the average can wander and stay in it. */
        const val MARGIN = 0.03
        /** Refilling, in the band, against draining out of it. */
        const val CHARGE = 0.5
        /** How far past a band's edges, as a fraction of 2k power, your power counts as near it. */
        const val NEAR = 0.05
        /** Seconds the instant marker eases over: enough to hide the 10 updates a second, no more. */
        const val EASE = 0.25
    }
}

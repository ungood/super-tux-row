package name.onetrue.supertuxrower.workout

/** What to tell the video player. */
enum class VideoCommand { PLAY, PAUSE }

/**
 * Decides when a video and the workout clock wait for you.
 *
 * The video plays while the [Effort] battery has charge and you're rowing: out of the band too
 * long, or [stopped], and it pauses; rowing in the band again, and it plays. Stopped,
 * the workout is paused, which holds the battery still, so stopping has to pause the video
 * itself. Rests leave it playing; stopping is what they're for. The end pauses it once, for the
 * stats.
 *
 * The clock stops only when you stop rowing, judged by pulls: the flywheel speeding up, not the
 * S4's stroke events. Once you let go, the S4 keeps reporting a stroke about every 6 s while the
 * flywheel spins down, for half a minute or more. A coasting flywheel only slows; every real
 * drive speeds it up by 0.4–1 m/s (captures/row1).
 *
 * Before the first stroke nothing happens, so you can pick a video in peace.
 */
class AutoPause(private val stopAfter: Double = STOP_AFTER) {
    /** You've stopped rowing, so the workout clock waits for your next pull. */
    var stopped = false
        private set
    /** We paused the video, because the battery ran flat or you stopped. */
    var videoPaused = false
        private set
    private var lowest = Double.MAX_VALUE
    private var sincePull = 0.0
    private var finished = false

    /** Takes the flywheel's live speed, the workout's effort and phase, and returns what to tell the player now, if anything. */
    fun update(dt: Double, liveSpeed: Double, effort: Effort, phase: Phase): VideoCommand? {
        val working = phase == Phase.WORK
        lowest = minOf(lowest, liveSpeed)
        if (liveSpeed - lowest >= PULL_RISE) {
            lowest = liveSpeed
            sincePull = 0.0
            stopped = false
        } else {
            sincePull += dt
            if (working && sincePull >= stopAfter) stopped = true
        }
        return when {
            phase == Phase.DONE -> if (finished) null else {
                finished = true
                videoPaused = true
                VideoCommand.PAUSE
            }
            videoPaused && (!working || !effort.flat && !stopped && effort.counts) -> {
                videoPaused = false
                VideoCommand.PLAY
            }
            !videoPaused && working && (effort.flat || stopped) -> {
                videoPaused = true
                VideoCommand.PAUSE
            }
            else -> null
        }
    }

    companion object {
        /** Longer than the gap between strokes at an easy 14 spm (4.3 s). */
        const val STOP_AFTER = 6.0
        /** m/s: well under the smallest rise a real drive made, well over the live speed's noise. */
        const val PULL_RISE = 0.15
    }
}

package name.onetrue.supertuxrower.workout

import name.onetrue.supertuxrower.FakeRower
import name.onetrue.supertuxrower.capture
import name.onetrue.supertuxrower.model.Band
import name.onetrue.supertuxrower.model.Goal
import name.onetrue.supertuxrower.model.Piece
import name.onetrue.supertuxrower.model.Profile
import name.onetrue.supertuxrower.model.Rest
import name.onetrue.supertuxrower.model.Workout
import name.onetrue.supertuxrower.sensor.Rower
import name.onetrue.supertuxrower.testProfile
import name.onetrue.supertuxrower.wattsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class AutoPauseTest {
    private val workout = Workout(
        "Two pieces", "2 × (60 s Surge, 30 s rest)",
        listOf(Piece(Goal.Time(60), Band.TR, rest = Rest.Time(30)), Piece(Goal.Time(60), Band.TR)),
    )
    private val surge = testProfile.wattsFor(Band.TR)
    private val drift = testProfile.wattsFor(Band.UT2)

    /**
     * Steps the runner the way the watch service does, collecting the commands sent. The fake
     * rower's speed is steady, so the flywheel's surge with each drive is added here.
     */
    private class Session(workout: Workout, profile: Profile = testProfile.copy(smoothing = 3.0)) {
        val runner = WorkoutRunner(workout, profile)
        val auto = AutoPause()
        val sent = mutableListOf<VideoCommand>()
        private var t = 0.0

        fun row(rower: FakeRower, seconds: Double, dt: Double = 0.1) = repeat((seconds / dt).toInt()) {
            val s = rower.step(dt)
            t += dt
            val live = s.speed * (1 + 0.15 * sin(2 * PI * t * rower.spm / 60))
            auto.update(dt, live, runner.effort, runner.phase)?.let(sent::add)
            runner.paused = auto.stopped
            runner.update(dt, s)
        }
    }

    @Test
    fun `leaves the video alone before the first stroke`() {
        val session = Session(workout)
        session.row(FakeRower(watts = 0.0), 30.0)
        assertEquals(emptyList<VideoCommand>(), session.sent)
    }

    @Test
    fun `keeps playing in the band, even at a slow rate`() {
        val session = Session(workout)
        session.row(FakeRower(watts = surge, spm = 14.0), 50.0)
        assertEquals(emptyList<VideoCommand>(), session.sent)
    }

    @Test
    fun `pauses when the battery runs flat and plays once you're back`() {
        val session = Session(workout)
        val rower = FakeRower(watts = surge)
        session.row(rower, 15.0)
        rower.watts = drift
        session.row(rower, 4.0)
        assertEquals(emptyList<VideoCommand>(), session.sent)
        session.row(rower, 4.0)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
        rower.watts = surge
        session.row(rower, 4.0)
        assertEquals(listOf(VideoCommand.PAUSE, VideoCommand.PLAY), session.sent)
    }

    @Test
    fun `light rowing doesn't play the video`() {
        val session = Session(workout)
        val rower = FakeRower(watts = surge)
        session.row(rower, 10.0)
        rower.watts = 0.0
        session.row(rower, 15.0)
        rower.watts = testProfile.wattsFor(Band.REST)
        session.row(rower, 10.0)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
        assertFalse(session.auto.stopped)
    }

    @Test
    fun `the workout clock stops only when you stop rowing`() {
        val session = Session(workout)
        val rower = FakeRower(watts = surge)
        session.row(rower, 10.0)
        rower.watts = drift
        session.row(rower, 10.0)
        assertFalse(session.auto.stopped)
        rower.watts = 0.0
        session.row(rower, 7.0)
        assertTrue(session.auto.stopped)
        val elapsed = session.runner.elapsed
        session.row(rower, 60.0)
        assertEquals(elapsed, session.runner.elapsed, 1e-9)
        assertEquals(Phase.WORK, session.runner.phase)
    }

    @Test
    fun `stopping in a piece pauses the video, and the next pull plays it`() {
        // Forgiving settings: the battery would outlast the wait before you count as stopped.
        val session = Session(workout, testProfile.copy(smoothing = 20.0, battery = 15.0))
        val rower = FakeRower(watts = surge)
        session.row(rower, 15.0)
        rower.watts = 0.0
        session.row(rower, 7.0)
        assertTrue(session.auto.stopped)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
        // Stopped, the battery holds, so it doesn't flatten and leave you to recharge it after.
        val battery = session.runner.effort.battery
        session.row(rower, 20.0)
        assertEquals(battery, session.runner.effort.battery, 0.0)
        // Back from the pause with a full battery, so getting back into the band doesn't pause it again.
        rower.watts = surge
        session.row(rower, 15.0)
        assertEquals(listOf(VideoCommand.PAUSE, VideoCommand.PLAY), session.sent)
    }

    @Test
    fun `rests play the video`() {
        val session = Session(workout)
        val rower = FakeRower(watts = surge)
        session.row(rower, 45.0)
        rower.watts = drift
        session.row(rower, 16.0)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
        // The piece's time runs out while the battery is flat; the rest starts the video again.
        session.row(rower, 3.0)
        assertEquals(Phase.REST, session.runner.phase)
        assertEquals(listOf(VideoCommand.PAUSE, VideoCommand.PLAY), session.sent)
        rower.watts = 0.0
        session.row(rower, 25.0)
        assertEquals(listOf(VideoCommand.PAUSE, VideoCommand.PLAY), session.sent)
    }

    @Test
    fun `the end pauses the video, once`() {
        val session = Session(Workout("Short", "30 s", listOf(Piece(Goal.Time(30), Band.TR))))
        val rower = FakeRower(watts = surge)
        session.row(rower, 40.0)
        assertEquals(Phase.DONE, session.runner.phase)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
        session.row(rower, 10.0)
        assertEquals(listOf(VideoCommand.PAUSE), session.sent)
    }

    @Test
    fun `strokes the S4 reports while the flywheel coasts down don't count`() {
        // Seen on the tablet: after the last pull, a "stroke" every 6 s for half a minute. The
        // speed only falls, so the clock stops after the usual wait.
        val auto = AutoPause()
        val effort = Effort(testProfile)
        var stoppedAt = -1.0
        var t = 0.0
        while (t < 30) {
            auto.update(0.1, 3.4 * exp(-t / 8), effort, Phase.WORK)
            if (auto.stopped && stoppedAt < 0) stoppedAt = t
            t += 0.1
        }
        assertEquals(AutoPause.STOP_AFTER, stoppedAt, 0.2)
    }

    @Test
    fun `never stops the clock through a real session`() {
        val rower = Rower()
        val auto = AutoPause()
        val effort = Effort(testProfile)
        var next = 0.0
        for ((t, line) in capture("row1.jsonl")) {
            val now = (t * 1000).toLong()
            rower.handle(line, now)
            if (t < next) continue
            next = t + 0.1
            auto.update(0.1, rower.snapshot(now).liveSpeed, effort, Phase.WORK)
            assertFalse("stopped at $t s", auto.stopped)
        }
    }
}

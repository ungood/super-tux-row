package name.onetrue.supertuxrower.workout

import name.onetrue.supertuxrower.model.Band
import name.onetrue.supertuxrower.testProfile
import name.onetrue.supertuxrower.wattsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffortTest {
    private val surge = testProfile.wattsFor(Band.TR)
    private val drift = testProfile.wattsFor(Band.UT2)

    private fun Effort.row(watts: Double, seconds: Double, target: Band? = Band.TR, working: Boolean = true) =
        repeat((seconds / 0.1).toInt()) { update(0.1, watts, target, working) }

    /** Seconds until [done], rowing [watts], or -1 if it doesn't happen within [limit]. */
    private fun Effort.timeUntil(watts: Double, limit: Double = 60.0, target: Band? = Band.TR, done: Effort.() -> Boolean): Double {
        var t = 0.0
        while (t < limit) {
            update(0.1, watts, target, true)
            t += 0.1
            if (done()) return t
        }
        return -1.0
    }

    @Test
    fun `above an open-topped band counts as in it`() {
        val launch = testProfile.wattsFor(Band.AN)
        val closed = Effort(testProfile)
        repeat(100) { closed.update(0.1, launch, Band.AT, true) }
        assertFalse(closed.inBand)
        assertTrue(closed.battery < 0.5)
        val open = Effort(testProfile)
        repeat(100) { open.update(0.1, launch, Band.AT, true, openTop = true) }
        assertTrue(open.inBand)
        assertEquals(1.0, open.battery, 1e-9)
        // Below it still doesn't.
        repeat(300) { open.update(0.1, drift, Band.AT, true, openTop = true) }
        assertFalse(open.inBand)
    }

    @Test
    fun `the instant marker follows each stroke`() {
        val effort = Effort(testProfile, window = 30.0)
        effort.row(surge, 1.0)
        assertEquals(surge, effort.instant, surge * 0.02)
    }

    @Test
    fun `getting into a new band costs nothing, and the average glides there whatever the smoothing`() {
        val effort = Effort(testProfile, window = 30.0)
        // Your power's there at once, so it counts, while the average takes a few seconds rather than leaping.
        assertTrue(effort.timeUntil(surge) { counts } in 0.0..1.0)
        val glide = effort.timeUntil(surge) { inBand }
        assertTrue("glided in after $glide s", glide in 3.0..12.0)
        assertEquals(1.0, effort.battery, 1e-9)
        effort.row(surge, 10.0)
        // The next piece asks for more.
        val max = testProfile.wattsFor(Band.AN)
        assertTrue(effort.timeUntil(max, target = Band.AN) { counts } in 0.0..1.0)
        assertTrue(effort.timeUntil(max, target = Band.AN) { inBand } in 0.0..12.0)
        assertEquals(1.0, effort.battery, 1e-9)
    }

    @Test
    fun `back in the band after a dip, the battery refills while the average catches up`() {
        val effort = Effort(testProfile, window = 10.0)
        effort.row(surge, 30.0)
        effort.row(drift, 8.0)
        val low = effort.battery
        effort.row(surge, 1.0)
        assertFalse(effort.inBand)
        assertTrue(effort.counts)
        assertTrue(effort.battery > low)
    }

    @Test
    fun `just under the band never counts, however long you stay there`() {
        val effort = Effort(testProfile, window = 3.0)
        effort.row(testProfile.twoKWatts * (Band.TR.floor - 0.02), 30.0)
        assertFalse(effort.counts)
        assertTrue(effort.flat)
    }

    @Test
    fun `settled, a short dip doesn't leave the band`() {
        val effort = Effort(testProfile, window = 10.0)
        effort.row(surge, 15.0)
        effort.row(drift, 2.0)
        assertTrue(effort.inBand)
        effort.row(surge, 5.0)
        assertTrue(effort.battery > 0.99)
    }

    @Test
    fun `more smoothing rides out longer dips`() {
        for ((window, survives) in listOf(3.0 to false, 30.0 to true)) {
            val effort = Effort(testProfile, window)
            effort.row(surge, 15.0)
            effort.row(drift, 5.0)
            assertEquals("window $window", survives, effort.inBand)
        }
    }

    @Test
    fun `the battery empties over its capacity out of the band, then needs you settled back in`() {
        val effort = Effort(testProfile, window = 3.0)
        effort.row(surge, 15.0)
        val leaves = effort.timeUntil(drift) { !inBand }
        val flatAt = effort.timeUntil(drift) { flat }
        assertEquals(testProfile.battery, flatAt, 0.3)
        assertTrue(leaves < 3)
        // Back in the band: quick to get there, then a moment to count.
        val back = effort.timeUntil(surge) { !flat }
        assertTrue("back after $back s", back in Effort.SETTLE..2.0)
    }

    @Test
    fun `holding the band two thirds of the time keeps the battery up`() {
        val effort = Effort(testProfile, window = 3.0)
        effort.row(surge, 15.0)
        repeat(10) {
            effort.row(surge, 8.0)
            effort.row(drift, 4.0)
            assertFalse(effort.flat)
        }
    }

    @Test
    fun `a bigger battery lasts longer out of the band`() {
        for (seconds in listOf(Effort.MIN_BATTERY, 5.0, Effort.MAX_BATTERY)) {
            val effort = Effort(testProfile.copy(battery = seconds), window = 3.0)
            effort.row(surge, 15.0)
            effort.timeUntil(drift) { !inBand }
            assertEquals(seconds, effort.timeUntil(drift) { flat }, 0.3)
        }
    }

    @Test
    fun `rising through the band on the way past it isn't getting there`() {
        val effort = Effort(testProfile, window = 30.0)
        effort.row(testProfile.wattsFor(Band.AN), 12.0)
        assertEquals(Band.AN, effort.band)
    }

    @Test
    fun `a new band fills the battery, and rests keep it full`() {
        val effort = Effort(testProfile, window = 3.0)
        effort.row(surge, 10.0)
        effort.row(drift, 8.0)
        assertTrue(effort.battery < 0.5)
        effort.row(0.0, 20.0, target = null, working = false)
        assertEquals(1.0, effort.battery, 1e-9)
        effort.row(drift, 0.1, target = Band.AT)
        assertTrue(effort.battery > 0.95)
    }

    @Test
    fun `inside the band's edges, where the meter shows it, counts as in it`() {
        // Just over the floor: the band's hysteresis used to keep this out while the meter showed it in.
        val effort = Effort(testProfile, window = 3.0)
        effort.row(testProfile.twoKWatts * (Band.TR.floor + 0.01), 15.0)
        assertTrue(effort.inBand)
        assertEquals(1.0, effort.battery, 1e-9)
        // Once in, a little under the floor still counts.
        effort.row(testProfile.twoKWatts * (Band.TR.floor - 0.02), 10.0)
        assertTrue(effort.inBand)
    }

    @Test
    fun `outside a piece the average follows quickly, whatever the smoothing`() {
        val effort = Effort(testProfile, window = 30.0)
        effort.row(drift, 30.0, target = null, working = false)
        effort.row(surge, 3.0, target = null, working = false)
        assertEquals(surge, effort.average, surge * 0.1)
    }

    @Test
    fun `stopping in a rest brings the average to nothing within seconds, whatever the smoothing`() {
        // Settled above the bottom band in the rest, the average used to fall over the full window.
        val effort = Effort(testProfile, window = 30.0)
        effort.row(surge, 15.0)
        effort.row(drift, 5.0, target = null, working = false)
        effort.row(0.0, 5.0, target = null, working = false)
        assertEquals(0.0, effort.averagePosition, 0.05)
    }
}

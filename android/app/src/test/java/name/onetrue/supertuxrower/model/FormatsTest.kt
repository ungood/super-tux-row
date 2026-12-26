package name.onetrue.supertuxrower.model

import name.onetrue.supertuxrower.testProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatsTest {
    private fun Workout.seconds() = pieces.sumOf { it.estimatedSeconds(testProfile) + it.rest.estimatedSeconds() }

    private fun everyWorkout() = Formats.all.flatMap { f -> Formats.LENGTHS.filter(f::fits).map { f to it } }

    @Test
    fun `timed formats come out exactly the length picked`() {
        for ((format, minutes) in everyWorkout()) {
            val workout = format.workout(minutes, testProfile)
            if (workout.pieces.any { it.goal !is Goal.Time }) continue
            assertEquals(workout.name, minutes * 60.0, workout.seconds(), 1e-9)
        }
    }

    @Test
    fun `distance formats come out close to the length picked`() {
        val workout = Formats.all.first { it.name == "500m repeats" }.workout(30, testProfile)
        assertEquals(30 * 60.0, workout.seconds(), 10.0)
    }

    @Test
    fun `every piece and rest is sensible, and nothing rests before the cool-down`() {
        for ((format, minutes) in everyWorkout()) {
            val workout = format.workout(minutes, testProfile)
            for (p in workout.pieces) {
                assertTrue("${workout.name}: $p", p.estimatedSeconds(testProfile) >= 15)
                val rest = p.rest
                if (rest is Rest.Time) assertTrue("${workout.name}: $p", rest.seconds >= 5)
            }
            assertEquals(workout.name, Rest.None, workout.pieces.last().rest)
            val main = workout.pieces.filter { it.tag == Tag.WORK }
            assertEquals(workout.name, Rest.None, main.last().rest)
        }
    }

    @Test
    fun `warm-up and cool-down grow with the length`() {
        val steady = Formats.all.first { it.name == "Steady" }
        assertEquals(listOf(Tag.WORK), steady.workout(5, testProfile).pieces.map { it.tag })
        val twenty = steady.workout(20, testProfile).pieces
        assertEquals(listOf(Tag.WARM_UP, Tag.WORK, Tag.COOL_DOWN), twenty.map { it.tag })
        assertEquals(listOf(180, 900, 120), twenty.map { (it.goal as Goal.Time).seconds })
        assertEquals(listOf(300, 3000, 300), steady.workout(60, testProfile).pieces.map { (it.goal as Goal.Time).seconds })
    }

    @Test
    fun `interval formats fill the time with repeats`() {
        fun main(name: String, minutes: Int) = Formats.all.first { it.name == name }.workout(minutes, testProfile).pieces.filter { it.tag == Tag.WORK }
        assertEquals(8, main("Surges", 20).size)
        assertEquals(15, main("Sprints", 20).size)
        assertEquals(5, main("Sprints", 5).size)
        assertEquals(listOf(1, 2, 3, 2, 1).map { it * 60 }, main("Pyramid", 20).map { (it.goal as Goal.Time).seconds })
        assertEquals(4, main("Threshold", 30).size)
        assertEquals(listOf(Band.UT2, Band.UT1, Band.AT, Band.TR), main("Rate steps", 10).map { it.band })
    }

    @Test
    fun `hard pieces are open-topped, steady ones aren't`() {
        val surges = Formats.all.first { it.name == "Surges" }.workout(20, testProfile)
        assertTrue(surges.pieces.filter { it.tag == Tag.WORK }.all { it.openTop })
        assertEquals("Surge+", surges.pieces.first { it.tag == Tag.WORK }.targetName())
        val steady = Formats.all.first { it.name == "Steady" }.workout(20, testProfile)
        assertTrue(steady.pieces.none { it.openTop })
    }

    @Test
    fun `short formats only offer the lengths they fit`() {
        val five = Formats.all.filter { it.fits(5) }.map { it.name }
        assertEquals(listOf("Just row", "Recovery", "Steady", "Surges", "Sprints"), five)
    }
}

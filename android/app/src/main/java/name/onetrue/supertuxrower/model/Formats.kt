package name.onetrue.supertuxrower.model

import kotlin.math.roundToInt

/** A format's main set: its pieces, and how to write it on a card. */
class MainSet(val pieces: List<Piece>, val notation: String)

/**
 * A kind of workout that fits any length from [minMinutes]: [workout] builds it for the minutes
 * you have. [main] fills the time left after the warm-up and cool-down, which grow with the
 * length; whatever it leaves over goes into the warm-up, so time-based workouts come out exact.
 */
class Format(
    val name: String,
    val minMinutes: Int,
    private val warmUp: Boolean = true,
    private val coolDown: Boolean = true,
    private val main: (seconds: Int, profile: Profile) -> MainSet,
) {
    fun fits(minutes: Int) = minutes >= minMinutes

    fun workout(minutes: Int, profile: Profile): Workout {
        val total = minutes * 60
        val cool = if (coolDown) Formats.coolDownSeconds(minutes) else 0
        val warm = if (warmUp) Formats.warmUpSeconds(minutes) else 0
        val set = main(total - warm - cool, profile)
        val used = set.pieces.sumOf { it.estimatedSeconds(profile) + it.rest.estimatedSeconds() }
        // Distance pieces only have an estimated length, so their spare time is rounded to 5 s.
        val spare = ((total - warm - cool - used).toInt() / 5 * 5).coerceAtLeast(0)
        val pieces = buildList {
            if (warm + spare > 0) add(Piece(Goal.Time(warm + spare), Band.UT2, tag = Tag.WARM_UP))
            addAll(set.pieces)
            if (cool > 0) add(Piece(Goal.Time(cool), Band.UT2, tag = Tag.COOL_DOWN))
        }
        return Workout("$name $minutes min", set.notation, pieces)
    }
}

/** The formats, from easy to hard; see docs/workout-model.md. */
object Formats {
    val LENGTHS = listOf(5, 10, 15, 20, 30, 45, 60)
    const val DEFAULT_LENGTH = 20

    /** No warm-up under 10 minutes, where every minute counts; then 15% of the time, 2 to 5 minutes. */
    fun warmUpSeconds(minutes: Int) = if (minutes < 10) 0 else (minutes * 0.15).roundToInt().coerceIn(2, 5) * 60

    fun coolDownSeconds(minutes: Int) = if (minutes < 10) 0 else (minutes * 0.1).roundToInt().coerceIn(1, 5) * 60

    private fun timed(seconds: Int, band: Band?, rate: IntRange? = null, openTop: Boolean = false, rest: Int = 0) =
        Piece(Goal.Time(seconds), band, rate, if (rest > 0) Rest.Time(rest) else Rest.None, openTop = openTop)

    private fun floorTo(seconds: Int, step: Int) = seconds / step * step

    /** As many of [work] as fit in [seconds], [rest] seconds apart, the last without a rest. */
    private fun repeats(seconds: Int, work: Piece, workSeconds: Double, rest: Int): List<Piece> {
        val n = ((seconds + rest) / (workSeconds + rest)).toInt().coerceAtLeast(1)
        return List(n) { if (it < n - 1) work.copy(rest = Rest.Time(rest)) else work.copy(rest = Rest.None) }
    }

    private fun clock(seconds: Int) = formatClock(seconds.toDouble())

    val all = listOf(
        Format("Just row", 5, warmUp = false, coolDown = false) { s, _ ->
            MainSet(listOf(timed(s, null)), "${clock(s)}, no target")
        },
        Format("Recovery", 5, warmUp = false, coolDown = false) { s, _ ->
            MainSet(listOf(timed(s, Band.UT2)), "${clock(s)} ${Band.UT2.penguinName()}, all easy")
        },
        Format("Steady", 5) { s, _ ->
            MainSet(listOf(timed(s, Band.UT1, 19..21)), "${clock(s)} ${Band.UT1.penguinName()}, rate 19–21")
        },
        // Ten full-pressure strokes take about 20 seconds.
        Format("Power tens", 10) { s, _ ->
            val n = ((s - 60) / 240).coerceAtLeast(1)
            val pieces = List(n) { listOf(timed(220, Band.UT1, 19..21), timed(20, Band.AN)) }.flatten() +
                timed(s - n * 240, Band.UT1, 19..21)
            MainSet(pieces, "${Band.UT1.penguinName()}, rate 19–21, and 0:20 ${Band.AN.penguinName()} (about ten strokes) every 4:00")
        },
        Format("Rate steps", 10, warmUp = false) { s, _ ->
            val steps = listOf(Band.UT2 to 18..20, Band.UT1 to 20..22, Band.AT to 22..24, Band.TR to 24..26)
            val block = floorTo(s / steps.size, 15)
            val pieces = steps.mapIndexed { i, (band, rate) ->
                timed(if (i == 0) s - block * (steps.size - 1) else block, band, rate)
            }
            MainSet(pieces, "${steps.joinToString(" → ") { it.first.penguinName() }}, ${clock(block)} each, rate 18 → 26")
        },
        Format("Waves", 10) { s, _ ->
            val n = ((s + 120) / 240).coerceAtLeast(1)
            val pieces = List(n) { i ->
                listOfNotNull(timed(120, Band.AT, openTop = true), if (i < n - 1) timed(120, Band.UT1) else null)
            }.flatten()
            MainSet(pieces, "$n × 2:00 ${Band.AT.penguinName()}+, 2:00 ${Band.UT1.penguinName()} between, no stopping")
        },
        // Blocks of about a quarter of the time, 3 to 8 minutes, stretched to fill it.
        Format("Threshold", 15) { s, _ ->
            val aim = (s / 4.5).coerceIn(180.0, 480.0)
            val n = ((s + 60) / (aim + 60)).roundToInt().coerceAtLeast(1)
            val block = floorTo((s + 60) / n - 60, 15)
            MainSet(repeats(s, timed(block, Band.AT, openTop = true), block.toDouble(), 60), "$n × (${clock(block)} ${Band.AT.penguinName()}+, 1:00 rest)")
        },
        Format("Surges", 5) { s, _ ->
            val pieces = repeats(s, timed(60, Band.TR, openTop = true), 60.0, 60)
            MainSet(pieces, "${pieces.size} × (1:00 ${Band.TR.penguinName()}+, 1:00 rest)")
        },
        Format("Sprints", 5) { s, _ ->
            val pieces = repeats(s, timed(20, Band.AN), 20.0, 40)
            MainSet(pieces, "${pieces.size} × (0:20 ${Band.AN.penguinName()}, 0:40 rest)")
        },
        // Rungs of 1, 2, … k, … 2, 1 units, each followed by half its length in rest, but the last.
        Format("Pyramid", 10) { s, _ ->
            fun units(k: Int) = 1.5 * k * k - 0.5
            val k = (2..10).last { it == 2 || units(it) * 60 <= s }
            val unit = floorTo((s / units(k)).toInt(), 15)
            val rungs = (1..k) + (k - 1 downTo 1)
            val pieces = rungs.mapIndexed { i, r ->
                timed(r * unit, Band.TR, openTop = true, rest = if (i < rungs.lastIndex) floorTo(r * unit / 2, 5) else 0)
            }
            MainSet(pieces, "${rungs.joinToString(" / ") { clock(it * unit) }} ${Band.TR.penguinName()}+, rest half")
        },
        Format("500m repeats", 15) { s, profile ->
            val work = Piece(Goal.Distance(500), Band.TR, openTop = true)
            val pieces = repeats(s, work, work.estimatedSeconds(profile), 90)
            MainSet(pieces, "${pieces.size} × (500m ${Band.TR.penguinName()}+, 1:30 rest)")
        },
    )

    /** Rowing to a video carries on as this after a workout ends: open-ended, no target. */
    val openRow = Workout("Just row", "Open, no target", listOf(Piece(Goal.Open, null)))
}

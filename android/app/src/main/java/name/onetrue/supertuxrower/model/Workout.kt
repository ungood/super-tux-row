package name.onetrue.supertuxrower.model

sealed interface Goal {
    data class Time(val seconds: Int) : Goal
    data class Distance(val metres: Int) : Goal
    data class Calories(val kcal: Int) : Goal
    data object Open : Goal
}

sealed interface Rest {
    data object None : Rest
    /** Start the next piece with the next stroke. */
    data object UntilReady : Rest
    data class Time(val seconds: Int) : Rest
}

enum class Tag(val label: String) { WARM_UP("Warm-up"), WORK("Piece"), COOL_DOWN("Cool-down") }

data class Piece(
    val goal: Goal,
    /** Target band, or null for pieces without one (tests, just rowing). */
    val band: Band?,
    val rate: IntRange? = null,
    val rest: Rest = Rest.None,
    val tag: Tag = Tag.WORK,
    /** Rowing above the band counts as in it too: the band is a floor to stay over. */
    val openTop: Boolean = false,
)

/** The piece's target as the penguin games name it: "Chase", "Chase+" if anything above counts too, or "Free". */
fun Piece.targetName(): String = band?.let { it.penguinName() + if (openTop && it != Band.AN) "+" else "" } ?: "Free"

data class Workout(val name: String, val notation: String, val pieces: List<Piece>)

fun repeat(times: Int, vararg pieces: Piece): List<Piece> = List(times) { pieces.toList() }.flatten()

fun Goal.describe(): String = when (this) {
    is Goal.Time -> formatClock(seconds.toDouble())
    is Goal.Distance -> "${metres}m"
    is Goal.Calories -> "$kcal cal"
    Goal.Open -> "open"
}

/** Rough duration of a piece for this profile, for previews. */
fun Piece.estimatedSeconds(profile: Profile): Double {
    val fraction = band?.middle ?: 0.8
    return when (goal) {
        is Goal.Time -> goal.seconds.toDouble()
        is Goal.Distance -> goal.metres / profile.speedAt(fraction)
        is Goal.Calories -> goal.kcal / (Rowing.kcalPerHour(profile.twoKWatts * fraction) / 3600)
        Goal.Open -> 600.0
    }
}

fun Rest.estimatedSeconds(): Double = when (this) {
    Rest.None -> 0.0
    Rest.UntilReady -> 30.0
    is Rest.Time -> seconds.toDouble()
}


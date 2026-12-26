package se.carlsmeister.strive.workout

import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.WorkoutSet
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.activity_set
import strive.shared.generated.resources.rest_is_over
import strive.shared.generated.resources.rest_next
import strive.shared.generated.resources.rest_next_set

/** The set to do next: its exercise, its [number] among the working sets, null for a warm-up or drop set, and how many there are. */
internal data class NextSet(val exercise: String, val number: Int?, val of: Int)

/** The next set as it stands in the workout, and the [type] its values are read by. */
internal data class Planned(val set: WorkoutSet, val type: ExerciseType)

/** What the phone needs to know of a running rest. [next] and [planned] are the same set, both null when none is left. */
internal data class RestNotice(val rest: Rest, val workout: String, val workoutStartedAt: Long, val next: NextSet?, val planned: Planned?) {
    val endsAt get() = rest.endsAt
    val free get() = rest.setId == null
}

internal enum class Permission { NotAsked, Denied, Allowed }

/** The phone's side of a rest: its notification, its Live Activity, its sound and its permission. */
internal interface RestAlerts {
    /** Has the phone say at the notice's end that rest is over; replaces the notice before it and clears a delivered one. */
    suspend fun show(notice: RestNotice)

    /** Takes back what [show] planned. A "Rest is over" already delivered stays. */
    fun clear()

    /**
     * Takes down a Live Activity that still shows an ended rest; a delivered notification stays, and a phone without Live Activities does
     * nothing. Called with the app on screen and no rest running, often with nothing to take down.
     */
    fun tidy() = Unit

    /** The sound and the buzz, for a rest that ends with the app in front. */
    fun ring()

    suspend fun permission(): Permission

    /** Shows the system's dialog; true when allowed. */
    suspend fun ask(): Boolean

    fun openSettings()
}

/** For a graph no phone listens to: a staged log's, and the tests'. */
internal object NoRestAlerts : RestAlerts {
    override suspend fun show(notice: RestNotice) = Unit
    override fun clear() = Unit
    override fun ring() = Unit
    override suspend fun permission() = Permission.Allowed
    override suspend fun ask() = true
    override fun openSettings() = Unit
}

internal class RestWords(val title: String, val body: String?)

/** The string for the next set and what fills it; null when no set is left. */
internal fun nextLine(next: NextSet?): Pair<StringResource, List<Any>>? = when {
    next == null -> null
    next.number == null -> Res.string.rest_next to listOf(next.exercise)
    else -> Res.string.rest_next_set to listOf(next.exercise, next.number, next.of)
}

/** The next set while the rest runs, "Bench Press BB · 82.5 × 8"; its exercise alone before it has values, null when no set is left. */
internal fun RestNotice.plannedLine(swedish: Boolean): String? {
    val exercise = next?.exercise ?: return null
    val values = planned?.let { setText(it.set.copy(rir = null), it.type, swedish) }?.takeIf { it != "–" }
    return listOfNotNull(exercise, values).joinToString(" · ")
}

/**
 * The string for the next set once the rest is over, and what fills it; null when no set is left, and for a set without a number, which
 * the caller names by its exercise alone.
 */
internal fun RestNotice.overLine(): Pair<StringResource, List<Any>>? =
    next?.number?.let { Res.string.activity_set to listOf(next.exercise, it) }

internal suspend fun RestNotice.words() =
    RestWords(getString(Res.string.rest_is_over), nextLine(next)?.let { (line, args) -> getString(line, *args.toTypedArray()) })

package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.workout.groups

/** Minutes, rounded up to five: 40 seconds a set and its rest, a superset's round resting once; [default] where a set has no rest. */
internal fun estimatedMinutes(exercises: List<PlannedExercise>, default: Int): Int {
    // A round rests as its last set does, as in a workout; an exercise alone has a round for each set.
    val rest = groups(exercises) { it.superset }.sumOf { group ->
        (0 until group.maxOf { it.sets.size }).sumOf { round -> group.last { round < it.sets.size }.sets[round].rest ?: default }
    }
    val seconds = 40 * exercises.sumOf { it.sets.size } + rest
    return (seconds + 299) / 300 * 5
}

/** An exercise's targets in one line's parts. [sets] counts working and failure sets, [failure] their numbers; ranges run over all of them. */
internal data class TargetLine(
    val warmups: Int, val weight: ClosedRange<Double>?, val sets: Int, val reps: IntRange?, val metres: ClosedRange<Double>?, val seconds: IntRange?,
    val rir: IntRange?, val failure: List<Int>, val drops: Int, val rest: Int?,
)

/** [TargetLine.rest] is the first working set's own, null when it has none. */
internal fun targetLine(sets: List<PlannedSet>): TargetLine {
    val working = sets.filter { it.kind.numbered }
    return TargetLine(
        warmups = sets.count { it.kind == SetKind.Warmup },
        weight = spread(working.mapNotNull { it.weight }),
        sets = working.size,
        reps = span(working.mapNotNull { it.reps }),
        metres = spread(working.mapNotNull { it.metres }),
        seconds = span(working.mapNotNull { s -> s.seconds?.let { it..it } }),
        rir = span(working.mapNotNull { it.rir }),
        failure = working.indices.filter { working[it].kind == SetKind.Failure }.map { it + 1 },
        drops = sets.count { it.kind == SetKind.Drop },
        rest = working.firstOrNull()?.rest,
    )
}

private fun span(ranges: List<IntRange>): IntRange? = if (ranges.isEmpty()) null else ranges.minOf { it.first }..ranges.maxOf { it.last }

private fun spread(values: List<Double>): ClosedRange<Double>? = if (values.isEmpty()) null else values.min()..values.max()

/** The muscles a template trains: each exercise's primary one, once, in order. */
internal val Template.muscles: List<Muscle> get() = exercises.map { it.muscle }.distinct()

/**
 * The name Save as template suggests: [untitled]'s workouts take the [day], a name some template has becomes [copy]'s, others stay. Inline,
 * so that [copy] can read a string resource.
 */
internal inline fun templateName(name: String, untitled: String, day: String, taken: Set<String>, copy: (String) -> String): String {
    val own = if (name == untitled) "$name $day" else name
    return if (own in taken) copy(own) else own
}

/** The mean of the RIR goals over the working sets that have both a goal and a logged RIR, low and high; null without any. */
internal fun rirGoal(w: Workout): ClosedRange<Double>? {
    // Only sets that the summary's average RIR counts. A set without a goal is in that average and not here.
    val goals = w.exercises.filterNot { it.skipped }.flatMap { it.sets }
        .filter { it.done && it.kind != SetKind.Warmup && it.rir != null }.mapNotNull { it.rirGoal }
    return if (goals.isEmpty()) null else goals.map { it.first }.average()..goals.map { it.last }.average()
}

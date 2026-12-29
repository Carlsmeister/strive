package se.carlsmeister.strive.data

import se.carlsmeister.strive.workout.groups
import se.carlsmeister.strive.workout.restOf

/** One thing a workout did otherwise than its template; the names are the exercises'. */
internal sealed interface TemplateChange {
    data class Added(val name: String) : TemplateChange
    data class Removed(val name: String) : TemplateChange

    /** Another number of sets, warm-ups counted. */
    data class Sets(val name: String, val from: Int, val to: Int) : TemplateChange

    /** As many sets, but of other kinds. */
    data class Kinds(val name: String) : TemplateChange

    /** Seconds of rest after a set; the same change to more of the exercise's sets is one. */
    data class Rest(val name: String, val from: Int, val to: Int) : TemplateChange
    data object Order : TemplateChange
    data object Supersets : TemplateChange
}

/** What a workout changed in the template [name], and the [exercises] the template has once that is written. */
internal data class TemplateUpdate(val templateId: Long, val name: String, val changes: List<TemplateChange>, val exercises: List<PlannedExercise>)

/**
 * What the workout changed in [template]: [first] is what it opened with, [before] the workout as it stood when Finish was tapped, [finished]
 * what it left. Null when nothing counts as a change, or when no exercise would be left. Weights, reps, RIR, failure marks, skipped exercises,
 * sets not reached and additions never logged do not count, but for an exercise that took the id of a removed last one. An exercise that stays
 * keeps the template's cue and progression, and each set it opened with its own target, unless its kind changed. One swapped and then skipped
 * leaves the template's own. A null rest reads as [defaultRest].
 */
internal fun templateUpdate(template: Template, first: FirstRows, before: Workout, finished: Workout, defaultRest: Int): TemplateUpdate? {
    // Finish deletes what was never logged, so only the workout before it tells a set not reached from one taken away.
    val logged = finished.exercises.flatMap { it.sets }.map { it.id }.toSet()
    val planned = template.exercises
    // A swap keeps the row. SQLite gives the last row's id again once it is deleted, so another exercise added then reads as a swap.
    fun place(e: SessionExercise) = (e.id - first.exercise).toInt().takeIf { it in planned.indices }
    fun stayed(e: SessionExercise) = place(e)?.takeIf { planned[it].plan.exerciseId == e.exerciseId }
    val there = before.exercises.filter { it.skipped || it.sets.isNotEmpty() }
    val unpaired = (planned.indices - there.mapNotNull(::stayed)).toMutableList()
    val pairs = there.map { e ->
        // An exercise removed and added again can have any id, so it is looked for before its row reads as a swap.
        val again = unpaired.firstOrNull { planned[it].plan.exerciseId == e.exerciseId } ?: place(e).takeIf { e.skipped && it in unpaired }
        e to (stayed(e) ?: again?.also { unpaired.remove(it) })
    }
    val kept = pairs.filter { (e, own) -> own != null || !e.skipped && (place(e) != null || e.sets.any { it.id in logged }) }

    val sets = mutableListOf<TemplateChange>()
    val rests = mutableListOf<TemplateChange>()
    val exercises = kept.zip(tidy(kept.map { (e, _) -> Slot(e.id, e.superset) })) { (e, own), slot ->
        if (own == null) return@zip e.planned(slot.group)
        val plan = planned[own].plan
        if (e.skipped) return@zip plan.copy(superset = slot.group)
        val start = first.set + planned.take(own).sumOf { it.plan.sets.size }
        // A new set's id is the highest there is plus one, so from the first id here that another exercise's set holds, all came later. An id
        // given again to a set that was deleted before Finish leaves no trace, so a later set can still read as one the exercise opened with.
        val others = before.exercises.filter { it.id != e.id }.flatMap { it.sets }.map { it.id }.toSet()
        val opened = (start until start + plan.sets.size).takeWhile { it !in others }
        // With none it opened with, or one from before its place, it was added again or had every set replaced: they take the targets as they came.
        val replaced = e.sets.none { it.id in opened } || e.sets.any { it.id < start }
        val places = if (replaced) e.sets.map { it.id }.sorted() else opened
        val aimed = e.sets.map { it to plan.sets.getOrNull(places.indexOf(it.id)) }.filter { (s, target) -> target != null || s.id in logged }
            .map { (s, target) -> s to target?.takeIf { it.kind.countsWith(s.kind) } }
        fun aim(s: WorkoutSet, target: PlannedSet?) = target ?: plan.sets.lastOrNull { it.kind.countsWith(s.kind) }?.copy(kind = s.kind)
        val sameSeries = series(aimed.map { it.first.kind }) == series(plan.sets.map { it.kind })
        if (!sameSeries) {
            sets += if (aimed.size == plan.sets.size) TemplateChange.Kinds(e.name) else TemplateChange.Sets(e.name, plan.sets.size, aimed.size)
        }
        // With the series unchanged, no other line tells of a set without a target.
        rests += aimed.mapNotNull { (s, target) ->
            (if (sameSeries) aim(s, target) else target)?.let { TemplateChange.Rest(e.name, it.rest ?: defaultRest, restOf(s, defaultRest)) }
        }.filter { it.from != it.to }.distinct()
        plan.copy(superset = slot.group, sets = aimed.map { (s, target) ->
            val aim = aim(s, target) ?: return@map s.planned(e.type)
            if (restOf(s, defaultRest) == (aim.rest ?: defaultRest)) aim else aim.copy(rest = s.rest)
        })
    }

    // Among the exercises in both alone, so an added or removed one is not listed again as another order or superset.
    val both = kept.mapNotNull { (e, own) -> own?.let { Slot(it.toLong(), e.superset) } }
    val were = both.sortedBy { it.id }.map { Slot(it.id, planned[it.id.toInt()].plan.superset) }
    val changes = buildList {
        kept.filter { it.second == null }.mapTo(this) { (e, _) -> TemplateChange.Added(e.name) }
        unpaired.mapTo(this) { TemplateChange.Removed(planned[it].name) }
        addAll(sets)
        addAll(rests)
        if (both.map { it.id } != were.map { it.id }) add(TemplateChange.Order)
        if (partners(both) != partners(were)) add(TemplateChange.Supersets)
    }
    return if (changes.isEmpty() || exercises.isEmpty()) null else TemplateUpdate(template.id, template.name, changes, exercises)
}

/** How many sets each series has; a failure set is a working set. */
private fun series(kinds: List<SetKind>) = kinds.groupingBy { if (it.numbered) SetKind.Normal else it }.eachCount()

/** Who is in a superset with whom, whatever the supersets' numbers. */
private fun partners(slots: List<Slot>) = groups(slots) { it.group }.map { group -> group.map { it.id }.toSet() }.toSet()

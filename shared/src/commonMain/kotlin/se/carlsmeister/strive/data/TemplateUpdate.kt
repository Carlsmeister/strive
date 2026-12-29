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

    /** Seconds of rest after the first set that has another one. */
    data class Rest(val name: String, val from: Int, val to: Int) : TemplateChange
    data object Order : TemplateChange
    data object Supersets : TemplateChange
}

/** What a workout changed in the template [name], and the [exercises] the template has once that is written. */
internal data class TemplateUpdate(val templateId: Long, val name: String, val changes: List<TemplateChange>, val exercises: List<PlannedExercise>)

/**
 * What the workout changed in [template]: [before] is the workout as it stood when Finish was tapped, [finished] what it left. Null when
 * nothing counts as a change. Weights, reps, RIR, failure marks, skipped exercises, sets not reached and additions never logged do not count.
 * An exercise that stays keeps the template's cue and progression, and each set it opened with its own target, unless its kind changed. A null
 * rest reads as [defaultRest].
 */
internal fun templateUpdate(template: Template, before: Workout, finished: Workout, defaultRest: Int): TemplateUpdate? {
    // Finish deletes what was never logged, so only the workout before it tells a set not reached from one taken away.
    val logged = finished.exercises.flatMap { it.sets }.map { it.id }.toSet()
    val planned = template.exercises
    val unpaired = planned.indices.toMutableList()
    val pairs = before.exercises.filter { it.skipped || it.sets.isNotEmpty() }.map { e ->
        e to unpaired.firstOrNull { planned[it].plan.exerciseId == e.exerciseId }?.also { unpaired.remove(it) }
    }
    // With an exercise removed, one never logged may be a swap that was not reached, so it counts.
    val kept = pairs.filter { (e, own) -> own != null || !e.skipped && (unpaired.isNotEmpty() || e.sets.any { it.id in logged }) }

    val sets = mutableListOf<TemplateChange>()
    val rests = mutableListOf<TemplateChange>()
    val exercises = kept.zip(tidy(kept.map { (e, _) -> Slot(e.id, e.superset) })) { (e, own), slot ->
        if (own == null) return@zip e.planned(slot.group)
        val plan = planned[own].plan
        if (e.skipped) return@zip plan.copy(superset = slot.group)
        val aimed = aimed(e.sets, plan.sets, logged)
        if (series(aimed.map { it.first.kind }) != series(plan.sets.map { it.kind })) {
            sets += if (aimed.size == plan.sets.size) TemplateChange.Kinds(e.name) else TemplateChange.Sets(e.name, plan.sets.size, aimed.size)
        }
        aimed.firstOrNull { (s, target) -> target != null && restOf(s, defaultRest) != (target.rest ?: defaultRest) }?.let { (s, target) ->
            rests += TemplateChange.Rest(e.name, target?.rest ?: defaultRest, restOf(s, defaultRest))
        }
        plan.copy(superset = slot.group, sets = aimed.map { (s, target) ->
            val aim = target ?: plan.sets.lastOrNull { it.kind.countsWith(s.kind) }?.copy(kind = s.kind) ?: return@map s.planned(e.type)
            if (restOf(s, defaultRest) == (aim.rest ?: defaultRest)) aim else aim.copy(rest = s.rest)
        })
    }

    // Among the exercises in both alone, so an added or removed one is not listed again as another order or superset.
    val stayed = kept.mapNotNull { (e, own) -> own?.let { Slot(it.toLong(), e.superset) } }
    val were = stayed.sortedBy { it.id }.map { Slot(it.id, planned[it.id.toInt()].plan.superset) }
    val changes = buildList {
        kept.filter { it.second == null }.mapTo(this) { (e, _) -> TemplateChange.Added(e.name) }
        unpaired.mapTo(this) { TemplateChange.Removed(planned[it].name) }
        addAll(sets)
        addAll(rests)
        if (stayed.map { it.id } != were.map { it.id }) add(TemplateChange.Order)
        if (partners(stayed) != partners(were)) add(TemplateChange.Supersets)
    }
    return if (changes.isEmpty()) null else TemplateUpdate(template.id, template.name, changes, exercises)
}

/**
 * The sets that count, in the workout's order, each with its target in [plan], null for a set added or made another kind. An added set never
 * [logged] is left out. The sets the workout opened with have the targets in order; when some are deleted, a target is passed over for one with
 * the set's own kind and goals, so a deleted set takes its target with it.
 */
private fun aimed(sets: List<WorkoutSet>, plan: List<PlannedSet>, logged: Set<Long>): List<Pair<WorkoutSet, PlannedSet?>> {
    // A new set's id is the highest yet and a change of kind or place keeps it, so the lowest ids are the sets the workout opened with.
    // shortcut: a set deleted and another added reads as none deleted, until a set stores which target it came from.
    val opened = sets.sortedBy { it.id }.take(plan.size)
    var next = 0
    val targets = opened.mapIndexed { i, s ->
        // Ends where every set after this one still has a target, so with no set missing it holds no other than next.
        val open = next..plan.size - opened.size + i
        val at = open.firstOrNull { plan[it].kind.countsWith(s.kind) && plan[it].reps == s.repGoal && plan[it].rir == s.rirGoal } ?: next
        next = at + 1
        s.id to plan[at].takeIf { it.kind.countsWith(s.kind) }
    }.toMap()
    return sets.filter { it.id in targets || it.id in logged }.map { it to targets[it.id] }
}

/** How many sets each series has; a failure set is a working set. */
private fun series(kinds: List<SetKind>) = kinds.groupingBy { if (it.numbered) SetKind.Normal else it }.eachCount()

/** Who is in a superset with whom, whatever the supersets' numbers. */
private fun partners(slots: List<Slot>) = groups(slots) { it.group }.map { group -> group.map { it.id }.toSet() }.toSet()

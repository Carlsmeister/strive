package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Slot
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.TemplateExercise
import se.carlsmeister.strive.data.join
import se.carlsmeister.strive.data.leave
import se.carlsmeister.strive.data.tidy
import se.carlsmeister.strive.workout.groups

/**
 * An exercise in the editor. [key] tells it from the same exercise elsewhere in the template; [weighing] shows its Target weight row before it
 * has a weight.
 */
internal data class DraftExercise(val key: Long, val exercise: TemplateExercise, val weighing: Boolean = false)

/** A template as the editor holds it until Save. */
internal data class TemplateDraft(val name: String = "", val note: String = "", val exercises: List<DraftExercise> = emptyList()) {
    /** Whether it can be saved. */
    val ready: Boolean get() = name.isNotBlank() && exercises.isNotEmpty()
    val plans: List<PlannedExercise> get() = exercises.map { it.exercise.plan }

    /** A superset's exercises together, every other exercise alone. */
    val blocks: List<List<DraftExercise>> get() = groups(exercises) { it.exercise.plan.superset }
}

internal fun Template.draft(): TemplateDraft = TemplateDraft(name, note, exercises.mapIndexed { i, e -> DraftExercise(i + 1L, e) })

/** Whether name, note or plans differ, ignoring spaces around name and note and the numbers of the supersets. */
internal fun TemplateDraft.differsFrom(other: TemplateDraft): Boolean =
    name.trim() != other.name.trim() || note.trim() != other.note.trim() || renumbered(plans) != renumbered(other.plans)

/** The supersets numbered in the order they appear: [join] can give a pair parted and joined again a new number. */
private fun renumbered(plans: List<PlannedExercise>): List<PlannedExercise> {
    val order = plans.mapNotNull { it.superset }.distinct()
    return plans.map { plan -> plan.copy(superset = plan.superset?.let { order.indexOf(it).toLong() }) }
}

/** [picked] last, with three empty sets each; two or more can be a [superset] of their own. */
internal fun TemplateDraft.add(picked: List<Exercise>, superset: Boolean): TemplateDraft {
    val key = (exercises.maxOfOrNull { it.key } ?: 0) + 1
    val group = if (superset && picked.size > 1) (plans.mapNotNull { it.superset }.maxOrNull() ?: 0) + 1 else null
    return copy(exercises = exercises + picked.mapIndexed { i, e ->
        DraftExercise(key + i, TemplateExercise(PlannedExercise(e.id, List(3) { PlannedSet() }, superset = group), e.name, e.type, e.primary, e.unit))
    })
}

internal fun TemplateDraft.change(key: Long, to: (DraftExercise) -> DraftExercise): TemplateDraft =
    copy(exercises = exercises.map { if (it.key == key) to(it) else it })

internal fun DraftExercise.plan(to: (PlannedExercise) -> PlannedExercise) = copy(exercise = exercise.copy(plan = to(exercise.plan)))

internal fun TemplateDraft.sets(key: Long, to: (List<PlannedSet>) -> List<PlannedSet>): TemplateDraft =
    change(key) { e -> e.plan { it.copy(sets = to(it.sets)) } }

private val TemplateDraft.slots get() = exercises.map { Slot(it.key, it.exercise.plan.superset) }

/** The exercises in the order and the supersets of [slots]; one not there is gone. */
private fun TemplateDraft.placed(slots: List<Slot>): TemplateDraft {
    val byKey = exercises.associateBy { it.key }
    return copy(exercises = slots.map { slot -> byKey.getValue(slot.id).plan { it.copy(superset = slot.group) } })
}

internal fun TemplateDraft.remove(key: Long): TemplateDraft = placed(tidy(slots.filter { it.id != key }))

/** The block at [block] moves to the place [to] among the [TemplateDraft.blocks]; stops at the ends. */
internal fun TemplateDraft.move(block: Int, to: Int): TemplateDraft {
    val out = blocks.toMutableList()
    out.add(to.coerceIn(out.indices), out.removeAt(block))
    return copy(exercises = out.flatten())
}

/** [partner] joins [key]'s superset, which takes the progression of [key]: the screen has one switch for all of it. */
internal fun TemplateDraft.join(key: Long, partner: Long): TemplateDraft =
    placed(join(slots, key, partner)).progress(key, exercises.first { it.key == key }.exercise.plan.progression)

internal fun TemplateDraft.leave(key: Long): TemplateDraft = placed(leave(slots, key))

/** Turns the progression of the exercise, and of its whole superset, [on] or off. */
internal fun TemplateDraft.progress(key: Long, on: Boolean): TemplateDraft = copy(exercises = blocks.flatMap { block ->
    if (block.any { it.key == key }) block.map { e -> e.plan { it.copy(progression = on) } } else block
})

/** One more set like the last, its type and rest too. */
internal fun List<PlannedSet>.addCopy(): List<PlannedSet> = this + (lastOrNull() ?: PlannedSet())

/** Gives every set below [index] its [aims]. */
internal fun List<PlannedSet>.sameForTheRest(index: Int, aims: List<Aim>): List<PlannedSet> =
    mapIndexed { i, set -> if (i > index) aims.fold(set) { s, aim -> s.with(aim, this[index]) } else set }

/** The set with [from]'s value. Not by way of a field: that shows the default for a rest not set. */
private fun PlannedSet.with(aim: Aim, from: PlannedSet): PlannedSet = when (aim) {
    Aim.Reps -> copy(reps = from.reps)
    Aim.Rir -> copy(rir = from.rir)
    Aim.Metres -> copy(metres = from.metres)
    Aim.Seconds -> copy(seconds = from.seconds)
    Aim.Rest -> copy(rest = from.rest)
    Aim.Weight -> copy(weight = from.weight)
}

/** The set at [index] as a [kind]. Only working and failure sets have the target weight: one that becomes such a set takes it, one that stops loses its. */
internal fun List<PlannedSet>.withKind(index: Int, kind: SetKind): List<PlannedSet> = mapIndexed { i, s ->
    when {
        i != index -> s
        kind.numbered == s.kind.numbered -> s.copy(kind = kind)
        else -> s.copy(kind = kind, weight = if (kind.numbered) firstOrNull { it.kind.numbered }?.weight else null)
    }
}

/** Working and failure sets take [weight]; null clears every set's. */
internal fun List<PlannedSet>.weigh(weight: Double?): List<PlannedSet> =
    map { if (weight == null || it.kind.numbered) it.copy(weight = weight) else it }

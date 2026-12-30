package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.TemplateExercise
import se.carlsmeister.strive.data.WeightUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TemplateDraftTest {
    /** Exercises with the keys 1, 2, … and one set each. */
    private fun draft(vararg supersets: Long?) = TemplateDraft("Push A", "", supersets.mapIndexed { i, superset ->
        val plan = PlannedExercise(exerciseId = i + 11L, sets = listOf(PlannedSet()), superset = superset)
        DraftExercise(i + 1L, TemplateExercise(plan, "Exercise ${i + 1}", ExerciseType.WeightReps, Muscle.Chest, null))
    })

    private fun picked(id: Long) = Exercise(
        id, "Picked $id", emptyList(), Muscle.Back, emptyList(), "", "", ExerciseType.Time, perSide = false, step = null, bar = null,
        category = Category.Strength, stepsEn = "", tipsEn = "", stepsSv = "", tipsSv = "", mark = null, note = null, unit = WeightUnit.Lb,
    )

    private fun DraftExercise.planned(to: (PlannedExercise) -> PlannedExercise) = copy(exercise = exercise.copy(plan = to(exercise.plan)))

    private val TemplateDraft.keys get() = exercises.map { it.key }
    private val TemplateDraft.supersets get() = plans.map { it.superset }

    @Test
    fun aTemplateOpensAsADraftOfItself() {
        val exercises = draft(1, 1, null).exercises.map { it.exercise }
        val opened = Template(7, "Push A", "Heavy", archived = false, exercises, lastDone = null).draft()
        assertEquals(TemplateDraft("Push A", "Heavy", exercises.mapIndexed { i, e -> DraftExercise(i + 1L, e) }), opened)
        assertEquals(exercises.map { it.plan }, opened.plans)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), opened.blocks.map { block -> block.map { it.key } })
    }

    @Test
    fun sameForTheRestCopiesTheAimsToEverySetBelow() {
        val sets = listOf(
            PlannedSet(reps = 8..10, rir = 2..2, rest = 90), PlannedSet(), PlannedSet(SetKind.Drop, reps = 5..5, rest = 60),
        )
        val aims = listOf(Aim.Reps, Aim.Rir)
        assertEquals(
            listOf(sets[0], PlannedSet(reps = 8..10, rir = 2..2), PlannedSet(SetKind.Drop, reps = 8..10, rir = 2..2, rest = 60)),
            sets.sameForTheRest(0, aims),
        )
        assertEquals(listOf(sets[0], sets[1], PlannedSet(SetKind.Drop, rest = 60)), sets.sameForTheRest(1, aims))
        assertEquals(
            PlannedSet(reps = 5..5, metres = 40.0, seconds = 90),
            listOf(PlannedSet(reps = 8..10, metres = 40.0, seconds = 90), PlannedSet(reps = 5..5))
                .sameForTheRest(0, listOf(Aim.Metres, Aim.Seconds))[1],
        )
    }

    @Test
    fun onlyARealChangeCounts() {
        val d = draft(null, null)
        assertFalse(d.differsFrom(d))
        assertFalse(d.change(1) { it.copy(weighing = true) }.differsFrom(d))
        assertFalse(d.copy(name = "Push A ").differsFrom(d))
        assertFalse(d.copy(note = " Heavy ").differsFrom(d.copy(note = "Heavy")))
        assertTrue(d.copy(name = "Push B").differsFrom(d))
        assertTrue(d.copy(note = "Heavy").differsFrom(d))
        assertTrue(d.change(1) { e -> e.planned { it.copy(cue = "Slow") } }.differsFrom(d))
        assertTrue(d.move(0, 1).differsFrom(d))
        assertTrue(d.join(1, 2).differsFrom(d))
        assertTrue(d.sets(1) { sets -> sets.map { it.copy(rest = 90) } }.differsFrom(d))
        assertFalse(d.move(0, 1).move(1, 0).differsFrom(d))
        assertFalse(d.join(1, 2).leave(2).differsFrom(d))
        val pairs = draft(1, 1, 2, 2)
        assertFalse(pairs.leave(2).join(1, 2).differsFrom(pairs))
    }

    @Test
    fun aMovedBlockTakesItsSupersetAlong() {
        val d = draft(null, 1, 1, null)
        val up = d.move(1, 0)
        assertEquals(listOf(2L, 3L, 1L, 4L), up.keys)
        assertEquals(listOf(1L, 1L, null, null), up.supersets)
        assertEquals(listOf(2L, 3L, 4L, 1L), d.move(0, 9).keys)
    }

    @Test
    fun aChangeReachesOnlyItsOwnExercise() {
        val one = draft(null).exercises[0]
        val before = TemplateDraft("Push A", "", listOf(one, one.copy(key = 2)))
        val after = before.sets(2) { it.addCopy() }
        assertEquals(before.exercises[0], after.exercises[0])
        assertEquals(2, after.plans[1].sets.size)
    }

    @Test
    fun anAddedSetCopiesTheOneAbove() {
        val drop = PlannedSet(SetKind.Drop, reps = 5..5, rest = 60)
        assertEquals(listOf(PlannedSet(), drop, drop), listOf(PlannedSet(), drop).addCopy())
        assertEquals(listOf(PlannedSet()), emptyList<PlannedSet>().addCopy())
    }

    @Test
    fun anAddedPairIsASupersetOfItsOwn() {
        val d = draft(1, 1)
        val pair = d.add(listOf(picked(21), picked(22)), superset = true)
        assertEquals(d.exercises, pair.exercises.take(2))
        assertEquals(
            listOf(21L, 22L).mapIndexed { i, id ->
                val plan = PlannedExercise(id, List(3) { PlannedSet() }, superset = 2, progression = true)
                DraftExercise(i + 3L, TemplateExercise(plan, "Picked $id", ExerciseType.Time, Muscle.Back, WeightUnit.Lb))
            },
            pair.exercises.drop(2),
        )
        assertEquals(listOf(1L, 1L, null), d.add(listOf(picked(21)), superset = true).supersets)
        assertEquals(listOf(1L, 1L, null, null), d.add(listOf(picked(21), picked(22)), superset = false).supersets)
        assertEquals(listOf(1L), TemplateDraft().add(listOf(picked(21)), superset = false).keys)
    }

    @Test
    fun removingOneOfAPairLeavesNoSupersetOfOne() {
        val removed = draft(1, 1, null).remove(1)
        assertEquals(listOf(2L, 3L), removed.keys)
        assertEquals(listOf<Long?>(null, null), removed.supersets)
    }

    @Test
    fun leavingAPairLeavesNoSupersetOfOne() {
        val left = draft(1, 1, null).leave(1)
        assertEquals(listOf(2L, 1L, 3L), left.keys)
        assertEquals(listOf<Long?>(null, null, null), left.supersets)
    }

    @Test
    fun oneSwitchTurnsAWholeSupersetsProgression() {
        val off = draft(null, 1, 1).progress(3, on = false)
        assertEquals(listOf(true, false, false), off.plans.map { it.progression })
        assertEquals(listOf(true, true, true), off.progress(2, on = true).plans.map { it.progression })
    }

    @Test
    fun aJoinedSupersetTakesOneProgression() {
        val d = draft(null, null, null).progress(1, on = false)
        assertEquals(listOf(false, false, true), d.join(1, 2).plans.map { it.progression })
        assertEquals(listOf(2L to true, 1L to true, 3L to true), d.join(2, 1).exercises.map { it.key to it.exercise.plan.progression })
        assertEquals(listOf(true, true, true), draft(1, 1, null).progress(3, on = false).join(1, 3).plans.map { it.progression })
    }

    @Test
    fun aTargetWeightLeavesWarmUpsAndDropSets() {
        val sets = listOf(SetKind.Warmup, SetKind.Normal, SetKind.Failure, SetKind.Drop).map { PlannedSet(it) }
        assertEquals(listOf(null, 80.0, 80.0, null), sets.weigh(80.0).map { it.weight })
        assertEquals(sets, sets.map { it.copy(weight = 60.0) }.weigh(null))
    }

    @Test
    fun aSetThatStopsBeingAWorkingOneLosesTheTargetWeight() {
        val sets = List(2) { PlannedSet(reps = 8..10, weight = 80.0) }
        for (kind in listOf(SetKind.Warmup, SetKind.Drop))
            assertEquals(listOf(PlannedSet(kind, reps = 8..10), sets[1]), sets.withKind(0, kind), "$kind")
    }

    @Test
    fun aSetThatBecomesAWorkingOneTakesTheTargetWeight() {
        val sets = listOf(PlannedSet(SetKind.Warmup), PlannedSet(SetKind.Drop, weight = 40.0), PlannedSet(weight = 80.0))
        assertEquals(listOf(PlannedSet(weight = 80.0), sets[1], sets[2]), sets.withKind(0, SetKind.Normal))
        assertEquals(listOf(sets[0], PlannedSet(SetKind.Failure, weight = 80.0), sets[2]), sets.withKind(1, SetKind.Failure))
        assertEquals(listOf(null, null), sets.take(2).withKind(1, SetKind.Normal).map { it.weight })
    }

    @Test
    fun aTypeThatChangesNothingForTheWeightLeavesIt() {
        val sets = listOf(PlannedSet(weight = 80.0), PlannedSet(weight = 85.0), PlannedSet(SetKind.Warmup, weight = 40.0))
        assertEquals(listOf(sets[0], PlannedSet(SetKind.Failure, weight = 85.0), sets[2]), sets.withKind(1, SetKind.Failure))
        assertEquals(listOf(sets[0], sets[1], PlannedSet(SetKind.Drop, weight = 40.0)), sets.withKind(2, SetKind.Drop))
    }

    @Test
    fun aTemplateNeedsANameAndAnExercise() {
        assertTrue(draft(null).ready)
        assertFalse(draft(null).copy(name = " ").ready)
        assertFalse(draft().ready)
    }
}

package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.TemplateExercise
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.fixture.SampleData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlanLogicTest {
    @Test
    fun theSampleTemplatesTakeTheMinutesTheBoardsSay() {
        assertEquals(
            listOf("Push A" to 30, "Pull A" to 35, "Ben A" to 40, "Push B" to 35, "Armar" to 25),
            SampleData.templates.map { t -> t.name to estimatedMinutes(t.exercises.map { it.second }, default = 120) },
        )
        assertEquals(5, estimatedMinutes(listOf(PlannedExercise(1, listOf(PlannedSet(rest = 0)))), default = 120))
        assertEquals(0, estimatedMinutes(emptyList(), default = 120))
    }

    /** Four rounds of 90 s and seven sets of 40 s are 640 s; a rest after each set would make them 910 s. */
    @Test
    fun aSupersetRestsOnceARoundWhenOneExerciseHasMoreSets() {
        fun exercise(sets: Int) = PlannedExercise(1, List(sets) { PlannedSet(rest = 90) }, superset = 1)
        assertEquals(15, estimatedMinutes(listOf(exercise(4), exercise(3)), default = 120))
    }

    /** The sets a rest line follows, "B2" for the second of the second exercise. */
    @Test
    fun aRestLineFollowsTheLastSetOfEveryRoundButTheLast() {
        fun lines(vararg sets: Int): List<String> {
            val block = sets.map { n -> PlannedExercise(1, List(n) { PlannedSet() }) }
            return block.flatMapIndexed { e, plan -> plan.sets.indices.filter { block.restsAfter(e, it) }.map { "${'A' + e}${it + 1}" } }
        }
        assertEquals(
            listOf(listOf("A1", "A2"), listOf("B1", "B2"), listOf("A3", "B1", "B2"), listOf("B1", "B2", "B3"), emptyList()),
            listOf(lines(3), lines(3, 3), lines(4, 2), lines(2, 4), lines(1, 1)),
        )
    }

    private fun sample(exercise: String) = SampleData.templates.first().exercises.first { it.first == exercise }.second.sets

    private val nothing = TargetLine(
        warmups = 0, weight = null, sets = 0, reps = null, metres = null, seconds = null, rir = null, failure = emptyList(), drops = 0, rest = null,
    )

    @Test
    fun aLineSaysWhatItsSetsAimAt() {
        assertEquals(nothing.copy(warmups = 1, sets = 3, reps = 6..8, rir = 2..3, rest = 120), targetLine(sample("Bench Press BB")))
        assertEquals(
            nothing.copy(weight = 10.0..10.0, sets = 2, reps = 8..12, rir = 2..2, failure = listOf(2), rest = 90),
            targetLine(sample("Tricep Dips")),
        )
        val pushdown = List(2) { PlannedSet(reps = 10..12, rir = 2..2, rest = 90) } + PlannedSet(SetKind.Drop, 15..20, rest = 60)
        assertEquals(nothing.copy(sets = 2, reps = 10..12, rir = 2..2, drops = 1, rest = 90), targetLine(pushdown))
        assertEquals(
            nothing.copy(weight = 100.0..100.0, sets = 3, metres = 40.0..40.0),
            targetLine(List(3) { PlannedSet(weight = 100.0, metres = 40.0) }),
        )
        assertEquals(nothing.copy(sets = 2, seconds = 30..45), targetLine(listOf(PlannedSet(seconds = 45), PlannedSet(seconds = 30))))
        assertEquals(nothing.copy(sets = 3, reps = 7..8), targetLine(listOf(8, 8, 7).map { PlannedSet(reps = it..it) }))
        assertEquals(nothing.copy(sets = 1), targetLine(listOf(PlannedSet())))
    }

    @Test
    fun aSledsAimIsItsMetresAndItsTime() {
        fun aim(type: ExerciseType, vararg sets: PlannedSet) = targetLine(sets.toList()).aimText(type, swedish = false)
        val both = PlannedSet(reps = 8..10, metres = 40.0, seconds = 90)
        assertEquals("40 m · 1:30", aim(ExerciseType.Distance, both, both))
        assertEquals("40–50 m · 1:30–1:45", aim(ExerciseType.Distance, both, PlannedSet(metres = 50.0, seconds = 105)))
        assertEquals(
            listOf("40 m", "1:30", null),
            listOf(PlannedSet(metres = 40.0), PlannedSet(seconds = 90), PlannedSet(reps = 8..10)).map { aim(ExerciseType.Distance, it) },
        )
        assertEquals(listOf("1:30", "8–10"), listOf(ExerciseType.Time, ExerciseType.WeightReps).map { aim(it, both) })
    }

    @Test
    fun aNameIsSuggestedFromTheWorkoutsOwn() {
        fun suggested(name: String, vararg taken: String) = templateName(name, "Workout", "9 Nov", taken.toSet()) { "$it (copy)" }
        assertEquals("Workout 9 Nov", suggested("Workout"))
        assertEquals("Push A (copy)", suggested("Push A", "Push A"))
        assertEquals("Push A", suggested("Push A", "Pull A"))
        assertEquals("Workout 9 Nov (copy)", suggested("Workout", "Workout 9 Nov"))
    }

    @Test
    fun aCopysNameIsNotTaken() {
        fun copied(vararg taken: String) = copyName("Push A", taken.toSet()) { "$it (copy)" }
        assertEquals("Push A (copy)", copied("Push A"))
        assertEquals("Push A (copy) (copy)", copied("Push A", "Push A (copy)"))
        assertEquals("Push A (copy) (copy) (copy)", copied("Push A", "Push A (copy)", "Push A (copy) (copy)"))
    }

    @Test
    fun startOffersTemplatesLastDoneFirstAndNoArchivedOne() {
        fun template(id: Long, lastDone: Long?, archived: Boolean = false) = Template(id, "", "", archived, emptyList(), lastDone)
        val all = listOf(template(1, 3), template(2, null), template(3, 7), template(4, 5, archived = true), template(5, null))
        assertEquals(listOf<Long>(3, 1, 2, 5), all.forStart().map { it.id })
    }

    @Test
    fun aSharedTemplateReadsAsText() {
        val sample = SampleData.templates.first()
        val pushA = Template(
            1, sample.name, sample.note, archived = false,
            sample.exercises.map { (name, plan) -> TemplateExercise(plan, name, ExerciseType.WeightReps, Muscle.Chest, null) }, lastDone = null,
        )
        fun shared(t: Template) = t.shareText("Chest, shoulders, triceps", { "Round $it:" }, defaultRest = 120) { e, rests ->
            if (e.name == "Tricep Dips") "" else if (rests) "aims, rest" else "aims"
        }.lines()
        val lines = listOf(
            "Push A — chest, shoulders, triceps",
            "Bench Press BB: aims, rest",
            "Round 90:",
            "A Incline Press DB: aims",
            "B Lateral Raise DB: aims",
            "Tricep Dips",
            "Tricep Pushdown: aims, rest",
        )
        assertEquals(lines + "Kontrollerad nedfirning, två sekunder.", shared(pushA))
        assertEquals(lines, shared(pushA.copy(note = "")))
    }

    private fun exercise(vararg sets: WorkoutSet, skipped: Boolean = false) =
        SessionExercise(0, 0, "", ExerciseType.WeightReps, null, "", sets.toList(), skipped = skipped)

    private fun workout(vararg exercises: SessionExercise) = Workout(0, "", 0, null, "", null, exercises.toList())

    @Test
    fun theGoalIsTheMeanOfTheLoggedSetsRanges() {
        val logged = exercise(
            WorkoutSet(0, rir = 5, done = true, kind = SetKind.Warmup, rirGoal = 5..5), WorkoutSet(0, rir = 2, done = true, rirGoal = 2..3),
            WorkoutSet(0, rir = 2, done = true, rirGoal = 1..2), WorkoutSet(0, rir = 0, done = true), WorkoutSet(0, rir = 0, rirGoal = 0..0),
            WorkoutSet(0, done = true, rirGoal = 4..5), // no RIR logged, so the average does not count it either
        )
        val skipped = exercise(WorkoutSet(0, rir = 4, done = true, rirGoal = 4..4), skipped = true)
        assertEquals(1.5..2.5, rirGoal(workout(logged, skipped)))
        assertNull(rirGoal(workout(exercise(WorkoutSet(0, done = true)), skipped)))
    }
}

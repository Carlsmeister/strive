package se.carlsmeister.strive.workout

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SummaryLogicTest {
    private fun set(weight: Double?, reps: Int, rir: Int? = null, kind: SetKind = SetKind.Normal, done: Boolean = true) =
        WorkoutSet(0, weight = weight, reps = reps, rir = rir, kind = kind, done = done)

    private fun carry(seconds: Int?) = WorkoutSet(0, weight = 28.0, metres = 40.0, seconds = seconds, done = true)

    private fun workout(vararg sets: WorkoutSet, type: ExerciseType = ExerciseType.WeightReps) =
        Workout(1, "Pass", 0, 1, "", null, listOf(SessionExercise(1, 1, "E", type, 2.5, "", sets.toList())))

    @Test
    fun twoWarmUpsAndThreeWorkingSetsCountThreeOfThree() {
        val warmUp = set(40.0, 10, rir = 5, kind = SetKind.Warmup)
        val working = set(80.0, 8, rir = 2)
        val s = summary(workout(warmUp, warmUp, working, working, working), now = 0)
        assertEquals(3, s.rirSets)
        assertEquals(3, s.sets)
        assertEquals(2.0, s.rir)
    }

    /** The first range is the goal of Carl's Push A. */
    @Test
    fun aMeanRirReadsWithOneDecimalAndAGoalOfOneNumberIsNotARange() {
        assertEquals("1.8–2.3", rirText(1.75..2.25, swedish = false))
        assertEquals("1,8–2,3", rirText(1.75..2.25, swedish = true))
        assertEquals("2–3", rirText(2.0..3.0, swedish = false))
        assertEquals("2", rirText(2.0..2.04, swedish = false))
        assertEquals("1.7", rirText(5 / 3.0, swedish = false))
    }

    @Test
    fun aWarmUpIsNeverTheBestSet() {
        val warmUp = set(100.0, 5, kind = SetKind.Warmup)
        val working = set(80.0, 8)
        assertEquals(working, bestSet(listOf(warmUp, working, set(90.0, 8, done = false)), ExerciseType.WeightReps))
        assertNull(bestSet(listOf(warmUp), ExerciseType.WeightReps))
    }

    @Test
    fun theComparisonNamesTheFirstValueThatDiffers() {
        fun lifted(best: WorkoutSet, last: WorkoutSet) = versus(best, last, ExerciseType.WeightReps)
        assertEquals(Versus(Measure.Weight, 2.5, true), lifted(set(82.5, 8), set(80.0, 8)))
        assertEquals(Versus(Measure.Reps, 1.0, true), lifted(set(26.0, 10), set(26.0, 9)))
        assertEquals(Versus(Measure.Weight, -2.5, false), lifted(set(77.5, 10), set(80.0, 8)))
        // 20.1 - 20.0 is 0.10000000000000142 as a Double.
        assertEquals(Versus(Measure.Weight, 0.1, true), lifted(set(20.1, 8), set(20.0, 8)))
        assertNull(lifted(set(80.0, 8), set(80.0, 8)).measure)
        assertEquals(Versus(Measure.Weight, 10.0, true), versus(set(10.0, 9), set(null, 9), ExerciseType.BodyweightReps))
    }

    @Test
    fun aFasterCarryIsBetterAndALongerHoldIsBetter() {
        fun hold(seconds: Int) = WorkoutSet(0, seconds = seconds, done = true)
        assertEquals(Versus(Measure.Seconds, -5.0, true), versus(carry(45), carry(50), ExerciseType.Distance))
        assertEquals(Versus(Measure.Seconds, 10.0, true), versus(hold(90), hold(80), ExerciseType.Time))
        assertNull(versus(carry(null), carry(50), ExerciseType.Distance).measure)
        assertNull(versus(carry(45), carry(null), ExerciseType.Distance).measure)
    }

    @Test
    fun anExerciseDoneForTheFirstTimeHasNothingToCompareWith() {
        fun lifted(last: List<WorkoutSet>?) = versusLast(listOf(set(80.0, 8)), last, ExerciseType.WeightReps)
        assertNull(lifted(null))
        assertNull(lifted(listOf(set(40.0, 10, kind = SetKind.Warmup))))
        assertEquals(Versus(Measure.Weight, 2.5, true), lifted(listOf(set(77.5, 8), set(70.0, 8))))
    }

    @Test
    fun theArrowSaysBetterOrWorseAndTheSignMoreOrLess() {
        assertEquals("↑ +2.5", Versus(Measure.Weight, 2.5, better = true).change(swedish = false))
        assertEquals("↑ +2,5", Versus(Measure.Weight, 2.5, better = true).change(swedish = true))
        assertEquals("↓ −1", Versus(Measure.Reps, -1.0, better = false).change(swedish = false))
        assertEquals("↑ −0:05", Versus(Measure.Seconds, -5.0, better = true).change(swedish = false))
        assertEquals("↓ −20", Versus(Measure.Metres, -20.0, better = false).change(swedish = false))
    }

    @Test
    fun noSetsGiveNoBestSet() = assertNull(bestSet(emptyList(), ExerciseType.WeightReps))

    @Test
    fun addedWeightCountsInTheVolume() {
        fun volume(weight: Double?) = summary(workout(set(weight, 9), type = ExerciseType.BodyweightReps), now = 0).volume
        assertEquals(90.0, volume(10.0))
        assertEquals(0.0, volume(null))
    }

    private val week = Week(
        2026, 45,
        listOf(workout(set(60.0, 10, kind = SetKind.Warmup), set(100.0, 10)), workout(set(50.0, 10))),
    )

    @Test
    fun theStrengthSegmentSumsWorkoutsAndTonnes() {
        assertEquals(WeekSum(2, 1500.0), weekSum(week, Segment.Strength, WeightUnit.Kg))
        assertEquals(WeekSum(2, null), weekSum(week, Segment.All, WeightUnit.Kg))
        assertEquals(WeekSum(0, null), weekSum(week, Segment.Running, WeightUnit.Kg))
    }

    @Test
    fun theWeeksVolumeIsInTheDefaultUnit() {
        val inKg = week.copy(workouts = week.workouts.map { w -> w.copy(exercises = w.exercises.map { it.copy(unit = WeightUnit.Kg) }) })
        assertEquals(1500 / 0.45359237, weekSum(inKg, Segment.Strength, WeightUnit.Lb).volume!!, 1e-6)
    }

    @Test
    fun aWeeksVolumeReadsInTonnesOrWholePounds() {
        assertEquals("22.9 t", weekVolume(22_886.0, WeightUnit.Kg, swedish = false))
        assertEquals("22,9 t", weekVolume(22_886.0, WeightUnit.Kg, swedish = true))
        assertEquals("18.0 t", weekVolume(17_980.0, WeightUnit.Kg, swedish = false))
        assertEquals("50\u00A0455 lb", weekVolume(50_455.2, WeightUnit.Lb, swedish = false))
    }

    @Test
    fun aWeekWhoseVolumeRoundsToZeroHasNone() {
        assertNull(weekVolume(0.0, WeightUnit.Lb, swedish = false))
        assertNull(weekVolume(49.0, WeightUnit.Kg, swedish = false))
    }

    private val zone = TimeZone.of("Europe/Stockholm")
    private fun at(day: Int, hour: Int, minute: Int) = LocalDateTime(2026, 11, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    @Test
    fun aPickedEndFollowsTheStart() {
        fun end(start: Long, hour: Int, minute: Int, now: Long = at(6, 12, 0)) = endAt(start, hour, minute, zone, now)
        assertEquals(at(2, 23, 50), end(at(2, 23, 0), 23, 50))
        assertEquals(at(3, 0, 20), end(at(2, 23, 0), 0, 20))
        assertEquals(at(2, 8, 0), end(at(2, 7, 0), 8, 0))
        assertEquals(at(2, 17, 5), end(at(2, 17, 5), 16, 0))
        assertEquals(at(3, 5, 0), end(at(2, 17, 0), 5, 0))
        assertEquals(at(2, 17, 0), end(at(2, 17, 0), 5, 1))
        assertEquals(at(2, 17, 30), end(at(2, 17, 5), 18, 0, now = at(2, 17, 30)))
    }

    @Test
    fun aPickedStartStaysByTheOldOneAndBeforeTheEnd() {
        fun start(old: Long, end: Long, hour: Int, minute: Int) = startAt(old, end, hour, minute, zone)
        assertEquals(at(2, 7, 0), start(at(2, 20, 0), at(2, 21, 0), 7, 0))
        assertEquals(at(2, 23, 50), start(at(3, 0, 10), at(3, 0, 20), 23, 50))
        assertEquals(at(3, 0, 10), start(at(2, 23, 50), at(3, 1, 0), 0, 10))
        assertEquals(at(2, 18, 3), start(at(2, 17, 5), at(2, 18, 3), 19, 0))
        assertEquals(at(2, 17, 0), start(at(2, 17, 5), at(3, 19, 0), 17, 0))
        assertEquals(at(2, 21, 0), start(at(2, 10, 0), at(2, 21, 0), 22, 0))
        assertEquals(at(2, 8, 0), start(at(2, 7, 0), at(2, 8, 0), 19, 0))
        assertEquals(at(2, 7, 0), start(at(2, 20, 0), at(3, 19, 0), 7, 0))
    }
}

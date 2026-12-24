package se.carlsmeister.strive.workout

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.Slot
import se.carlsmeister.strive.data.join
import se.carlsmeister.strive.data.leave
import se.carlsmeister.strive.data.tidy
import se.carlsmeister.strive.data.unitIn
import se.carlsmeister.strive.data.warmupOrder
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.col_added_lb
import strive.shared.generated.resources.col_metres
import strive.shared.generated.resources.col_reps
import strive.shared.generated.resources.col_seconds
import strive.shared.generated.resources.unit_lb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class KeypadTest {
    private fun Field.type(keys: String, decimals: Boolean = true, separator: Char = ',') =
        keys.fold(this) { f, k -> f.key(k, decimals, separator) }

    @Test
    fun theFirstKeyReplacesWhatWasThere() = assertEquals("85", Field("82,5").type("85").text)

    @Test
    fun backspaceOnAFreshFieldClearsIt() = assertEquals("", Field("82,5").type("⌫").text)

    @Test
    fun aDecimalTakesOneSeparatorAndTwoDecimals() = assertEquals("2,25", Field("").type("2,,2567").text)

    @Test
    fun aSeparatorFirstReadsAsZero() = assertEquals("0,5", Field("8").type(",5").text)

    @Test
    fun repsTakeNoSeparator() = assertEquals("12", Field("8").type("1,2", decimals = false).text)

    @Test
    fun theFieldStopsAtSixCharacters() = assertEquals("123456", Field("").type("1234567", decimals = false).text)

    @Test
    fun aStepAddsToTheValueAndKeepsTheLocaleFormat() {
        assertEquals("82,5", Field("80").step(2.5, ',').text)
        assertEquals("82.5", Field("80").step(2.5, '.').text)
    }

    @Test
    fun aStepNeverGoesBelowZeroAndAnEmptyFieldStartsAtZero() {
        assertEquals("0", Field("1").step(-2.5, ',').text)
        assertEquals("1", Field("").step(1.0, ',').text)
    }

    @Test
    fun aStepThenAKeyAppends() = assertEquals("825", Field("80").step(2.5, ',').type("⌫5").text.replace(",", ""))

    @Test
    fun theValueReadsEitherSeparator() {
        assertEquals(82.5, Field("82,5").value)
        assertNull(Field("").value)
    }
}

class SummaryTest {
    private fun set(weight: Double? = 80.0, reps: Int? = 8, rir: Int? = null, done: Boolean = true) =
        WorkoutSet(0, weight = weight, reps = reps, rir = rir, done = done)

    private fun exercise(type: ExerciseType, vararg sets: WorkoutSet) = SessionExercise(0, 0, "E", type, 2.5, "", sets.toList())

    private val workout = Workout(
        1, "Pass", startedAt = 0, endedAt = 68 * 60_000L + 30_000, note = "", rpe = null,
        exercises = listOf(
            exercise(ExerciseType.WeightReps, set(rir = 2), set(82.5, 6, rir = 1), set(85.0, 3, done = false)),
            exercise(ExerciseType.BodyweightReps, set(null, 10, rir = 3), set(null, 12)),
        ),
    )

    @Test
    fun theTilesCountLoggedSetsAndAverageTheRirOfThoseThatHaveOne() {
        val s = summary(workout, now = 0)
        assertEquals(68, s.minutes)
        assertEquals(4, s.sets)
        assertEquals(2.0, s.rir)
        assertEquals(3, s.rirSets)
        assertEquals(80.0 * 8 + 82.5 * 6, s.volume)
    }

    /** The summary and History read summary(), so they count what the workout's header counts: no warm-ups, no skipped exercise (#92). */
    @Test
    fun theSummaryCountsTheSetsTheWorkoutCounts() {
        val bench = exercise(ExerciseType.WeightReps, set(40.0, 10).copy(kind = SetKind.Warmup), set(rir = 2), set(done = false))
        val skipped = exercise(ExerciseType.WeightReps, set(100.0, 5, rir = 0), set(100.0, 5, rir = 0)).copy(skipped = true)
        val w = workout.copy(exercises = listOf(bench, skipped))
        val s = summary(w, now = 0)
        assertEquals(1, s.sets)
        assertEquals(w.countedLogged, s.sets)
        assertEquals(Triple(2.0, 1, 80.0 * 8), Triple(s.rir, s.rirSets, s.volume))
    }

    @Test
    fun withoutAnRirTheAverageIsMissing() = assertNull(summary(workout.copy(exercises = listOf(exercise(ExerciseType.Reps, set(null, 5)))), 0).rir)

    @Test
    fun anOpenWorkoutCountsToNow() = assertEquals(5, summary(workout.copy(endedAt = null), now = 5 * 60_000).minutes)

    @Test
    fun theBestSetIsTheHeaviestThenTheMostReps() {
        assertEquals(set(85.0, 3), best(exercise(ExerciseType.WeightReps, set(80.0, 8), set(85.0, 3), set(85.0, 2))))
        assertEquals(set(null, 12), best(exercise(ExerciseType.Reps, set(null, 10), set(null, 12))))
        assertNull(best(exercise(ExerciseType.WeightReps, set(done = false))))
    }

    /** At one weight the longer distance wins, and at one distance the faster set; a set with no time loses to one with (#93). */
    @Test
    fun theBestDistanceSetIsTheHeaviestThenTheLongestThenTheFastest() {
        fun carry(weight: Double?, metres: Double, seconds: Int?) = WorkoutSet(0, weight = weight, metres = metres, seconds = seconds, done = true)
        fun bestOf(vararg sets: WorkoutSet) = best(exercise(ExerciseType.Distance, *sets))
        assertEquals(carry(30.0, 20.0, 60), bestOf(carry(28.0, 40.0, 30), carry(30.0, 20.0, 60)))
        assertEquals(carry(28.0, 50.0, 55), bestOf(carry(28.0, 40.0, 45), carry(28.0, 50.0, 55)))
        assertEquals(carry(28.0, 40.0, 45), bestOf(carry(28.0, 40.0, 50), carry(28.0, 40.0, 45), carry(28.0, 40.0, null)))
    }

    @Test
    fun theBestTimedSetIsStillTheLongest() {
        fun hold(seconds: Int) = WorkoutSet(0, seconds = seconds, done = true)
        assertEquals(hold(60), best(exercise(ExerciseType.Time, hold(45), hold(60), hold(30))))
    }

    @Test
    fun volumeConvertsLbSetsIntoTheDefaultUnit() {
        val w = workout.copy(
            exercises = listOf(
                exercise(ExerciseType.WeightReps, set(100.0, 5)).copy(name = "Bench"),
                exercise(ExerciseType.WeightReps, set(25.0, 10)).copy(name = "Curl DB", unit = WeightUnit.Lb),
            ),
        )
        assertEquals(500 + 250 * 0.45359237, summary(w, now = 0, WeightUnit.Kg).volume, 1e-6)
        // Null means the app default, so with an lb default Bench's sets count as lb.
        assertEquals(750.0, summary(w, now = 0, WeightUnit.Lb).volume, 1e-6)
    }

    @Test
    fun volumeOfNullUnitSetsIsUnchanged() = assertEquals(80.0 * 8 + 82.5 * 6, summary(workout, now = 0, WeightUnit.Kg).volume)
}

/** An exercise's weights read in its own unit, or in the app default when it has none (#58). */
class WeightUnitTest {
    private val curl = SessionExercise(0, 0, "Curl DB", ExerciseType.WeightReps, 5.0, "", emptyList())

    @Test
    fun anExerciseWithoutAUnitTakesTheDefault() = assertEquals(WeightUnit.Lb, curl.unitIn(WeightUnit.Lb))

    @Test
    fun anExercisesOwnUnitWinsOverTheDefault() = assertEquals(WeightUnit.Lb, curl.copy(unit = WeightUnit.Lb).unitIn(WeightUnit.Kg))

    @Test
    fun anLbExercisesWeightColumnReadsLb() =
        assertEquals(listOf(Res.string.unit_lb, Res.string.col_reps), columns(ExerciseType.WeightReps, unit = WeightUnit.Lb))

    @Test
    fun anLbBodyweightExercisesAddedWeightColumnReadsPlusLb() =
        assertEquals(listOf(Res.string.col_added_lb, Res.string.col_reps), columns(ExerciseType.BodyweightReps, unit = WeightUnit.Lb))

    @Test
    fun anLbDistanceExercisesColumnsReadLbThenMetresThenTime() =
        assertEquals(listOf(Res.string.unit_lb, Res.string.col_metres, Res.string.col_seconds), columns(ExerciseType.Distance, unit = WeightUnit.Lb))
}

class WeeksTest {
    private val zone = TimeZone.of("Europe/Stockholm")
    private fun at(y: Int, m: Int, d: Int) = Workout(
        y * 10_000L + m * 100 + d, "Pass", LocalDateTime(y, m, d, 17, 0).toInstant(zone).toEpochMilliseconds(), null, "", null, emptyList(),
    )

    @Test
    fun workoutsGroupByIsoWeekNewestFirst() {
        val history = listOf(at(2026, 10, 25), at(2026, 10, 19), at(2026, 10, 18))
        assertEquals(listOf(43 to 2, 42 to 1), weeks(history, zone).map { it.week to it.workouts.size })
    }

    @Test
    fun theFirstDaysOfJanuaryCanBelongToTheYearBefore() {
        // 1 January 2027 is a Friday, so it is in week 53 of 2026.
        val week = weeks(listOf(at(2027, 1, 1)), zone).single()
        assertEquals(2026 to 53, week.year to week.week)
    }
}
class FormatTest {
    @Test
    fun aSetReadsAsWeightTimesRepsAtRir() {
        assertEquals("82,5 × 8 @2", setText(WorkoutSet(0, weight = 82.5, reps = 8, rir = 2), ExerciseType.WeightReps, swedish = true))
        assertEquals("82.5 × 8", setText(WorkoutSet(0, weight = 82.5, reps = 8), ExerciseType.WeightReps, swedish = false))
        assertEquals("12", setText(WorkoutSet(0, reps = 12), ExerciseType.BodyweightReps, swedish = true))
        // A bodyweight set's added weight comes first with its plus (WO-02-s10bw).
        assertEquals("+10 × 9 @2", setText(WorkoutSet(0, weight = 10.0, reps = 9, rir = 2), ExerciseType.BodyweightReps, swedish = false))
        assertEquals("1:30", setText(WorkoutSet(0, seconds = 90), ExerciseType.Time, swedish = true))
        assertEquals("–", setText(WorkoutSet(0), ExerciseType.WeightReps, swedish = true))
    }

    /** The focus card leaves out a bodyweight set's added weight when there is none: "8 reps", not "– kg × 8 reps". */
    @Test
    fun aBodyweightSetWithoutAddedWeightShowsItsRepsAloneOnTheCard() {
        assertEquals(listOf(IndexedValue(1, "8")), cardCells(WorkoutSet(0, reps = 8), ExerciseType.BodyweightReps, swedish = false))
        assertEquals(listOf(IndexedValue(0, "+10"), IndexedValue(1, "9")),
            cardCells(WorkoutSet(0, weight = 10.0, reps = 9), ExerciseType.BodyweightReps, swedish = false))
        // A weight exercise keeps its empty weight, which Log waits for.
        assertEquals(listOf(IndexedValue(0, null), IndexedValue(1, "8")), cardCells(WorkoutSet(0, reps = 8), ExerciseType.WeightReps, swedish = false))
    }

    /** Metres are the only value a distance set must have; the weight comes before them and the time after (#93). */
    @Test
    fun aDistanceSetReadsEveryValueItHas() {
        fun text(set: WorkoutSet, swedish: Boolean = false) = setText(set, ExerciseType.Distance, swedish)
        assertEquals("28 × 40 m · 0:45", text(WorkoutSet(0, weight = 28.0, metres = 40.0, seconds = 45)))
        assertEquals("250 m · 1:10", text(WorkoutSet(0, metres = 250.0, seconds = 70)))
        assertEquals("102,5 × 25 m", text(WorkoutSet(0, weight = 102.5, metres = 25.0), swedish = true))
        assertEquals("400 m", text(WorkoutSet(0, metres = 400.0)))
        assertEquals("–", text(WorkoutSet(0)))
    }

    /** The dock's time fields hold minutes past 59: restSeconds reads one colon. */
    @Test
    fun aTimeInMinutesReadsBackPastAnHour() {
        assertEquals("0:45", minutes(45))
        assertEquals("62:03", minutes(3723))
        for (s in listOf(0, 45, 3600, 3723, 6000)) assertEquals(s, restSeconds(minutes(s)))
    }

    @Test
    fun aClockShowsHoursOnlyWhenThereAreAny() {
        assertEquals("0:07", clock(7))
        assertEquals("12:34", clock(754))
        assertEquals("1:02:03", clock(3723))
    }

    @Test
    fun thousandsAreGroupedTheLocaleWay() {
        assertEquals("12\u00A0450", grouped(12_450, swedish = true))
        assertEquals("12,450", grouped(12_450, swedish = false))
        assertEquals("950", grouped(950, swedish = true))
    }
}

class SwipeTest {
    private val width = 1000f
    private val open = -264f
    private val flick = 900f
    private fun target(offset: Float, velocity: Float = 0f) = swipeTarget(offset, velocity, width, open, flick)

    @Test
    fun pastHalfTheRowDeletes() = assertEquals(-width, target(-510f))

    @Test
    fun aQuickShortFlickLeftShowsDeleteInsteadOfDeleting() = assertEquals(open, target(-390f, velocity = -3000f))

    @Test
    fun aFlickRightHidesDeleteAgain() = assertEquals(0f, target(-264f, velocity = 2000f))

    @Test
    fun withoutAFlickTheRowRestsOpenOnlyOnceDeleteIsFullyShown() {
        // MO-gestures: under 88 pt it springs back closed; from 88 pt to half the row it rests open on Delete.
        assertEquals(0f, target(-200f))
        assertEquals(open, target(-264f))
        assertEquals(open, target(-400f))
    }
}

class PreviousTest {
    private fun ex(exerciseId: Long, vararg sets: WorkoutSet) = SessionExercise(exerciseId * 10, exerciseId, "E$exerciseId", ExerciseType.WeightReps, 2.5, "", sets.toList())
    private fun w(id: Long, vararg exercises: SessionExercise) = Workout(id, "Pass", id, id + 1, "", null, exercises.toList())

    // History is newest first.
    private val history = listOf(
        w(3, ex(2, WorkoutSet(31, weight = 26.0, reps = 10, rir = 2, done = true))),
        w(2, ex(1, WorkoutSet(21, weight = 80.0, reps = 8, rir = 3, done = true), WorkoutSet(22, weight = 80.0, reps = 7, rir = 2, done = true))),
        w(1, ex(1, WorkoutSet(11, weight = 75.0, reps = 8, done = true))),
    )

    @Test
    fun theSetsComeFromTheNewestFinishedWorkoutWithThatExercise() =
        assertEquals(listOf(21L, 22L), previous(history, exerciseId = 1).map { it.id })

    @Test
    fun anExerciseNeverDoneHasNone() = assertEquals(emptyList(), previous(history, exerciseId = 9))

    @Test
    fun theChangeIsThePlannedWeightAgainstLastTime() {
        assertEquals(2.5, change(82.5, 80.0))
        assertEquals(-2.5, change(77.5, 80.0))
        assertNull(change(80.0, 80.0))
        assertNull(change(null, 80.0))
        assertNull(change(80.0, null))
    }
}

class SetKindTest {
    private fun s(id: Long, kind: SetKind = SetKind.Normal, done: Boolean = false) = WorkoutSet(id, kind = kind, done = done)

    @Test
    fun failureSetsAreNumberedWithTheWorkingSetsAndWarmUpsAndDropSetsAreNot() {
        val sets = listOf(s(1, SetKind.Warmup), s(2), s(3), s(4, SetKind.Drop), s(5, SetKind.Failure), s(6))
        // A failure set is a working set (Q31): it shows its own number, in its colour, not F (Carl, 2026-11-03).
        assertEquals(listOf("W", "1", "2", "D", "3", "4"), badges(sets))
    }

    @Test
    fun setNOfMCountsEverySetButWarmUps() {
        // WO-02-abc: Tricep Pushdown's 1, 2 and D read "set 1 of 3"; Bench Press's W, 1, 2 and 3 "set 2 of 3" (O-25's count).
        assertEquals(3, working(listOf(s(1), s(2), s(3, SetKind.Drop))))
        assertEquals(3, working(listOf(s(1, SetKind.Warmup), s(2), s(3), s(4))))
        assertEquals(5, working(listOf(s(1, SetKind.Warmup), s(2), s(3), s(4, SetKind.Drop), s(5, SetKind.Failure), s(6))))
    }

    @Test
    fun theNextSetSkipsWarmUpNumbersAndSkippedExercises() {
        fun e(id: Long, vararg sets: WorkoutSet) = SessionExercise(id, id, "E$id", ExerciseType.WeightReps, 2.5, "", sets.toList())
        fun next(vararg exercises: SessionExercise) = nextSet(Workout(1, "Pass", 0, null, "", null, exercises.toList()))
        assertEquals(NextSet("E2", null, 1), next(e(1, s(1)).copy(skipped = true), e(2, s(2, SetKind.Warmup), s(3))))
        assertEquals(NextSet("E1", 2, 3), next(e(1, s(1, done = true), s(2), s(3, SetKind.Drop))))
        assertNull(next(e(1, s(1, done = true))))
    }

    @Test
    fun failureSetsCountForSnittRirAndVolume() {
        val w = Workout(1, "Pass", 0, 1, "", null, listOf(SessionExercise(1, 1, "E", ExerciseType.WeightReps, 2.5, "", listOf(
            WorkoutSet(1, weight = 80.0, reps = 8, rir = 2, done = true),
            WorkoutSet(2, weight = 80.0, reps = 6, rir = 0, kind = SetKind.Failure, done = true),
        ))))
        val s = summary(w, now = 0)
        assertEquals(1.0, s.rir)
        assertEquals(2, s.rirSets)
        assertEquals(1120.0, s.volume)
    }

    @Test
    fun anUnloggedSetMadeAWarmUpMovesUpToBeTheNextSetToDo() {
        // Before starting: above the working sets.
        assertEquals(listOf(3L, 1L, 2L), warmupOrder(listOf(s(1), s(2), s(3)), id = 3))
        // Mid-exercise: next in line, after what is logged.
        assertEquals(listOf(1L, 4L, 2L, 3L), warmupOrder(listOf(s(1, done = true), s(2), s(3), s(4)), id = 4))
    }

    @Test
    fun aLoggedSetMadeAWarmUpStaysWhereItIs() =
        assertEquals(listOf(1L, 2L, 3L), warmupOrder(listOf(s(1, done = true), s(2, done = true), s(3)), id = 2))

    @Test
    fun warmUpsCountForNeitherSnittRirNorVolume() {
        val w = Workout(1, "Pass", 0, 1, "", null, listOf(SessionExercise(1, 1, "E", ExerciseType.WeightReps, 2.5, "", listOf(
            WorkoutSet(1, weight = 40.0, reps = 10, rir = 5, kind = SetKind.Warmup, done = true),
            WorkoutSet(2, weight = 80.0, reps = 8, rir = 2, done = true),
        ))))
        val s = summary(w, now = 0)
        assertEquals(2.0, s.rir)
        assertEquals(1, s.rirSets)
        assertEquals(640.0, s.volume)
    }
}

class RestTest {
    @Test
    fun aRestShowsAtMostItsLengthAndZeroOnlyOnceOver() {
        assertEquals(135, Rest(startedAt = 10_000, seconds = 135).left(now = 8_500))
        assertEquals(75, Rest(startedAt = 0, seconds = 135).left(now = 60_000))
        assertEquals(1, Rest(startedAt = 0, seconds = 60).left(now = 61_000))
        assertEquals(0, Rest(startedAt = 0, seconds = 60, over = true).left(now = 60_000))
    }

    @Test
    fun aSetsOwnRestWinsOverTheDefault() {
        assertEquals(90, restOf(WorkoutSet(1, rest = 90), default = 120))
        assertEquals(120, restOf(WorkoutSet(1), default = 120))
    }

    @Test
    fun theDefaultRestIsTwoMinutesUntilSettingsSaysOtherwise() {
        assertEquals(120, defaultRest(null))
        assertEquals(150, defaultRest("150"))
        assertEquals(120, defaultRest("nonsense"))
    }

    @Test
    fun restDigitsReadAsMinutesAndSeconds() {
        assertEquals(120, restSeconds("200"))
        assertEquals(90, restSeconds("130"))
        assertEquals(120, restSeconds("2:00"))
        assertEquals(45, restSeconds("45"))
        assertNull(restSeconds(""))
    }

    @Test
    fun restKeysTypeDigitsAndShowAColonBeforeTheLastTwo() {
        val f = "130".fold(Field("2:00")) { f, k -> restKey(f, k) }
        assertEquals("1:30", f.text)
        assertEquals("13", restKey(f, '⌫').text)
        assertEquals("1:30", restKey(f, ',').text)
    }

    @Test
    fun aRestStepIsFifteenSecondsAndNeverBelowZero() {
        assertEquals("2:15", restStep(Field("2:00"), 15).text)
        assertEquals("0:00", restStep(Field("0:10"), -15).text)
    }

    @Test
    fun aRestStepsPastAnHourInMinutes() = assertEquals("60:05", restStep(Field("59:50"), 15).text)

    @Test
    fun aTimeFieldTakesAFifthDigitAndTheRestDoesNot() {
        assertEquals("100:00", "10000".fold(Field("")) { f, k -> restKey(f, k, digits = 5) }.text)
        assertEquals("10:00", "10000".fold(Field("")) { f, k -> restKey(f, k) }.text)
    }

    @Test
    fun theRestLeftCountsDownFromWhenItStarted() {
        assertEquals(120, Rest(startedAt = 0, seconds = 120).left(now = 0))
        assertEquals(30, Rest(startedAt = 0, seconds = 120).left(now = 90_500))
        assertEquals(1, Rest(startedAt = 0, seconds = 120).left(now = 200_000))
    }
}

class StartTimeTest {
    private val zone = TimeZone.of("Europe/Stockholm")
    private fun at(h: Int, m: Int) = LocalDateTime(2026, 11, 2, h, m).toInstant(zone).toEpochMilliseconds()

    @Test
    fun aNewStartTimeKeepsTheDay() = assertEquals(at(17, 5), withTime(at(17, 40), 17, 5, zone, now = at(18, 30)))

    @Test
    fun aStartTimeIsNeverInTheFuture() = assertEquals(at(18, 30), withTime(at(17, 40), 19, 0, zone, now = at(18, 30)))
}

class SupersetTest {
    /** Exercise [id] in superset [group], a set per entry of [done], with set ids id*10, id*10+1, … */
    private fun e(id: Long, group: Long?, vararg done: Boolean) = SessionExercise(
        id, id, "E$id", ExerciseType.WeightReps, 2.5, "", done.mapIndexed { i, d -> WorkoutSet(id * 10 + i, done = d) }, superset = group,
    )

    private fun order(vararg exercises: SessionExercise) = blocks(exercises.toList()).flatMap(::rounds).flatten().map { (x, i) -> x.sets[i].id }

    @Test
    fun aSupersetIsLiftedRoundByRoundAndTheShorterExerciseDropsOut() =
        assertEquals(listOf(10L, 11L, 20L, 30L, 21L, 31L, 22L, 40L),
            order(e(1, null, false, false), e(2, 7, false, false, false), e(3, 7, false, false), e(4, null, false)))

    @Test
    fun aRoundsRestStartsOnlyOnceEverySetInItIsLoggedInEitherOrder() {
        // B 1 logged first: A 1 is still to do, so no rest.
        assertNull(restAfterLogging(listOf(e(2, 7, false, false), e(3, 7, true, false)), id = 30))
        // Then A 1: the round is done, and the rest is the one after its last set, B 1.
        assertEquals(30L, restAfterLogging(listOf(e(2, 7, true, false), e(3, 7, true, false)), id = 20)?.id)
    }

    @Test
    fun aSingleExercisesRestStartsAfterEverySet() = assertEquals(10L, restAfterLogging(listOf(e(1, null, true, false)), id = 10)?.id)

    @Test
    fun lettersNameASupersetsExercisesInOrder() =
        assertEquals(mapOf(2L to "A", 3L to "B"), tags(listOf(e(1, null), e(2, 7), e(3, 7), e(4, null))))

    private fun slots(vararg s: Pair<Long, Long?>) = s.map { (id, g) -> Slot(id, g) }

    @Test
    fun aPartnerJoinsRightAfterTheSupersetsLastExercise() {
        // 1 and 3 start a superset; 3 moves up to follow 1.
        assertEquals(slots(1L to 1L, 3L to 1L, 2L to null), join(slots(1L to null, 2L to null, 3L to null), id = 1, partner = 3))
        // 4 joins 1's superset of two, after 2.
        assertEquals(slots(1L to 5L, 2L to 5L, 4L to 5L, 3L to null), join(slots(1L to 5L, 2L to 5L, 3L to null, 4L to null), id = 1, partner = 4))
    }

    @Test
    fun aNewSupersetNeverReusesAnotherOnesNumber() =
        assertEquals(slots(1L to 3L, 2L to 3L, 3L to null, 4L to 4L, 5L to 4L),
            join(slots(1L to 3L, 2L to 3L, 3L to null, 4L to null, 5L to null), id = 4, partner = 5))

    @Test
    fun leavingMovesTheExerciseAfterItsSupersetAndLeavesNoSupersetOfOne() {
        assertEquals(slots(2L to 1L, 3L to 1L, 1L to null), leave(slots(1L to 1L, 2L to 1L, 3L to 1L), id = 1))
        assertEquals(slots(1L to null, 2L to null, 3L to null), leave(slots(1L to 1L, 2L to 1L, 3L to null), id = 2))
    }

    @Test
    fun anExerciseLeftWithoutANeighbourInItsSupersetLeavesIt() =
        assertEquals(slots(1L to null, 2L to null, 3L to 4L, 4L to 4L, 5L to null, 6L to null),
            tidy(slots(1L to 4L, 2L to null, 3L to 4L, 4L to 4L, 5L to null, 6L to 4L)))
}

class OrderTest {
    /** The fixture's Push A in order: Bench, the superset Incline + Lateral, Dips, Pushdown. */
    private val rows = blocks(listOf(
        "Bench Press BB" to null, "Incline Press DB" to 1L, "Lateral Raise DB" to 1L, "Tricep Dips" to null, "Tricep Pushdown" to null,
    ).mapIndexed { i, (name, group) -> SessionExercise(i + 1L, i + 1L, name, ExerciseType.WeightReps, 2.5, "", emptyList(), superset = group) })

    private fun names(ids: List<Long>) = ids.map { id -> rows.flatten().first { it.id == id }.name }

    @Test
    fun aSupersetIsOneRow() {
        assertEquals(4, rows.size)
        assertEquals(listOf("Incline Press DB", "Lateral Raise DB"), rows[1].map { it.name })
    }

    @Test
    fun movingASupersetDownMovesBothPastTheNext() =
        assertEquals(listOf("Bench Press BB", "Tricep Dips", "Incline Press DB", "Lateral Raise DB", "Tricep Pushdown"), names(moved(rows, 1, +1)))

    @Test
    fun movingPastAnEndChangesNothing() {
        val original = listOf(1L, 2L, 3L, 4L, 5L)
        assertEquals(original, moved(rows, 0, -1))
        assertEquals(original, moved(rows, 3, +1))
    }
}

/** Push A with one exercise, Bench Press BB, of [sets]. */
private fun workout(vararg sets: WorkoutSet, skipped: Boolean = false) =
    Workout(1, "Push A", 0, null, "", null, listOf(SessionExercise(1, 1, "Bench Press BB", ExerciseType.WeightReps, null, "", sets.toList(), skipped = skipped)))

class ProgressCountTest {
    /** O-25: the progress line counts every set but warm-ups, so Push A at 24:13 reads 1 of 14 (design 1, polish 2). */
    @Test
    fun progressCountsEverySetButWarmUps() {
        val sets = listOf(
            WorkoutSet(1, done = true, kind = SetKind.Warmup), WorkoutSet(2, done = true), WorkoutSet(3),
            WorkoutSet(4, done = true, kind = SetKind.Failure), WorkoutSet(5, kind = SetKind.Drop),
        )
        val skipped = SessionExercise(2, 2, "Skipped", ExerciseType.WeightReps, null, "", listOf(WorkoutSet(6, done = true)), skipped = true)
        val w = Workout(1, "Push A", 0, null, "", null, listOf(SessionExercise(1, 1, "Bench Press BB", ExerciseType.WeightReps, null, "", sets), skipped))
        assertEquals(2 to 4, w.countedLogged to w.countedSets)
    }

    @Test
    fun aWarmUpNotLoggedIsLeftOutOfTheTotal() =
        assertEquals(0 to 1, workout(WorkoutSet(1, kind = SetKind.Warmup), WorkoutSet(2)).let { it.countedLogged to it.countedSets })

    @Test
    fun aDropSetCounts() =
        assertEquals(1 to 2, workout(WorkoutSet(1, done = true, kind = SetKind.Drop), WorkoutSet(2, kind = SetKind.Drop)).let { it.countedLogged to it.countedSets })

    @Test
    fun aFailureSetCounts() =
        assertEquals(1 to 2, workout(WorkoutSet(1, done = true, kind = SetKind.Failure), WorkoutSet(2, kind = SetKind.Failure)).let { it.countedLogged to it.countedSets })

    @Test
    fun aSkippedExercisesSetsAreLeftOut() =
        assertEquals(0 to 0, workout(WorkoutSet(1, done = true), WorkoutSet(2), skipped = true).let { it.countedLogged to it.countedSets })

    /**
     * P11: the workout is complete once every working set is logged. Warm-ups and skipped exercises do not count either way, so an
     * unlogged warm-up or a skipped exercise's unlogged sets leave it complete; a workout with no working sets is not.
     */
    @Test
    fun aWorkoutIsCompleteWhenEveryWorkingSetIsLogged() {
        val skipped = SessionExercise(2, 2, "Tricep Dips", ExerciseType.BodyweightReps, null, "", listOf(WorkoutSet(9)), skipped = true)
        val done = workout(WorkoutSet(1, kind = SetKind.Warmup), WorkoutSet(2, done = true), WorkoutSet(3, done = true, kind = SetKind.Drop))
        assertTrue(done.copy(exercises = done.exercises + skipped).complete)
        assertFalse(workout(WorkoutSet(1, done = true), WorkoutSet(2)).complete)
        assertFalse(workout(WorkoutSet(1, done = true, kind = SetKind.Warmup)).complete)
    }

    @Test
    fun aWorkoutOfOnlyWarmUpsCountsZeroOfZero() =
        assertEquals(0 to 0, workout(WorkoutSet(1, done = true, kind = SetKind.Warmup)).let { it.countedLogged to it.countedSets })
}

/** What a tap on Finish does, by what is logged and what is left (#92). */
class FinishTapTest {
    private val warmup = WorkoutSet(1, kind = SetKind.Warmup)

    @Test
    fun aWarmUpLeftOverDoesNotHoldFinishBack() {
        val w = workout(warmup, WorkoutSet(2, done = true), WorkoutSet(3, done = true, kind = SetKind.Drop))
        assertTrue(w.complete)
        assertEquals(FinishTap.Save, w.finishTap)
    }

    @Test
    fun aSkippedExercisesLoggedSetsAreSavedNotDiscarded() =
        assertEquals(FinishTap.Save, workout(WorkoutSet(1, done = true), WorkoutSet(2), skipped = true).finishTap)

    @Test
    fun aLoggedWarmUpAloneIsSaved() = assertEquals(FinishTap.Save, workout(warmup.copy(done = true)).finishTap)

    @Test
    fun workingSetsLeftAreAskedAbout() {
        assertEquals(FinishTap.Ask, workout(WorkoutSet(1, done = true), WorkoutSet(2)).finishTap)
        assertEquals(FinishTap.Ask, workout(WorkoutSet(1)).finishTap)
        val skipped = workout(WorkoutSet(8, done = true), skipped = true).exercises
        assertEquals(FinishTap.Ask, workout(WorkoutSet(1)).let { it.copy(exercises = it.exercises + skipped) }.finishTap)
    }

    @Test
    fun withNothingLoggedOrLeftToLogDiscardIsTheOffer() {
        assertEquals(FinishTap.Discard, workout().finishTap)
        assertEquals(FinishTap.Discard, workout(warmup).finishTap)
        assertEquals(FinishTap.Discard, workout(WorkoutSet(1), skipped = true).finishTap)
    }
}

class BarStateTest {
    @Test
    fun aWorkoutLeftOpenReadsLeftOpenEvenWhileResting() = assertEquals(BarState.LeftOpen, barState(leftOpen = true, restLeft = 103))

    @Test
    fun aRunningRestReadsResting() = assertEquals(BarState.Resting, barState(leftOpen = false, restLeft = 1))

    @Test
    fun aRestAtZeroReadsOpen() = assertEquals(BarState.Open, barState(leftOpen = false, restLeft = 0))
}

/** The RIR picked on the focus card goes with its set however it is logged (#92). */
class FocusRirTest {
    private val set = WorkoutSet(2, weight = 80.0, reps = 8, rir = 3)

    @Test
    fun theFocusSetIsLoggedWithTheCardsPick() {
        assertEquals(set.copy(rir = 2), withPick(set, focusId = 2, rir = 2))
        // The card starts from the set's own RIR, so none there means it was taken away.
        assertEquals(set.copy(rir = null), withPick(set, focusId = 2, rir = null))
    }

    @Test
    fun anotherSetKeepsItsOwnRir() {
        assertEquals(set, withPick(set, focusId = 1, rir = 2))
        assertEquals(set, withPick(set, focusId = null, rir = null))
    }
}

class WorkoutLogicTest {
    private fun s(id: Long, kind: SetKind = SetKind.Normal) = WorkoutSet(id, kind = kind)
    private val three = SessionExercise(1, 1, "Bench Press BB", ExerciseType.WeightReps, 2.5, "", listOf(s(1), s(2), s(3)))

    @Test
    fun theLastSetReadsLastSet() = assertEquals(FocusMeta.LastSet, focusMeta(three, 3, inSuperset = false, resting = false, restSeconds = 120))

    @Test
    fun theLastSetReadsHoldLastSetWhileResting() =
        assertEquals(FocusMeta.HoldLastSet, focusMeta(three, 3, inSuperset = false, resting = true, restSeconds = 120))

    @Test
    fun aSupersetSetReadsRestAfterTheRound() =
        assertEquals(FocusMeta.RestAfterRound(90), focusMeta(three, 1, inSuperset = true, resting = false, restSeconds = 90))

    @Test
    fun aPlainSetReadsRestAfter() = assertEquals(FocusMeta.RestAfter(120), focusMeta(three, 2, inSuperset = false, resting = false, restSeconds = 120))

    @Test
    fun theLastSetInASupersetReadsLastSet() =
        assertEquals(FocusMeta.LastSet, focusMeta(three, 3, inSuperset = true, resting = false, restSeconds = 90))

    @Test
    fun aWarmUpTakesTheNumberOfTheSetAfterIt() {
        assertEquals(1, numberAsWorking(listOf(s(1, SetKind.Warmup), s(2), s(3)), 0))
        assertEquals(3, numberAsWorking(listOf(s(1), s(2), s(3)), 2))
        assertEquals(2, numberAsWorking(listOf(s(1), s(2, SetKind.Drop), s(3)), 1))
    }

    /** WO-13-moved: a second warm-up moved up above set 2 has no Previous, and set 2 keeps last time's set 2. */
    @Test
    fun previousFollowsTheSetsNumberNotItsPlace() {
        val last = listOf(s(11, SetKind.Warmup), s(12), s(13), s(14))
        val today = listOf(s(1, SetKind.Warmup), s(2), s(5, SetKind.Warmup), s(3), s(4))
        assertEquals(listOf(11L, 12L, null, 13L, 14L), today.indices.map { previousOf(today, it, last)?.id })
    }

    /** A failure set counts with the working sets; a drop set matches last time's drop sets in order. */
    @Test
    fun previousMatchesFailureByNumberAndDropSetsInOrder() {
        val last = listOf(s(11), s(12, SetKind.Drop), s(13), s(14, SetKind.Drop))
        val today = listOf(s(1), s(2, SetKind.Failure), s(3, SetKind.Drop), s(4, SetKind.Drop), s(5, SetKind.Drop))
        assertEquals(listOf(11L, 13L, 12L, 14L, null), today.indices.map { previousOf(today, it, last)?.id })
    }

    @Test
    fun aDragOfAThirdOfTheHeightMinimises() = assertTrue(minimises(281.4f, 844f, 0f, 1000f))

    @Test
    fun aFlickMinimises() = assertTrue(minimises(40f, 844f, 1200f, 1000f))

    @Test
    fun aShortSlowDragDoesNotMinimise() = assertFalse(minimises(200f, 844f, 300f, 1000f))

    @Test
    fun anExerciseHiddenLeavesTheCount() {
        // Bench (W + 3), a superset (3 + 3), then 2 sets with one to failure and 3 with one drop: 14 counted sets.
        fun x(id: Long, vararg kinds: SetKind) =
            SessionExercise(id, id, "X$id", ExerciseType.WeightReps, 2.5, "", kinds.mapIndexed { i, k -> s(id * 10 + i, k) })
        val n = SetKind.Normal
        val w = Workout(1, "Push A", 0, null, "", null, listOf(
            x(1, SetKind.Warmup, n, n, n), x(2, n, n, n), x(3, n, n, n), x(4, n, SetKind.Failure), x(5, n, n, SetKind.Drop),
        ))
        assertEquals(14, w.countedSets)
        assertEquals(14 - 3, w.without(setOf(1L)).countedSets)
        assertSame(w, w.without(emptySet()))
    }

    @Test
    fun aLoggedWarmUpIsLeftOutOfTheLoggedCount() =
        assertEquals(0 to 1, workout(WorkoutSet(1, done = true, kind = SetKind.Warmup), WorkoutSet(2)).let { it.countedLogged to it.countedSets })
}

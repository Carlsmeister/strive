package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.StriveDatabase
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.workout.setText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionsTest {
    private val file = "sessions-test.db"

    @BeforeTest
    @AfterTest
    fun clean() = deleteFileDatabase(file)

    private fun StriveDatabase.exercise(name: String, type: String = "weight_reps", perSide: Boolean = false): Long {
        exerciseQueries.insertSeed(name, "", "chest", "", "Horisontell press", "Skivstång", type, perSide, 2.5, 20.0, "strength", "", "", "", "")
        return exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private fun sessions(driver: SqlDriver = memoryDriver()) = StriveDatabase(driver).let { it to SqlSessions(it) }

    @Test
    fun aStartedWorkoutIsOpenAndEmpty() = runTest {
        val (_, sessions) = sessions()
        val id = sessions.start("Pass", now = 1_000)
        val open = sessions.open().first()!!
        assertEquals(id, open.id)
        assertEquals("Pass", open.name)
        assertEquals(1_000, open.startedAt)
        assertEquals(emptyList(), open.exercises)
    }

    @Test
    fun anAddedExerciseHasOneEmptySetAndANewSetCopiesTheLastWithoutItsRir() = runTest {
        val (db, sessions) = sessions()
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB"), db.exercise("Pull Up", "bodyweight_reps")))
        val bench = sessions.open().first()!!.exercises.first()
        assertEquals(listOf("Bench Press BB", "Pull Up"), sessions.open().first()!!.exercises.map { it.name })
        assertEquals(ExerciseType.WeightReps, bench.type)
        assertEquals(listOf(WorkoutSet(bench.sets.single().id)), bench.sets)

        sessions.saveSet(bench.sets.single().copy(weight = 80.0, reps = 8, rir = 2, done = true))
        sessions.addSet(bench.id)
        val sets = sessions.open().first()!!.exercises.first().sets
        assertEquals(2, sets.size)
        assertEquals(WorkoutSet(sets[1].id, weight = 80.0, reps = 8), sets[1])
    }

    @Test
    fun loggingAsTheyStandKeepsWhatCanBeLoggedAndDropsTheRest() = runTest {
        val (db, sessions) = sessions()
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB"), db.exercise("Squat BB")))
        val (bench, squat) = sessions.open().first()!!.exercises
        sessions.saveSet(bench.sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.addSet(bench.id) // 80 × 8, not logged
        sessions.addSet(bench.id)
        sessions.deleteSet(squat.sets.single().id)
        sessions.addSet(squat.id) // empty, cannot be logged

        sessions.finish(id, Finish.LogAsTheyStand, now = 60_000)

        assertNull(sessions.open().first())
        val done = sessions.history().first().single()
        assertEquals(60_000, done.endedAt)
        assertEquals(listOf("Bench Press BB"), done.exercises.map { it.name })
        assertEquals(3, done.sets)
        assertTrue(done.exercises.single().sets.all { it.done })
    }

    @Test
    fun savingWithoutThemDropsEverySetNotLogged() = runTest {
        val (db, sessions) = sessions()
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        val bench = sessions.open().first()!!.exercises.single()
        sessions.saveSet(bench.sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.addSet(bench.id)

        sessions.finish(id, Finish.WithoutThem, now = 1)

        assertEquals(1, sessions.history().first().single().sets)
    }

    @Test
    fun aDiscardedWorkoutLeavesNothingBehind() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        sessions.discard(id)
        assertNull(sessions.open().first())
        for (table in listOf("session", "session_exercise", "workout_set")) {
            assertEquals(0L, driver.executeQuery(null, "SELECT COUNT(*) FROM $table", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value, table)
        }
    }

    @Test
    fun theActualRestIsStoredAndSurvivesACorrection() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        sessions.add(sessions.start("Pass", 0), listOf(db.exercise("Bench Press BB")))
        val set = sessions.open().first()!!.exercises.single().sets.single().copy(weight = 80.0, reps = 8, done = true)
        sessions.saveSet(set)
        sessions.setActualRest(set.id, 95)
        sessions.saveSet(set.copy(reps = 9))
        assertEquals(95L, driver.executeQuery(null, "SELECT actual_rest_seconds FROM workout_set", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value)
    }

    @Test
    fun aWorkoutKilledMidSessionReopensWithItsLoggedSets() = runTest {
        val first = fileDriver(file, StriveDatabase.Schema)
        val (db, sessions) = sessions(first)
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        sessions.saveSet(sessions.open().first()!!.exercises.single().sets.single().copy(weight = 80.0, reps = 8, done = true))
        first.close() // the app is killed

        val again = fileDriver(file, StriveDatabase.Schema)
        try {
            val open = SqlSessions(StriveDatabase(again)).open().first()!!
            assertEquals(id, open.id)
            assertEquals(1, open.logged)
        } finally {
            again.close()
        }
    }

    @Test
    fun aFinishedWorkoutIsInHistoryAfterARestart() = runTest {
        val first = fileDriver(file, StriveDatabase.Schema)
        val (db, sessions) = sessions(first)
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        sessions.saveSet(sessions.open().first()!!.exercises.single().sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.finish(id, Finish.WithoutThem, now = 1)
        first.close()

        val again = fileDriver(file, StriveDatabase.Schema)
        try {
            val done = SqlSessions(StriveDatabase(again)).history().first().single()
            assertEquals(listOf(WorkoutSet(done.exercises.single().sets.single().id, weight = 80.0, reps = 8, done = true)), done.exercises.single().sets)
        } finally {
            again.close()
        }
    }

    /** A workout finished at [at] that does [exerciseId] once per note in [notes], each time with [sets] logged. */
    private suspend fun SqlSessions.finished(
        at: Long, exerciseId: Long, notes: List<String> = listOf(""), sets: List<WorkoutSet> = listOf(WorkoutSet(0, 80.0, 8)),
    ): Long {
        val id = start("Pass", at)
        add(id, List(notes.size) { exerciseId })
        for ((e, note) in workout(id).first()!!.exercises.zip(notes)) {
            repeat(sets.size - 1) { addSet(e.id) }
            val ids = workout(id).first()!!.exercises.single { it.id == e.id }.sets.map { it.id }
            sets.zip(ids) { set, setId ->
                saveSet(set.copy(id = setId, done = true))
                setKind(setId, set.kind)
            }
            setExerciseNote(e.id, note)
        }
        finish(id, Finish.WithoutThem, now = at)
        return id
    }

    @Test
    fun thePreviousNoteIsTheLastFinishedSessionsNoteForThatExercise() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench, listOf("old"))
        sessions.finished(2, bench, listOf("Kändes stark idag."))
        val open = sessions.start("Pass", 3)
        assertEquals("Kändes stark idag.", sessions.previousNote(bench, open).first())
    }

    @Test
    fun anEmptyNoteLastTimeGivesNoPreviousNote() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench, listOf("old"))
        sessions.finished(2, bench, listOf(""))
        val open = sessions.start("Pass", 3)
        assertNull(sessions.previousNote(bench, open).first())
    }

    @Test
    fun theOpenSessionsOwnNoteIsNotItsPrevious() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(bench))
        sessions.setExerciseNote(sessions.open().first()!!.exercises.single().id, "today")
        assertNull(sessions.previousNote(bench, open).first())
    }

    @Test
    fun anExerciseTwiceLastTimeGivesItsFirstNote() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(2, bench, listOf("", "second"))
        val open = sessions.start("Pass", 3)
        assertEquals("second", sessions.previousNote(bench, open).first())
    }

    @Test
    fun anExerciseAddedFromLastTimeTakesItsSetsUnlogged() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench, sets = List(2) { WorkoutSet(0, 70.0, 5) })
        sessions.finished(
            2, bench,
            sets = listOf(
                WorkoutSet(0, 40.0, 10, kind = SetKind.Warmup, rest = 90),
                WorkoutSet(0, 80.0, 8, rir = 2, rest = 120),
                WorkoutSet(0, 60.0, 10, rir = 1, kind = SetKind.Drop, rest = 120),
            ),
        )
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(bench), lastTime = true)
        val ids = sessions.open().first()!!.exercises.single().sets.map { it.id }
        assertEquals(
            listOf(
                WorkoutSet(ids[0], 40.0, 10, kind = SetKind.Warmup, rest = 90),
                WorkoutSet(ids[1], 80.0, 8, rest = 120),
                WorkoutSet(ids[2], 60.0, 10, kind = SetKind.Drop, rest = 120),
            ),
            sessions.open().first()!!.exercises.single().sets,
        )
    }

    @Test
    fun anExerciseNeverDoneIsAddedWithOneEmptySet() = runTest {
        val (db, sessions) = sessions()
        sessions.finished(1, db.exercise("Bench Press BB"))
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(db.exercise("Squat BB")), lastTime = true)
        val set = sessions.open().first()!!.exercises.single().sets.single()
        assertEquals(WorkoutSet(set.id), set)
    }

    @Test
    fun withoutLastTimeAnExerciseIsAddedWithOneEmptySet() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench)
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(bench))
        val set = sessions.open().first()!!.exercises.single().sets.single()
        assertEquals(WorkoutSet(set.id), set)
    }

    @Test
    fun aWhitespaceNoteLastTimeGivesNoPreviousNote() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench, listOf("old"))
        sessions.finished(2, bench, listOf(" \n\t\r"))
        val open = sessions.start("Pass", 3)
        assertNull(sessions.previousNote(bench, open).first())
    }

    @Test
    fun anExerciseSkippedLastTimeTakesTheSetsOfTheTimeBefore() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench, sets = List(2) { WorkoutSet(0, 70.0, 5) })
        val skipped = sessions.start("Pass", 2)
        sessions.add(skipped, listOf(bench))
        sessions.skip(sessions.open().first()!!.exercises.single().id, true)
        sessions.finish(skipped, Finish.WithoutThem, now = 2)
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(bench), lastTime = true)
        assertEquals(List(2) { 70.0 to 5 }, sessions.open().first()!!.exercises.single().sets.map { it.weight to it.reps })
    }

    @Test
    fun anExerciseTwiceLastTimeGivesTheSetsOfItsFirst() = runTest {
        val (db, sessions) = sessions()
        val bench = db.exercise("Bench Press BB")
        val last = sessions.start("Pass", 2)
        sessions.add(last, listOf(bench, bench))
        val (first, second) = sessions.open().first()!!.exercises
        sessions.saveSet(first.sets.single().copy(weight = 70.0, reps = 5, done = true))
        sessions.saveSet(second.sets.single().copy(weight = 90.0, reps = 3, done = true))
        sessions.finish(last, Finish.WithoutThem, now = 2)
        val open = sessions.start("Pass", 3)
        sessions.add(open, listOf(bench), lastTime = true)
        assertEquals(listOf(70.0 to 5), sessions.open().first()!!.exercises.single().sets.map { it.weight to it.reps })
    }

    @Test
    fun anotherWorkoutCarriesTheExercisesUnit() = runTest {
        val (db, sessions) = sessions()
        val curl = db.exercise("Curl DB")
        SqlExercises(db).setSettings(curl, step = 2.0, bar = null, unit = WeightUnit.Lb)
        val first = sessions.start("Pass", 0)
        sessions.add(first, listOf(curl))
        assertEquals(WeightUnit.Lb, sessions.open().first()!!.exercises.single().unit)

        sessions.finish(first, Finish.WithoutThem, now = 1)
        sessions.add(sessions.start("Pass", 2), listOf(curl))
        assertEquals(WeightUnit.Lb, sessions.open().first()!!.exercises.single().unit)
    }

    /** Bench Press BB on its 20 bar in an open workout with [sets] in this order, their kinds stored past the ladder. */
    private suspend fun SqlSessions.bench(db: StriveDatabase, vararg sets: WorkoutSet): SessionExercise {
        add(start("Pass", 0), listOf(db.exercise("Bench Press BB")))
        val e = open().first()!!.exercises.single()
        repeat(sets.size - 1) { addSet(e.id) }
        sets.zip(open().first()!!.exercises.single().sets.map { it.id }) { set, id ->
            saveSet(set.copy(id = id))
            db.sessionQueries.setKind(set.kind.key, id)
        }
        return open().first()!!.exercises.single()
    }

    /** W 40 × 10 and 80 × 8 logged, then 82.5 × 8 and 80 × 7 to do. */
    private val ladderFixture = arrayOf(
        WorkoutSet(0, 40.0, 10, done = true, kind = SetKind.Warmup), WorkoutSet(0, 80.0, 8, done = true), WorkoutSet(0, 82.5, 8),
        WorkoutSet(0, 80.0, 7),
    )

    @Test
    fun anAddedWarmupTakesTheNextRungOfTheLadder() = runTest {
        val (db, sessions) = sessions()
        val bench = sessions.bench(db, *ladderFixture)
        sessions.addSet(bench.id)
        val added = sessions.open().first()!!.exercises.single().sets.last().id
        sessions.setKind(added, SetKind.Warmup)
        val sets = sessions.open().first()!!.exercises.single().sets
        // 20 × 10 and 40 × 5 are passed by the W 40; 70 % of 80 is 56, down to 55 on the bar.
        assertEquals(bench.sets.map { it.id }.let { listOf(it[0], it[1], added, it[2], it[3]) }, sets.map { it.id })
        assertEquals(Triple(55.0, 3, SetKind.Warmup), sets[2].let { Triple(it.weight, it.reps, it.kind) })
    }

    /** The ladder is for weight × reps: on a carry it would change the weight and add reps, and on a dip take a share of the added weight (#93). */
    @Test
    fun aWarmupThatIsNotWeightTimesRepsKeepsItsValues() = runTest {
        val sets = mapOf("bodyweight_reps" to WorkoutSet(0, weight = 40.0, reps = 9), "distance" to WorkoutSet(0, weight = 40.0, metres = 40.0, seconds = 45))
        for ((type, values) in sets) {
            val (db, sessions) = sessions()
            sessions.add(sessions.start("Pass", 0), listOf(db.exercise("To $type", type)))
            val e = sessions.open().first()!!.exercises.single()
            sessions.saveSet(values.copy(id = e.sets.single().id, done = true))
            sessions.addSet(e.id)
            val added = sessions.open().first()!!.exercises.single().sets.last()
            sessions.setKind(added.id, SetKind.Warmup)
            assertEquals(added.copy(kind = SetKind.Warmup), sessions.open().first()!!.exercises.single().sets.first { it.id == added.id }, type)
        }
    }

    @Test
    fun aLoggedSetMadeAWarmupKeepsItsWeight() = runTest {
        val (db, sessions) = sessions()
        val logged = sessions.bench(db, *ladderFixture).sets[1]
        sessions.setKind(logged.id, SetKind.Warmup)
        // Unguarded, the ladder to 82.5 would write 57.5 × 3.
        assertEquals(logged.copy(kind = SetKind.Warmup), sessions.open().first()!!.exercises.single().sets[1])
    }

    @Test
    fun anLbWarmupClimbsOnLbPlates() = runTest {
        val (db, sessions) = sessions()
        val press = db.exercise("Bench Press BB")
        SqlExercises(db).setSettings(press, step = 5.0, bar = 45.0, unit = WeightUnit.Lb)
        sessions.add(sessions.start("Pass", 0), listOf(press))
        val e = sessions.open().first()!!.exercises.single()
        sessions.saveSet(e.sets.single().copy(weight = 135.0, reps = 5))
        repeat(2) { sessions.addSet(e.id) }
        val (_, second, third) = sessions.open().first()!!.exercises.single().sets
        suspend fun read(id: Long) = sessions.open().first()!!.exercises.single().sets.single { it.id == id }.let { it.weight to it.reps }

        sessions.setKind(second.id, SetKind.Warmup)
        // No other warm-up: the first rung, the 45 lb bar × 10.
        assertEquals(45.0 to 10, read(second.id))

        sessions.setKind(third.id, SetKind.Warmup)
        // Above the W 45: 50 % of 135 is 67.5, 11.25 a side. The lb plates (45, 35, 25, 10, 5, 2.5) load 10 a side, 65; the kg
        // defaults would load 10 + 1.25, 67.5.
        assertEquals(65.0 to 5, read(third.id))
    }

    @Test
    fun aWarmupPickedAgainKeepsItsWeight() = runTest {
        val (db, sessions) = sessions()
        val warmup = sessions.bench(db, WorkoutSet(0, 40.0, 10, kind = SetKind.Warmup), WorkoutSet(0, 80.0, 8), WorkoutSet(0, 82.5, 8)).sets[0]
        sessions.setKind(warmup.id, SetKind.Warmup)
        // Unguarded, with no other warm-up it would take the first rung, 20 × 10.
        assertEquals(warmup, sessions.open().first()!!.exercises.single().sets[0])
    }

    /** Bench Press BB with one set of 100 × 5 @2, logged or only planned, in a started workout. */
    private suspend fun SqlSessions.benchAt100(db: StriveDatabase, done: Boolean): SessionExercise {
        add(start("Pass", 0), listOf(db.exercise("Bench Press BB")))
        val bench = open().first()!!.exercises.single()
        saveSet(bench.sets.single().copy(weight = 100.0, reps = 5, rir = 2, rest = 90, done = done))
        return open().first()!!.exercises.single()
    }

    private suspend fun SqlSessions.only() = open().first()!!.exercises.single()

    @Test
    fun aLoggedSetRefusesASwapToAnotherType() = runTest {
        val (db, sessions) = sessions()
        sessions.addSet(sessions.benchAt100(db, done = true).id) // one logged, one planned
        val bench = sessions.only()
        for (type in listOf("bodyweight_reps", "reps", "time", "distance")) {
            assertFalse(sessions.swap(bench.id, db.exercise("To $type", type)), type)
            assertEquals(bench, sessions.only(), type)
        }
        assertEquals("100 × 5 @2", sessions.only().let { setText(it.sets.first(), it.type, swedish = false) })
    }

    @Test
    fun aLoggedSetRefusesASwapToAnotherUnit() = runTest {
        val (db, sessions) = sessions()
        sessions.addSet(sessions.benchAt100(db, done = true).id) // one logged, one planned
        val bench = sessions.only()
        val lb = db.exercise("Curl DB")
        val kg = db.exercise("Row BB")
        SqlExercises(db).setSettings(lb, 5.0, null, WeightUnit.Lb)
        SqlExercises(db).setSettings(kg, 2.5, 20.0, WeightUnit.Kg)
        assertFalse(sessions.swap(bench.id, lb))
        assertEquals(bench, sessions.only())
        // With an lb default the unit-less bench reads in lb, so now the kg exercise is the one that would reread it.
        SqlSettings(db).put(UNIT_KEY, WeightUnit.Lb.key)
        assertFalse(sessions.swap(bench.id, kg))
        assertEquals(bench, sessions.only())
        assertTrue(sessions.swap(bench.id, lb))
    }

    private suspend fun SqlSessions.holdOf45(db: StriveDatabase, perSide: Boolean, done: Boolean): SessionExercise {
        add(start("Pass", 0), listOf(db.exercise("Hold", "time", perSide)))
        saveSet(only().sets.single().copy(seconds = 45, rest = 90, done = done))
        return only()
    }

    @Test
    fun aLoggedTimeInTotalRefusesASwapToOnePerSide() = runTest {
        val (db, sessions) = sessions()
        val plank = sessions.holdOf45(db, perSide = false, done = true)
        assertFalse(sessions.swap(plank.id, db.exercise("Side Plank", "time", perSide = true)))
        assertEquals(plank, sessions.only())
    }

    @Test
    fun aLoggedTimePerSideRefusesASwapToOneInTotal() = runTest {
        val (db, sessions) = sessions()
        val sidePlank = sessions.holdOf45(db, perSide = true, done = true)
        assertFalse(sessions.swap(sidePlank.id, db.exercise("Plank", "time")))
        assertEquals(sidePlank, sessions.only())
    }

    @Test
    fun aLoggedTimePerSideFollowsASwapToAnotherPerSide() = runTest {
        val (db, sessions) = sessions()
        val sidePlank = sessions.holdOf45(db, perSide = true, done = true)
        assertTrue(sessions.swap(sidePlank.id, db.exercise("Copenhagen Plank", "time", perSide = true)))
        assertEquals("Copenhagen Plank" to sidePlank.sets, sessions.only().let { it.name to it.sets })
    }

    @Test
    fun aLoggedWeightFollowsASwapThatChangesPerSide() = runTest {
        val (db, sessions) = sessions()
        val bench = sessions.benchAt100(db, done = true)
        assertTrue(sessions.swap(bench.id, db.exercise("Single-arm Row", perSide = true)))
        assertEquals("Single-arm Row" to bench.sets, sessions.only().let { it.name to it.sets })
    }

    @Test
    fun beforeALogATimeSwapThatChangesPerSideKeepsItsSeconds() = runTest {
        val (db, sessions) = sessions()
        val plank = sessions.holdOf45(db, perSide = false, done = false)
        assertTrue(sessions.swap(plank.id, db.exercise("Side Plank", "time", perSide = true)))
        assertEquals("Side Plank" to plank.sets, sessions.only().let { it.name to it.sets })
    }

    @Test
    fun loggedSetsFollowASwapToTheSameTypeAndUnit() = runTest {
        val (db, sessions) = sessions()
        val bench = sessions.benchAt100(db, done = true)
        val incline = db.exercise("Incline Press BB")
        SqlExercises(db).setSettings(incline, 2.5, 20.0, WeightUnit.Kg) // the default is kg, so null and kg are one unit
        assertTrue(sessions.swap(bench.id, incline))
        assertEquals("Incline Press BB" to bench.sets, sessions.only().let { it.name to it.sets })
    }

    @Test
    fun beforeALogASwapKeepsOnlyWhatTheNewTypeRecords() = runTest {
        for ((type, reps, rir) in listOf(Triple("bodyweight_reps", 5, 2), Triple("reps", 5, 2), Triple("time", null, null), Triple("distance", null, null))) {
            val (db, sessions) = sessions()
            val bench = sessions.benchAt100(db, done = false)
            val set = bench.sets.single()
            sessions.setKind(set.id, SetKind.Warmup)
            sessions.saveSet(set.copy(seconds = 30, metres = 400.0)) // every value filled, so each one kept or cleared shows
            assertTrue(sessions.swap(bench.id, db.exercise("To $type", type)), type)
            val expected = WorkoutSet(
                set.id, reps = reps, rir = rir, rest = 90, kind = SetKind.Warmup,
                seconds = 30.takeIf { type == "time" || type == "distance" }, metres = 400.0.takeIf { type == "distance" },
            )
            assertEquals(expected, sessions.only().sets.single(), type)
        }
    }

    @Test
    fun beforeALogASwapToAnotherUnitClearsTheWeight() = runTest {
        val (db, sessions) = sessions()
        val bench = sessions.benchAt100(db, done = false)
        val lb = db.exercise("Curl DB")
        SqlExercises(db).setSettings(lb, 5.0, null, WeightUnit.Lb)
        assertTrue(sessions.swap(bench.id, lb))
        assertEquals(bench.sets.single().copy(weight = null), sessions.only().sets.single())
    }

    @Test
    fun finishingKeepsASkippedExercisesLoggedSets() = runTest {
        for (how in Finish.entries) {
            val (db, sessions) = sessions()
            val bench = sessions.benchAt100(db, done = true)
            sessions.addSet(bench.id) // 100 × 5, not logged
            sessions.skip(bench.id, true)
            sessions.finish(sessions.open().first()!!.id, how, now = 1)
            assertEquals(bench.sets, sessions.history().first().single().exercises.single().sets, "$how")
        }
    }

    @Test
    fun loggingAsTheyStandLeavesOutAWarmUpNotLogged() = runTest {
        val (db, sessions) = sessions()
        val bench = sessions.benchAt100(db, done = false)
        sessions.addSet(bench.id)
        sessions.setKind(bench.sets.single().id, SetKind.Warmup)
        sessions.finish(sessions.open().first()!!.id, Finish.LogAsTheyStand, now = 1)
        assertEquals(listOf(SetKind.Normal), sessions.history().first().single().exercises.single().sets.map { it.kind })
    }

    private val goals: Pair<IntRange?, IntRange?> = 8..10 to 1..2
    private val noGoals: Pair<IntRange?, IntRange?> = null to null

    private fun WorkoutSet.goals() = repGoal to rirGoal

    /** Gives every workout in the log what one started from template 7 has: the link, a cue on each exercise and [goals] on each set. */
    private fun SqlDriver.asFromATemplate() {
        execute(null, "UPDATE session SET template_id = 7", 0)
        execute(null, "UPDATE session_exercise SET cue = 'Slow down'", 0)
        execute(null, "UPDATE workout_set SET reps_min = 8, reps_max = 10, rir_min = 1, rir_max = 2", 0)
    }

    @Test
    fun aSwapDropsTheCue() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = sessions.benchAt100(db, done = false)
        driver.asFromATemplate()
        assertTrue(sessions.swap(bench.id, db.exercise("Incline Press BB")))
        assertEquals("" to goals, sessions.only().let { it.cue to it.sets.single().goals() })
    }

    @Test
    fun aSwapToATimedExerciseDropsTheGoals() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = sessions.benchAt100(db, done = false)
        driver.asFromATemplate()
        assertTrue(sessions.swap(bench.id, db.exercise("Plank", "time")))
        assertEquals(noGoals, sessions.only().sets.single().goals())
    }

    @Test
    fun aSwapToAnotherTypeThatCountsRepsKeepsTheGoals() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = sessions.benchAt100(db, done = false)
        driver.asFromATemplate()
        assertTrue(sessions.swap(bench.id, db.exercise("Push-up", "reps")))
        assertEquals(goals, sessions.only().sets.single().goals())
    }

    @Test
    fun anExerciseAddedFromLastTimeLeavesThatDaysGoalsBehind() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = db.exercise("Bench Press BB")
        sessions.finished(1, bench)
        driver.asFromATemplate()
        sessions.add(sessions.start("Pass", 2), listOf(bench), lastTime = true)
        assertEquals(Triple(80.0, 8, noGoals), sessions.only().sets.single().let { Triple(it.weight, it.reps, it.goals()) })
    }

    @Test
    fun anAddedSetKeepsTheGoals() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = sessions.benchAt100(db, done = true)
        driver.asFromATemplate()
        sessions.addSet(bench.id)
        assertEquals(listOf(goals, goals), sessions.only().sets.map { it.goals() })
    }

    @Test
    fun aSetAddedAfterADropSetOrAWarmUpTakesItsValuesButNotItsGoals() = runTest {
        for ((kind, expected) in listOf(SetKind.Drop to noGoals, SetKind.Warmup to noGoals, SetKind.Failure to goals)) {
            val driver = memoryDriver()
            val (db, sessions) = sessions(driver)
            val bench = sessions.benchAt100(db, done = true)
            sessions.setKind(bench.sets.single().id, kind)
            driver.asFromATemplate()
            sessions.addSet(bench.id)
            val (last, added) = sessions.only().sets
            assertEquals(Triple(last.weight, last.reps, expected), Triple(added.weight, added.reps, added.goals()), "after $kind")
        }
    }

    @Test
    fun aWorkingSetMadeAWarmUpDropsItsGoals() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        val bench = sessions.benchAt100(db, done = true)
        repeat(2) { sessions.addSet(bench.id) }
        driver.asFromATemplate()
        val (logged, planned) = sessions.only().sets
        sessions.setKind(logged.id, SetKind.Warmup)
        sessions.setKind(planned.id, SetKind.Warmup)
        assertEquals(listOf(noGoals, noGoals, goals), sessions.only().sets.map { it.goals() })

        driver.asFromATemplate()
        sessions.setKind(planned.id, SetKind.Warmup)
        assertEquals(List(3) { goals }, sessions.only().sets.map { it.goals() })
    }

    @Test
    fun aWorkoutEditedOrDoneAgainKeepsItsTemplateTheCueAndTheGoals() = runTest {
        val driver = memoryDriver()
        val (db, sessions) = sessions(driver)
        sessions.benchAt100(db, done = true)
        driver.asFromATemplate()
        val id = sessions.open().first()!!.id
        sessions.finish(id, Finish.WithoutThem, now = 1)
        suspend fun kept(id: Long) = sessions.workout(id).first()!!.let { w -> w.exercises.single().let { Triple(w.templateId, it.cue, it.sets.single().goals()) } }
        val copy = kept(sessions.edit(id))
        val again = kept(sessions.again(id, now = 2)!!)
        sessions.saveEdit(id, Finish.WithoutThem)
        val expected = Triple(7L, "Slow down", goals)
        assertEquals(mapOf("edit" to expected, "again" to expected, "saved" to expected), mapOf("edit" to copy, "again" to again, "saved" to kept(id)))
    }
}
class SessionChangesTest {
    private fun StriveDatabase.exercise(name: String): Long {
        exerciseQueries.insertSeed(name, "", "chest", "", "Horisontell press", "Skivstång", "weight_reps", false, 2.5, 20.0, "strength", "", "", "", "")
        return exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private val db = StriveDatabase(memoryDriver())
    private val sessions = SqlSessions(db)

    @Test
    fun aSetKeepsItsRestAndANewSetCopiesItButIsAWorkingSet() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        val bench = sessions.open().first()!!.exercises.single()
        sessions.saveSet(bench.sets.single().copy(weight = 40.0, reps = 10, rest = 90, done = true))
        sessions.setKind(bench.sets.single().id, SetKind.Warmup)
        sessions.addSet(bench.id)
        val sets = sessions.open().first()!!.exercises.single().sets
        assertEquals(listOf(SetKind.Warmup, SetKind.Normal), sets.map { it.kind })
        assertEquals(listOf(90, 90), sets.map { it.rest })
    }

    @Test
    fun anUnloggedSetMadeAWarmUpIsStoredFirstInLine() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        val e = sessions.open().first()!!.exercises.single()
        sessions.saveSet(e.sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.addSet(e.id)
        sessions.addSet(e.id)
        val third = sessions.open().first()!!.exercises.single().sets[2].id
        sessions.setKind(third, SetKind.Warmup)
        val sets = sessions.open().first()!!.exercises.single().sets
        assertEquals(third, sets[1].id)
        assertEquals(SetKind.Warmup, sets[1].kind)
    }

    @Test
    fun restForAllSetsStartTimeSwapOrderAndStickyNoteAreStored() = runTest {
        val id = sessions.start("Pass", 0)
        val incline = db.exercise("Incline Press DB")
        sessions.add(id, listOf(db.exercise("Bench Press BB"), db.exercise("Squat BB")))
        val (bench, squat) = sessions.open().first()!!.exercises
        sessions.addSet(bench.id)
        sessions.setRestAll(bench.id, 150)
        sessions.setStart(id, 5_000)
        sessions.reorder(listOf(squat.id, bench.id))
        sessions.swap(bench.id, incline)
        SqlExercises(db).setNote(incline, "Bench at 30°")
        val w = sessions.open().first()!!
        assertEquals(5_000, w.startedAt)
        assertEquals(listOf("Squat BB", "Incline Press DB"), w.exercises.map { it.name })
        assertEquals(listOf(150, 150), w.exercises[1].sets.map { it.rest })
        assertEquals("Bench at 30°", w.exercises[1].pinned)
    }

    @Test
    fun aSkippedExerciseLeavesTheCountAndStaysRecordedWithoutItsSets() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB"), db.exercise("Squat BB")))
        val (bench, squat) = sessions.open().first()!!.exercises
        sessions.saveSet(bench.sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.skip(squat.id, true)
        assertEquals(1, sessions.open().first()!!.sets)
        sessions.finish(id, Finish.WithoutThem, now = 1)
        val done = sessions.history().first().single()
        assertEquals(listOf("Bench Press BB", "Squat BB"), done.exercises.map { it.name })
        assertTrue(done.exercises[1].skipped)
        assertEquals(emptyList(), done.exercises[1].sets)
    }

    private suspend fun exercises() = sessions.open().first()!!.exercises

    @Test
    fun supersetGroupsThePickedExercisesAndRemovingOneLeavesNoSupersetOfOne() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Squat BB")))
        sessions.add(id, listOf(db.exercise("Incline Press DB"), db.exercise("Lateral Raise DB")), superset = true)
        val (squat, incline, lateral) = exercises()
        assertEquals(null, squat.superset)
        assertTrue(incline.superset != null && incline.superset == lateral.superset)
        sessions.removeExercise(incline.id)
        assertEquals(listOf(null, null), exercises().map { it.superset })
    }

    @Test
    fun theMenuJoinsAnExerciseToASupersetAndLeavingDissolvesIt() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB"), db.exercise("Squat BB"), db.exercise("Incline Press DB")))
        val (bench, squat, incline) = exercises()
        sessions.superset(bench.id, incline.id)
        // Incline Press moves up to follow Bench Press, the superset's last exercise.
        assertEquals(listOf(bench.id, incline.id, squat.id), exercises().map { it.id })
        assertTrue(exercises()[0].superset != null && exercises()[0].superset == exercises()[1].superset)
        sessions.leaveSuperset(incline.id)
        assertEquals(listOf(null, null, null), exercises().map { it.superset })
    }

    @Test
    fun movingASupersetApartOrFinishingWithoutOneOfItsExercisesDissolvesIt() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(db.exercise("Bench Press BB")))
        sessions.add(id, listOf(db.exercise("Incline Press DB"), db.exercise("Lateral Raise DB")), superset = true)
        val (bench, incline, lateral) = exercises()
        sessions.reorder(listOf(incline.id, bench.id, lateral.id))
        assertEquals(listOf(null, null, null), exercises().map { it.superset })

        sessions.reorder(listOf(bench.id, incline.id, lateral.id))
        sessions.superset(incline.id, lateral.id)
        sessions.saveSet(exercises()[1].sets.single().copy(weight = 26.0, reps = 10, done = true))
        // Lateral Raise has nothing logged, so finishing drops it; Incline Press is left alone, not a superset of one.
        sessions.finish(id, Finish.WithoutThem, now = 1)
        assertEquals(listOf(null), sessions.history().first().single().exercises.filter { it.name == "Incline Press DB" }.map { it.superset })
    }

    @Test
    fun theExercisesStepAndBarAreCarlsOnceChanged() = runTest {
        val bench = db.exercise("Bench Press BB")
        SqlExercises(db).setSettings(bench, step = 1.25, bar = 15.0, unit = null)
        val e = SqlExercises(db).byId(bench).first()!!
        assertEquals(1.25 to 15.0, e.step to e.bar)
    }
}

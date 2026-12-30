package se.carlsmeister.strive.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PreviousQueryTest {
    private val driver = RecordingDriver(memoryDriver())
    private val database = StriveDatabase(driver)
    private val sessions = SqlSessions(database)
    private val bench = exercise("Bench Press BB")
    private val squat = exercise("Squat BB")

    private fun exercise(name: String): Long {
        database.exerciseQueries.insertSeed(name, "", "chest", "", "", "", "weight_reps", false, 2.5, 20.0, "strength", "", "", "", "")
        return database.exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private suspend fun started(exerciseId: Long, at: Long) = sessions.start("Pass", at).also { sessions.add(it, listOf(exerciseId)) }

    /** A finished workout of the exercise with one logged set per weight. */
    private suspend fun finished(exerciseId: Long, from: Long, to: Long, vararg weights: Double): Long {
        val id = started(exerciseId, from)
        weights.forEachIndexed { i, weight ->
            if (i > 0) sessions.addSet(sessions.workout(id).first()!!.exercises.single().id)
            val set = sessions.workout(id).first()!!.exercises.single().sets.last()
            sessions.saveSet(set.copy(weight = weight, reps = 8, rir = 2, done = true))
        }
        sessions.finish(id, Finish.WithoutThem, to)
        return id
    }

    /** A finished workout with one logged set of each exercise, in this order. */
    private suspend fun finishedTogether(from: Long, to: Long, vararg exerciseIds: Long) {
        val id = sessions.start("Pass", from)
        sessions.add(id, exerciseIds.toList())
        for (e in sessions.workout(id).first()!!.exercises) sessions.saveSet(e.sets.single().copy(weight = 80.0, reps = 8, done = true))
        sessions.finish(id, Finish.WithoutThem, to)
    }

    /** A finished workout where the exercise was skipped: it stays, without sets. */
    private suspend fun skipped(exerciseId: Long, from: Long, to: Long) {
        val id = started(exerciseId, from)
        sessions.skip(sessions.workout(id).first()!!.exercises.single().id, true)
        sessions.finish(id, Finish.WithoutThem, to)
        assertEquals(emptyList(), setsOf(id))
    }

    private suspend fun setsOf(id: Long) = sessions.workout(id).first()!!.exercises.single().sets

    @Test
    fun writingASetDoesNotReadAllFinishedWorkouts() = runTest {
        finished(bench, 0, 1, 80.0)
        val id = started(bench, 2)
        driver.clear()
        sessions.history().first()
        val all = driver.queries.single()
        driver.clear()

        val open = sessions.open().stateIn(backgroundScope)
        sessions.previous(id).stateIn(backgroundScope)
        sessions.saveSet(open.value!!.exercises.single().sets.single().copy(reps = 5))
        open.first { it!!.exercises.single().sets.single().reps == 5 }

        assertTrue(driver.queries.isNotEmpty())
        assertFalse(all in driver.queries)
    }

    @Test
    fun theSetsComeFromTheWorkoutThatEndedLast() = runTest {
        val endedLast = finished(bench, 1_000, 9_000, 80.0, 77.5)
        finished(bench, 2_000, 3_000, 70.0)
        val id = started(bench, 10_000)
        assertEquals(mapOf(bench to setsOf(endedLast)), sessions.previous(id).first())
    }

    @Test
    fun aTimeWithoutSetsIsPassedOver() = runTest {
        val withSets = finished(bench, 0, 1, 80.0)
        skipped(bench, 2, 3)
        assertEquals(mapOf(bench to setsOf(withSets)), sessions.previous(started(bench, 4)).first())
    }

    @Test
    fun anExerciseNeverDoneIsMissing() = runTest {
        finished(bench, 0, 1, 80.0)
        assertEquals(emptyMap(), sessions.previous(started(squat, 2)).first())
    }

    @Test
    fun lastSetsNeedNoWorkout() = runTest {
        val endedLast = finished(bench, 1_000, 9_000, 80.0, 77.5)
        finished(bench, 2_000, 3_000, 70.0)
        skipped(bench, 10_000, 11_000)
        val expected = mapOf(bench to setsOf(endedLast))
        assertEquals(expected, sessions.lastSets(listOf(bench, squat)).first())
        started(bench, 12_000)
        assertEquals(expected, sessions.lastSets(listOf(bench, squat)).first())
    }

    @Test
    fun aFinishedWorkoutComparesWithTheOneBeforeIt() = runTest {
        val first = finished(bench, 0, 1, 70.0)
        val second = finished(bench, 2, 3, 75.0)
        finished(bench, 4, 5, 80.0)
        assertEquals(mapOf(bench to setsOf(first)), sessions.previous(second).first())
    }

    /** An edit's copy has its workout's id, negative. */
    @Test
    fun anEditsCopyStartedLaterIsNotComparedWithItsOwnWorkout() = runTest {
        val first = finished(bench, 0, 1, 70.0)
        val second = finished(bench, 2, 5, 75.0)
        driver.execute(null, "INSERT INTO session(id, name, started_at, ended_at) VALUES (-$second, 'Pass', 3, 5)", 0)
        driver.execute(null, "INSERT INTO session_exercise(session_id, exercise_id, position) VALUES (-$second, $bench, 0)", 0)
        assertEquals(mapOf(bench to setsOf(first)), sessions.previous(-second).first())
    }

    @Test
    fun recentExercisesComeNewestFirstOnceEach() = runTest {
        val deadlift = exercise("Deadlift BB")
        finishedTogether(0, 1, deadlift, bench)
        finishedTogether(2, 3, squat)
        // Within a workout they come in its order, not the older one's.
        finishedTogether(4, 5, bench, deadlift)
        assertEquals(listOf(bench to "Bench Press BB", deadlift to "Deadlift BB"), sessions.recent(2).first())
    }

    @Test
    fun aSkippedExerciseIsNotRecent() = runTest {
        finished(bench, 0, 1, 80.0)
        skipped(squat, 2, 3)
        assertEquals(listOf(bench to "Bench Press BB"), sessions.recent(6).first())
    }
}

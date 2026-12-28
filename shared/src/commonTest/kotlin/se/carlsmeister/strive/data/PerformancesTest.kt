package se.carlsmeister.strive.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.library.text
import kotlin.test.Test
import kotlin.test.assertEquals

class PerformancesTest {
    private val database = StriveDatabase(memoryDriver())
    private val sessions = SqlSessions(database)
    private val bench = exercise("Bench Press BB")

    private fun exercise(name: String, type: ExerciseType = ExerciseType.WeightReps): Long {
        database.exerciseQueries.insertSeed(name, "", "chest", "", "", "", type.key, false, 2.5, 20.0, "strength", "", "", "", "")
        return database.exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private fun set(weight: Double? = null, reps: Int? = null, rir: Int? = null, kind: SetKind = SetKind.Normal, seconds: Int? = null, metres: Double? = null) =
        WorkoutSet(0, weight, reps, seconds, metres, rir, done = true, kind = kind)

    private suspend fun exercisesOf(id: Long) = sessions.workout(id).first()!!.exercises

    /** Logs [sets] on the exercise at [index] of the workout. */
    private suspend fun log(id: Long, index: Int, vararg sets: WorkoutSet) = sets.forEachIndexed { i, set ->
        if (i > 0) sessions.addSet(exercisesOf(id)[index].id)
        val at = exercisesOf(id)[index].sets.last().id
        sessions.saveSet(set.copy(id = at))
        // After the save: a logged set keeps its values and its place when its kind changes.
        sessions.setKind(at, set.kind)
    }

    /** A finished workout of the exercise with these sets logged. */
    private suspend fun finished(exerciseId: Long, from: Long, to: Long, vararg sets: WorkoutSet): Long {
        val id = sessions.start("Pass", from)
        sessions.add(id, listOf(exerciseId))
        log(id, 0, *sets)
        sessions.finish(id, Finish.WithoutThem, to)
        return id
    }

    private suspend fun of(exerciseId: Long) = sessions.performances().first().getValue(exerciseId)

    @Test
    fun theLastPerformanceReadsAsTheBoardsWriteIt() = runTest {
        finished(bench, 0, 1, set(100.0, 1, kind = SetKind.Warmup), set(80.0, 8, 2), set(82.5, 8, 2), set(82.5, 7, 1))
        // text leaves out warm-ups itself, so the sets are checked too.
        assertEquals(listOf(80.0 to 8, 82.5 to 8, 82.5 to 7), of(bench).sets.map { it.weight to it.reps })
        assertEquals("82.5 × 8", of(bench).text(ExerciseType.WeightReps, swedish = false))
        assertEquals("82,5 × 8", of(bench).text(ExerciseType.WeightReps, swedish = true))
        for ((type, set, text) in listOf(
            Triple(ExerciseType.BodyweightReps, set(5.0, 6), "+5 × 6"),
            Triple(ExerciseType.Time, set(seconds = 45), "0:45"),
            Triple(ExerciseType.Distance, set(metres = 20.0), "20 m"),
        )) {
            val id = exercise(type.key, type)
            finished(id, 2, 3, set)
            assertEquals(text, of(id).text(type, swedish = false))
        }
    }

    @Test
    fun theSetsComeFromTheWorkoutThatEndedLast() = runTest {
        val last = finished(bench, 5_000, 9_000, set(80.0, 8), set(77.5, 8))
        finished(bench, 1_000, 3_000, set(90.0, 8))
        assertEquals(mapOf(bench to Performance(2, 9_000, exercisesOf(last).single().sets)), sessions.performances().first())
    }

    @Test
    fun anExerciseNeverLoggedHasNone() = runTest {
        exercise("Never done")
        val skipped = sessions.start("Pass", 0)
        sessions.add(skipped, listOf(exercise("Skipped")))
        sessions.skip(exercisesOf(skipped).single().id, true)
        sessions.finish(skipped, Finish.WithoutThem, 1)
        val open = sessions.start("Pass", 2)
        sessions.add(open, listOf(exercise("Only open")))
        log(open, 0, set(80.0, 8))
        assertEquals(emptyMap(), sessions.performances().first())
    }

    @Test
    fun aWorkoutWithOnlyWarmupsIsPassedOver() = runTest {
        val first = finished(bench, 0, 1, set(80.0, 8))
        finished(bench, 2, 3, set(40.0, 8, kind = SetKind.Warmup))
        assertEquals(Performance(1, 1, exercisesOf(first).single().sets), of(bench))
    }

    @Test
    fun anExerciseTwiceInAWorkoutCountsOnce() = runTest {
        val id = sessions.start("Pass", 0)
        sessions.add(id, listOf(bench, bench))
        log(id, 0, set(60.0, 8))
        log(id, 1, set(70.0, 8))
        sessions.finish(id, Finish.WithoutThem, 1)
        assertEquals(1, of(bench).workouts)
        assertEquals("70 × 8", of(bench).text(ExerciseType.WeightReps, swedish = false))
    }

    @Test
    fun anEditsCopyIsNotCounted() = runTest {
        val id = finished(bench, 0, 1, set(80.0, 8))
        val before = sessions.performances().first()
        val copy = sessions.edit(id)
        sessions.saveSet(exercisesOf(copy).single().sets.single().copy(weight = 200.0))
        assertEquals(before, sessions.performances().first())
    }
}

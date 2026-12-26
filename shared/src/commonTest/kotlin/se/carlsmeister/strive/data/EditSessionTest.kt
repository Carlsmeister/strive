package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.changed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditSessionTest {
    private val driver = memoryDriver()
    private val database = StriveDatabase(driver)
    private val sessions = SqlSessions(database)
    private val bench = exercise("Bench Press BB")
    private val row = exercise("Row BB")
    private val squat = exercise("Squat BB")
    private val dip = exercise("Dip")

    private fun exercise(name: String): Long {
        database.exerciseQueries.insertSeed(name, "", "chest", "", "", "", "weight_reps", false, 2.5, 20.0, "strength", "", "", "", "")
        return database.exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private suspend fun read(id: Long) = sessions.workout(id).first()!!

    private fun Workout.of(exerciseId: Long) = exercises.first { it.exerciseId == exerciseId }

    /** A finished workout: bench (a warm-up, then 80 × 8) and row in a superset, squat, and dip skipped. */
    private suspend fun finished(): Long {
        val id = sessions.start("Push", 1_000)
        sessions.add(id, listOf(bench, row), superset = true)
        sessions.add(id, listOf(squat, dip))
        sessions.addSet(read(id).of(bench).id)
        val (warmup, work) = read(id).of(bench).sets
        sessions.saveSet(warmup.copy(weight = 40.0, reps = 10, done = true, rest = 60))
        sessions.setKind(warmup.id, SetKind.Warmup)
        sessions.saveSet(work.copy(weight = 80.0, reps = 8, rir = 2, done = true, rest = 90))
        sessions.setActualRest(work.id, 95)
        sessions.saveSet(read(id).of(row).sets.single().copy(weight = 60.0, reps = 10, done = true))
        sessions.saveSet(read(id).of(squat).sets.single().copy(weight = 100.0, reps = 5, done = true))
        sessions.skip(read(id).of(dip).id, true)
        sessions.setExerciseNote(read(id).of(bench).id, "Felt strong")
        sessions.setNote(id, "Good one")
        sessions.setRpe(id, 7)
        sessions.finish(id, Finish.WithoutThem, 5_000)
        return id
    }

    /** A finished workout with one logged bench set of [weight] × 8 and [note] on the bench. */
    private suspend fun finishedBench(from: Long, to: Long, weight: Double, note: String): Long {
        val id = sessions.start("Push", from)
        sessions.add(id, listOf(bench))
        val e = read(id).of(bench)
        sessions.saveSet(e.sets.single().copy(weight = weight, reps = 8, done = true))
        sessions.setExerciseNote(e.id, note)
        sessions.finish(id, Finish.WithoutThem, to)
        return id
    }

    private suspend fun changeBench(copy: Long) = sessions.saveSet(read(copy).of(bench).sets[1].copy(reps = 9))

    @Test
    fun aChangedSetShowsInHistoryAndTheWorkoutOnceDone() = runTest {
        val id = finished()
        changeBench(sessions.edit(id))
        assertEquals(8, sessions.history().first().single().of(bench).sets[1].reps)

        sessions.saveEdit(id, Finish.WithoutThem)

        val after = read(id)
        assertEquals(after, sessions.history().first().single())
        assertEquals(9, after.of(bench).sets[1].reps)
        assertEquals(listOf(id, "Push", "Good one", 7), listOf(after.id, after.name, after.note, after.rpe))
        assertNull(sessions.workout(-id).first())
    }

    @Test
    fun aCancelledEditLeavesTheWorkoutAsItWas() = runTest {
        val id = finished()
        val before = read(id)
        val copy = sessions.edit(id)
        assertEquals(-id, copy)
        changeBench(copy)
        sessions.add(copy, listOf(squat))
        sessions.discard(copy)
        assertEquals(before, read(id))
        assertNull(sessions.workout(copy).first())
    }

    @Test
    fun anEditIsUnsavedOnlyOnceSomethingDiffers() = runTest {
        val id = finished()
        val original = read(id)
        suspend fun changedBy(change: suspend (Workout) -> Unit): Boolean {
            val copy = sessions.edit(id)
            change(read(copy))
            return changed(original, read(copy))
        }
        assertFalse(changedBy { })
        assertTrue(changedBy { changeBench(it.id) })
        assertTrue(changedBy { sessions.removeExercise(it.of(squat).id) })
        assertTrue(changedBy { w -> sessions.reorder(w.exercises.map { it.id }.reversed()) })
        assertTrue(changedBy { sessions.setEnd(it.id, 6_000) })
        // Each edit replaced the one before it.
        assertFalse(changedBy { })
    }

    @Test
    fun anOpenWorkoutIsNotCopiedForAnEdit() = runTest {
        val open = sessions.start("Push", 1_000)
        sessions.add(open, listOf(bench))
        sessions.edit(open)
        val exercises = driver.executeQuery(null, "SELECT COUNT(*) FROM session_exercise", {
            it.next()
            QueryResult.Value(it.getLong(0))
        }, 0).value
        assertEquals(1, exercises)
    }

    @Test
    fun aKilledEditLeavesOneWorkoutInHistory() = runTest {
        val id = finished()
        val before = read(id)
        changeBench(sessions.edit(id))
        assertEquals(listOf(before), sessions.history().first())
        sessions.dropEdits()
        assertNull(sessions.workout(-id).first())
        assertEquals(before, read(id))
    }

    /** A dropped copy's ids go to the next rows, so a removal still held for Undo would take another exercise. */
    @Test
    fun anExerciseRemovedInADroppedEditIsThereInTheNextOne() = runTest {
        val id = finished()
        val graph = AppGraph(driver)
        val removed = read(sessions.edit(id)).of(squat)
        graph.toasts.show(WorkoutToast.Removed(removed.name, removed.id))

        // Its last step, the exercise library, reads a file the JVM tests cannot; the edits are dropped before it.
        runCatching { graph.prepare() }

        assertNull(sessions.workout(-id).first())
        val copy = sessions.edit(id)
        assertEquals(removed.id, read(copy).of(squat).id)
        assertEquals(emptySet(), graph.toasts.hidden.value)
        graph.toasts.settle()
        assertFalse(changed(read(id), read(copy)))
        graph.close()
    }

    @Test
    fun anEditsCopyIsNeverLastTime() = runTest {
        val id = finishedBench(1_000, 5_000, 80.0, "Felt strong")
        val copy = sessions.edit(id)
        sessions.saveSet(read(copy).of(bench).sets.single().copy(weight = 100.0, reps = 5))
        sessions.setExerciseNote(read(copy).of(bench).id, "Only in the copy")
        sessions.add(copy, listOf(squat))
        sessions.saveSet(read(copy).of(squat).sets.single().copy(weight = 120.0, reps = 5, done = true))
        // At equal ends the higher id wins, which would hide a missing filter.
        sessions.setEnd(copy, 9_000)

        val open = sessions.start("Push", 10_000)
        sessions.add(open, listOf(bench), lastTime = true)
        assertEquals(listOf(80.0 to 8), read(open).of(bench).sets.map { it.weight to it.reps })
        assertEquals(mapOf(bench to read(id).of(bench).sets), sessions.previous(open).first())
        assertEquals("Felt strong", sessions.previousNote(bench, open).first())
        assertEquals(listOf(bench to "Bench Press BB"), sessions.recent(6).first())
    }

    /** Moved later, the copy starts after its own workout, which would then count as the one before it. */
    @Test
    fun anExerciseAddedBackInAnEditTakesTheSetsAndNoteOfTheWorkoutBefore() = runTest {
        finishedBench(1_000, 2_000, 70.0, "The one before")
        val id = finishedBench(3_000, 9_000, 75.0, "The one edited")
        val copy = sessions.edit(id)
        sessions.setStart(copy, 4_000)
        sessions.removeExercise(read(copy).of(bench).id)
        sessions.add(copy, listOf(bench), lastTime = true)
        assertEquals(listOf(70.0 to 8), read(copy).of(bench).sets.map { it.weight to it.reps })
        assertEquals("The one before", sessions.previousNote(bench, copy).first())
    }

    @Test
    fun anEditTakesNothingFromAWorkoutDoneAfterIt() = runTest {
        finishedBench(1_000, 2_000, 70.0, "The one before")
        val id = finishedBench(3_000, 4_000, 75.0, "The one edited")
        finishedBench(5_000, 6_000, 80.0, "The one after")
        val copy = sessions.edit(id)
        sessions.removeExercise(read(copy).of(bench).id)
        sessions.add(copy, listOf(bench), lastTime = true)
        assertEquals(listOf(70.0 to 8), read(copy).of(bench).sets.map { it.weight to it.reps })
        assertEquals("The one before", sessions.previousNote(bench, copy).first())
    }

    @Test
    fun anEditKeepsTheSecondsRested() = runTest {
        val id = finished()
        val before = read(id)
        fun rested() = driver.executeQuery(null, "SELECT actual_rest_seconds FROM workout_set WHERE weight = 80.0", {
            it.next()
            QueryResult.Value(it.getLong(0))
        }, 0).value
        assertEquals(95, rested())
        sessions.edit(id)
        sessions.saveEdit(id, Finish.WithoutThem)
        assertEquals(95, rested())
        assertFalse(changed(before, read(id)))
    }

    @Test
    fun doItAgainStartsAWorkoutWithTheSameExercisesAndTargets() = runTest {
        val id = finished()
        val from = read(id)
        val again = read(assertNotNull(sessions.again(id, 10_000)))
        assertEquals(again, sessions.open().first())
        assertEquals(listOf("Push", 10_000L, "", null), listOf(again.name, again.startedAt, again.note, again.rpe))
        assertEquals(from.exercises.map { it.exerciseId to it.superset }, again.exercises.map { it.exerciseId to it.superset })
        assertTrue(again.exercises.none { it.skipped || it.note.isNotEmpty() })
        fun targets(e: SessionExercise) = e.sets.map { it.copy(id = 0, rir = null, done = false) }
        for (exerciseId in listOf(bench, row, squat)) {
            assertEquals(targets(from.of(exerciseId)), again.of(exerciseId).sets.map { it.copy(id = 0) })
        }
        assertEquals(listOf(WorkoutSet(0)), again.of(dip).sets.map { it.copy(id = 0) })
    }

    @Test
    fun doItAgainFromAnEditCopiesWhatTheEditShows() = runTest {
        val id = finished()
        val copy = sessions.edit(id)
        changeBench(copy)
        val edit = read(copy)
        val again = assertNotNull(sessions.again(copy, 10_000))
        assertEquals(listOf(10, 9), read(again).of(bench).sets.map { it.reps })
        assertEquals(edit, read(copy))
        assertEquals(8, read(id).of(bench).sets[1].reps)
    }

    @Test
    fun doItAgainDoesNothingWhileAWorkoutIsOpen() = runTest {
        val id = finished()
        val open = sessions.start("Legs", 6_000)
        sessions.add(open, listOf(squat))
        val before = read(open)
        assertNull(sessions.again(id, 10_000))
        assertEquals(before, sessions.open().first())
        sessions.discard(open)
        assertNull(sessions.open().first())
    }

    @Test
    fun aDeletedWorkoutLeavesHistoryWithItsCopy() = runTest {
        val id = finished()
        sessions.edit(id)
        sessions.discard(id)
        assertEquals(emptyList(), sessions.history().first())
        assertNull(sessions.workout(-id).first())
    }

    @Test
    fun savingAnEditTwiceDoesNothingTheSecondTime() = runTest {
        val id = finished()
        changeBench(sessions.edit(id))
        sessions.saveEdit(id, Finish.WithoutThem)
        val saved = read(id)
        sessions.saveEdit(id, Finish.WithoutThem)
        assertEquals(listOf(saved), sessions.history().first())
    }

    @Test
    fun savingAnEditHandlesSetsNotLoggedAsFinishDoes() = runTest {
        val id = finished()
        suspend fun saved(how: Finish): Int {
            val copy = sessions.edit(id)
            sessions.addSet(read(copy).of(squat).id)
            sessions.saveEdit(id, how)
            assertTrue(read(id).of(squat).sets.all { it.done })
            return read(id).of(squat).sets.size
        }
        assertEquals(1, saved(Finish.WithoutThem))
        assertEquals(2, saved(Finish.LogAsTheyStand))
    }

    @Test
    fun everyFieldOfTheCopyComesBack() = runTest {
        val id = finished()
        val copy = sessions.edit(id)
        sessions.rename(copy, "Pull")
        sessions.setNote(copy, "Tired")
        sessions.setRpe(copy, 9)
        sessions.setStart(copy, 2_000)
        sessions.setEnd(copy, 8_000)
        sessions.saveEdit(id, Finish.WithoutThem)
        val w = read(id)
        assertEquals(listOf("Pull", "Tired", 9, 2_000L, 8_000L), listOf(w.name, w.note, w.rpe, w.startedAt, w.endedAt))
    }
}

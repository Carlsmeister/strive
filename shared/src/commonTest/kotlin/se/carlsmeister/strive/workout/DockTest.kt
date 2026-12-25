package se.carlsmeister.strive.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.data.EXERCISE_SEED
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SqlExercises
import se.carlsmeister.strive.data.SqlSessions
import se.carlsmeister.strive.data.SqlSettings
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.loggable
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.data.seedExercises
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.fixture.exerciseSeed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is typed in the dock, saved and read back as the row, the focus card, the summary and History read it (#93). */
class DockTest {
    private val database = StriveDatabase(memoryDriver())
    private val sessions = SqlSessions(database)

    /** A workout with [name] from the shipped library in it, with one empty set. */
    private suspend fun start(name: String): SessionExercise {
        val exercises = SqlExercises(database)
        seedExercises(exerciseSeed(), EXERCISE_SEED, exercises, SqlSettings(database))
        sessions.add(sessions.start("Pass", 0), listOf(exercises.all().first().first { it.name == name }.id))
        return exercise()
    }

    private suspend fun exercise() = sessions.open().first()!!.exercises.single()

    /** The dock's fields on [set] after [keys], each typed into its own field. */
    private fun typedInto(type: ExerciseType, set: WorkoutSet, vararg keys: Pair<Value, String>): List<Field> =
        set.dockFields(type, defaultRest = 120, swedish = false).mapIndexed { i, field ->
            val value = values(type)[i]
            keys.toMap()[value].orEmpty().fold(field) { f, k -> value.typed(f, k, '.') }
        }

    /** Types [keys] into the last set's dock and logs it. */
    private suspend fun log(vararg keys: Pair<Value, String>): WorkoutSet {
        val e = exercise()
        val set = e.sets.last().let { it.entered(e.type, typedInto(e.type, it, *keys)) }
        assertTrue(set.loggable(e.type))
        sessions.saveSet(set.copy(done = true))
        return exercise().sets.last()
    }

    /** Finishes the workout and gives the exercise as History has it. */
    private suspend fun finished(): SessionExercise {
        sessions.finish(sessions.open().first()!!.id, Finish.WithoutThem, now = 1)
        return sessions.history().first().first().exercises.single()
    }

    /** The previous column's text on the first set when [e] is done again. */
    private suspend fun nextTime(e: SessionExercise): String {
        val id = sessions.start("Next", 2)
        sessions.add(id, listOf(e.exerciseId))
        val last = sessions.previous(id).first()[e.exerciseId]
        return setText(previousOf(exercise().sets, 0, last)!!, e.type, swedish = false)
    }

    private fun card(set: WorkoutSet, type: ExerciseType) = cardCells(set, type, swedish = false).map { it.value }

    @Test
    fun aCarryReadsBackItsWeightDistanceAndTime() = runTest {
        val type = start("Farmer's Carry DB").type
        val set = log(Value.Weight to "28", Value.Metres to "40", Value.Seconds to "45")
        assertEquals(Triple(28.0, 40.0, 45), Triple(set.weight, set.metres, set.seconds))
        assertEquals(listOf<String?>("28", "40", "0:45"), cells(set, type, swedish = false))
        assertEquals(listOf<String?>("28", "40", "0:45"), card(set, type))
        val done = finished()
        assertEquals("28 × 40 m · 0:45", setText(bestSet(done.sets, type)!!, type, swedish = false))
        assertEquals("28 × 40 m · 0:45", setText(done.sets.single(), type, swedish = false))
    }

    @Test
    fun aDistanceSetLogsWithoutAWeight() = runTest {
        val type = start("SkiErg").type
        val set = log(Value.Metres to "250", Value.Seconds to "110")
        assertNull(set.weight)
        assertEquals("250 m · 1:10", setText(set, type, swedish = false))
        assertEquals(listOf<String?>("250", "1:10"), card(set, type))
    }

    @Test
    fun aDistanceSetWithMetresAloneReadsAsBefore() = runTest {
        val e = start("SkiErg")
        sessions.saveSet(e.sets.single().copy(metres = 400.0, rest = 90, done = true))
        val set = exercise().sets.single()
        assertEquals("400 m", setText(set, e.type, swedish = false))
        assertEquals(listOf(IndexedValue<String?>(1, "400")), cardCells(set, e.type, swedish = false))
        // Opened in the dock and saved untouched, it is the same set.
        assertEquals(set, set.entered(e.type, typedInto(e.type, set)))
        assertEquals("400 m", setText(finished().sets.single(), e.type, swedish = false))
    }

    @Test
    fun aWeightedDipReadsBackEverywhere() = runTest {
        val type = start("Chest Dips").type
        val set = log(Value.Weight to "10", Value.Reps to "9")
        assertEquals(listOf<String?>("+10", "9"), cells(set, type, swedish = false))
        val done = finished()
        assertEquals("+10 × 9", setText(bestSet(done.sets, type)!!, type, swedish = false))
        assertEquals("+10 × 9", setText(done.sets.single(), type, swedish = false))
        assertEquals("+10 × 9", nextTime(done))
    }

    @Test
    fun aDipWithoutAddedWeightReadsRepsOnly() = runTest {
        val type = start("Chest Dips").type
        assertEquals("9", setText(log(Value.Reps to "9"), type, swedish = false))
        assertEquals("+10 × 9", setText(log(Value.Weight to "10"), type, swedish = false))
        assertEquals("9", setText(log(Value.Weight to "⌫"), type, swedish = false))
        // Stepped down or typed to 0 is no added weight either.
        val ten = log(Value.Weight to "10")
        val fields = typedInto(type, ten)
        assertNull(ten.entered(type, listOf(fields[0].step(-10.0, '.')) + fields.drop(1)).weight)
        val none = log(Value.Weight to "0")
        assertNull(none.weight)
        assertEquals("9", setText(none, type, swedish = false))
    }

    @Test
    fun nextTimeACarryShowsEveryPreviousValue() = runTest {
        start("Farmer's Carry DB")
        log(Value.Weight to "28", Value.Metres to "40", Value.Seconds to "45")
        assertEquals("28 × 40 m · 0:45", nextTime(finished()))
    }

    /** Log with something missing goes to the first empty value the set needs, past the optional ones. */
    @Test
    fun aMissingValueIsTheRequiredOne() {
        val empty = WorkoutSet(1)
        fun missingAfter(type: ExerciseType, vararg keys: Pair<Value, String>) = missing(type, typedInto(type, empty, *keys))
        assertEquals(1, missingAfter(ExerciseType.Distance))
        assertEquals(1, missingAfter(ExerciseType.Distance, Value.Weight to "28", Value.Seconds to "45"))
        assertNull(missingAfter(ExerciseType.Distance, Value.Metres to "40"))
        assertEquals(1, missingAfter(ExerciseType.BodyweightReps, Value.Weight to "10"))
        assertEquals(0, missingAfter(ExerciseType.WeightReps))
        assertEquals(1, missingAfter(ExerciseType.WeightReps, Value.Weight to "80"))
        assertFalse(empty.entered(ExerciseType.Distance, typedInto(ExerciseType.Distance, empty, Value.Seconds to "45")).loggable(ExerciseType.Distance))
    }

    @Test
    fun aTimeIsTypedAsMinutesAndSecondsAndKeepsItsHours() {
        fun seconds(set: WorkoutSet, keys: String) = set.entered(ExerciseType.Time, typedInto(ExerciseType.Time, set, Value.Seconds to keys)).seconds
        assertEquals(45, seconds(WorkoutSet(1), "45"))
        assertEquals(90, seconds(WorkoutSet(1), "130"))
        assertEquals(3723, seconds(WorkoutSet(1, seconds = 3723), ""))
    }

    /** A past set has no rest to take, so its dock ends on its last value, also under the keypad (WO-25-dock). */
    @Test
    fun aPastSetsDockHasNoRestField() {
        for (type in ExerciseType.entries) {
            val rest = restField(type)
            val all = (0..rest).toList()
            for (keypad in listOf(true, false)) assertEquals(all - rest, dockFieldsShown(type, keypad, past = true), "$type, keypad $keypad")
            assertEquals(all, dockFieldsShown(type, keypad = true, past = false), "$type")
            assertEquals(if (type.hasRir()) all - rest else all, dockFieldsShown(type, keypad = false, past = false), "$type")
        }
    }

    /** A rest of 0 is a rest, not a missing one, and only an optional value of 0 is dropped. */
    @Test
    fun zeroIsKeptWhereItMeansSomething() {
        val set = WorkoutSet(1)
        assertEquals(0, set.entered(ExerciseType.Reps, typedInto(ExerciseType.Reps, set, Value.Rest to "0")).rest)
        assertEquals(0.0, set.entered(ExerciseType.WeightReps, typedInto(ExerciseType.WeightReps, set, Value.Weight to "0")).weight)
    }
}

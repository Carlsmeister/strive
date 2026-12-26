package se.carlsmeister.strive.export

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.memoryDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportTest {
    private val graph = AppGraph(memoryDriver())
    private val sessions = graph.sessions
    private val settings = graph.settings
    private val zone = TimeZone.of("Europe/Stockholm")

    @AfterTest
    fun close() = graph.close()

    private suspend fun finished(name: String, start: Long, end: Long): Long {
        val id = sessions.start(name, start)
        sessions.finish(id, Finish.WithoutThem, end)
        return id
    }

    private suspend fun offered(period: ExportPeriod, last: LastExport?) = sessions.history().first().forExport(period, last)

    private fun millis(local: String) = LocalDateTime.parse(local).toInstant(zone).toEpochMilliseconds()

    private fun List<Workout>.names() = map { it.name }

    private fun written(workouts: List<Workout>, default: WeightUnit = WeightUnit.Kg) =
        Json.parseToJsonElement(striveJson(workouts, default, zone)).jsonObject.objects("workouts")

    private fun JsonObject.objects(key: String) = getValue(key).jsonArray.map { it.jsonObject }

    private fun JsonObject.value(key: String) = getValue(key).jsonPrimitive

    @Test
    fun allHoldsEveryFinishedWorkoutAndNoOpenOneOrEditsCopy() = runTest {
        val a = finished("A", 1_000, 2_000)
        finished("B", 3_000, 4_000)
        sessions.edit(a)
        sessions.start("Open", 5_000)
        val all = offered(ExportPeriod.All, LastExport(9_000, 9_000))
        assertEquals(listOf("A", "B"), all.names())
        assertEquals(listOf("A", "B"), written(all).map { it.value("name").content })
    }

    @Test
    fun sinceTheLastExportHoldsOnlyWhatEndedAfterTheNewestItHeld() = runTest {
        finished("A", 1_000, 2_000)
        finished("B", 3_000, 4_000)
        finished("C", 5_000, 6_000)
        val since = offered(ExportPeriod.SinceLast, LastExport(at = 4_500, through = 4_000))
        assertEquals(listOf("C"), since.names())
        assertEquals(since.size, written(since).size)
        assertEquals(emptyList(), offered(ExportPeriod.SinceLast, LastExport(at = 6_500, through = 6_000)))
    }

    @Test
    fun withNoExportYetTheDefaultPeriodHoldsEveryFinishedWorkout() = runTest {
        finished("A", 1_000, 2_000)
        finished("B", 3_000, 4_000)
        assertNull(settings.lastExport().first())
        assertEquals(listOf("A", "B"), offered(ExportPeriod.SinceLast, null).names())
    }

    @Test
    fun aWorkoutOpenDuringTheExportIsOfferedThoughItsEndIsCorrected() = runTest {
        finished("A", 1_000, 2_000)
        val open = sessions.start("Open", 3_000)
        sessions.finish(open, Finish.WithoutThem, 11_000)
        sessions.setEnd(open, 5_000)
        assertEquals(listOf("Open"), offered(ExportPeriod.SinceLast, LastExport(at = 10_000, through = 2_000)).names())
    }

    @Test
    fun anExportedWorkoutIsOfferedAgainOnlyWhenItsEndMovesLater() = runTest {
        val last = LastExport(at = 3_000, through = 2_000)
        val id = finished("A", 1_000, 2_000)
        sessions.rename(id, "A2")
        assertEquals(emptyList(), offered(ExportPeriod.SinceLast, last))
        sessions.setEnd(id, 2_500)
        assertEquals(listOf("A2"), offered(ExportPeriod.SinceLast, last).names())
    }

    @Test
    fun aLastExportThatCannotBeReadCountsAsNone() = runTest {
        for (bad in listOf("", "12", "a,b", "1,2,3")) {
            settings.put(LAST_EXPORT_KEY, bad)
            assertNull(settings.lastExport().first(), "\"$bad\"")
        }
        settings.putLastExport(LastExport(12, 34))
        assertEquals(LastExport(12, 34), settings.lastExport().first())
    }

    @Test
    fun theFileIsNamedForTheDayItIsMade() {
        assertEquals("strive-2026-11-09.json", exportName(millis("2026-11-09T23:30"), zone))
        assertEquals("strive-2026-11-10.json", exportName(millis("2026-11-10T00:30"), zone))
    }

    @Test
    fun theFilesSizeIsRoundedAndNeverZero() {
        assertEquals(listOf(1, 1, 2, 84), listOf(3, 1_499, 1_500, 84_200).map(::kilobytes))
    }

    @Test
    fun aWorkoutCarriesWhatALogEntryNeeds() {
        fun exercise(name: String, type: ExerciseType, vararg sets: WorkoutSet, note: String = "") =
            SessionExercise(1, 1, name, type, null, note, sets.toList())

        val push = Workout(
            1, "Push A", millis("2026-11-02T17:05"), millis("2026-11-02T18:03"), "Kändes stark idag.", 7,
            listOf(
                exercise(
                    "Bench Press BB", ExerciseType.WeightReps,
                    WorkoutSet(1, weight = 40.0, reps = 10, done = true, kind = SetKind.Warmup),
                    WorkoutSet(2, weight = 80.0, reps = 8, rir = 2, done = true),
                    WorkoutSet(3, weight = 80.0, reps = 8, done = false),
                    note = "Tung",
                ),
                exercise("Plank", ExerciseType.Time, WorkoutSet(4, seconds = 45, done = true)),
                exercise("Walking Lunge", ExerciseType.Distance, WorkoutSet(5, metres = 20.0, done = true)),
            ),
        )
        val workout = written(listOf(push), WeightUnit.Lb).single()
        assertTrue(workout.value("start").content.startsWith("2026-11-02T17:05:00+01:00"))
        assertEquals(7, workout.value("rpe").int)
        assertEquals("Kändes stark idag.", workout.value("note").content)

        val (bench, plank, lunge) = workout.objects("exercises")
        assertEquals("Tung", bench.value("note").content)
        assertEquals("lb", bench.value("unit").content)
        assertEquals(listOf("warmup", "normal"), bench.objects("sets").map { it.value("kind").content })
        val (warmup, working) = bench.objects("sets")
        assertEquals(40.0, warmup.value("weight").double)
        assertEquals(10, warmup.value("reps").int)
        assertFalse("rir" in warmup)
        assertEquals(80.0, working.value("weight").double)
        assertEquals(8, working.value("reps").int)
        assertEquals(2, working.value("rir").int)
        assertEquals(45, plank.objects("sets").single().value("seconds").int)
        assertEquals(20.0, lunge.objects("sets").single().value("metres").double)
    }
}

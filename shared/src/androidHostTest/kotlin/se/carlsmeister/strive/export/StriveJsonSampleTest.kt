package se.carlsmeister.strive.export

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The sample file and ADR 0014 are what a reader of the export is built from, so both are held to what the app writes. */
class StriveJsonSampleTest {
    private val zone = TimeZone.of("Europe/Stockholm")
    private val sample = File("../docs/strive-json-sample.json").readText().trim()

    private fun millis(local: String) = LocalDateTime.parse(local).toInstant(zone).toEpochMilliseconds()

    @Suppress("LongParameterList")
    private fun exercise(
        name: String, type: ExerciseType, vararg sets: WorkoutSet, note: String = "", skipped: Boolean = false, superset: Long? = null,
        perSide: Boolean = false, unit: WeightUnit? = null,
    ) = SessionExercise(1, 1, name, type, null, note, sets.toList(), skipped = skipped, superset = superset, perSide = perSide, unit = unit)

    @Test
    fun theSampleLogIsWrittenAsTheSampleFile() {
        val workouts = listOf(
            Workout(
                1, "Push A", millis("2026-10-24T10:00") + 400, millis("2026-10-24T11:02"), "Slept well.", 7,
                listOf(
                    exercise(
                        "Bench Press BB", ExerciseType.WeightReps,
                        WorkoutSet(1, weight = 40.0, reps = 10, done = true, kind = SetKind.Warmup),
                        WorkoutSet(2, weight = 77.5, reps = 8, rir = 2, done = true),
                        WorkoutSet(3, weight = 77.5, reps = 7, rir = 0, done = true, kind = SetKind.Failure),
                        note = "Pause on the chest.",
                    ),
                    exercise(
                        "Leg Press", ExerciseType.WeightReps, WorkoutSet(4, weight = 180.0, reps = 12, done = true, kind = SetKind.Drop),
                        superset = 1, unit = WeightUnit.Lb,
                    ),
                    exercise("Pull Up", ExerciseType.BodyweightReps, WorkoutSet(5, weight = 5.0, reps = 6, rir = 1, done = true), superset = 1),
                    exercise("Tricep Dips", ExerciseType.BodyweightReps, skipped = true),
                ),
            ),
            Workout(
                2, "Core", millis("2026-10-26T17:05"), millis("2026-10-26T17:30"), "", null,
                listOf(
                    exercise("Side Plank", ExerciseType.Time, WorkoutSet(6, seconds = 45, done = true), perSide = true),
                    exercise("Farmers Walk", ExerciseType.Distance, WorkoutSet(7, weight = 24.0, seconds = 32, metres = 40.0, done = true)),
                ),
            ),
        )
        assertEquals(sample, striveJson(workouts, WeightUnit.Kg, zone))
    }

    @Test
    fun everyFieldOfTheSampleIsInTheRecord() {
        val keys = keysOf(Json.parseToJsonElement(sample))
        val record = File("../docs/adr/0014-strive-json.md").readText()
        assertEquals(emptySet(), keys.filterNot { "| `$it` |" in record }.toSet())
        assertEquals(
            setOf(
                "format", "version", "workouts", "name", "start", "end", "rpe", "note", "exercises", "type", "unit", "per_side", "skipped",
                "superset", "sets", "kind", "weight", "reps", "rir", "seconds", "metres",
            ),
            keys,
        )
    }

    private fun keysOf(json: JsonElement): Set<String> = when (json) {
        is JsonObject -> json.keys + json.values.flatMap(::keysOf)
        is JsonArray -> json.flatMap(::keysOf).toSet()
        is JsonPrimitive -> emptySet()
    }
}

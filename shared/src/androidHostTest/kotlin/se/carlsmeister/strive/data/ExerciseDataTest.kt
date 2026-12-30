package se.carlsmeister.strive.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import se.carlsmeister.strive.library.Equipment
import se.carlsmeister.strive.library.Patterns
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The prompts file repeats a part of the exercise data, so the data is held to the app's keys and the two files to each other. */
class ExerciseDataTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val data = File("src/commonMain/composeResources/files/exercises.json").readText()
    private val prompts = File("../docs/design/17-strength/exercise-prompts.md").readText()

    @Test
    fun everyExerciseHasItsFieldsFilledWithAllowedValues() {
        val rows = json.decodeFromString<List<SeedExercise>>(data)
        assertEquals(558, rows.size)
        assertEquals(558, rows.map { it.name.lowercase() }.toSet().size)
        assertEquals(12, Muscle.entries.size)
        assertEquals(5, ExerciseType.entries.size)
        val muscles = Muscle.entries.map { it.key }
        val types = ExerciseType.entries.map { it.key }
        val categories = Category.entries.map { it.key }
        for (row in rows) {
            for (text in listOf(row.name, row.stepsEn, row.tipsEn, row.stepsSv, row.tipsSv)) assertTrue(text.isNotBlank(), row.name)
            for (muscle in row.secondaryMuscles + row.primaryMuscle) assertTrue(muscle in muscles, row.name)
            assertTrue(row.type in types, row.name)
            assertTrue(row.category in categories, row.name)
            assertTrue(row.equipment in Equipment.keys, row.name)
            assertTrue(row.pattern in Patterns.keys, row.name)
            if (row.type == ExerciseType.WeightReps.key) assertNotNull(row.step, row.name)
        }
        assertNoLinks(data)
    }

    @Test
    fun thePromptsFileHasOnePromptPerExercise() {
        val rows = json.decodeFromString<List<JsonObject>>(data)
        val expected = rows.map { row ->
            val name = row.getValue("name").jsonPrimitive.content
            val prompt = assertNotNull(row["prompt"], "$name has no prompt").jsonObject.mapValues { it.value.jsonPrimitive.content }
            for (key in listOf("equipment", "view", "start", "end", "primary")) assertTrue(prompt.getValue(key).isNotBlank(), "$name: $key")
            """
            $name

            ```
            Exercise: $name.
            Equipment: ${prompt["equipment"]}.
            View: ${prompt["view"]}, chosen so the primary muscles face the viewer.
            Start position: ${prompt["start"]}
            End position: ${prompt["end"]}
            Primary muscles (saturated red): ${prompt["primary"]}.
            Secondary muscles (light red): ${prompt.getValue("secondary").ifEmpty { "none" }}.
            ```
            """.trimIndent()
        }
        val blocks = prompts.split(Regex("(?m)^## ")).drop(1).map { it.trim() }
        assertEquals(expected.sorted(), blocks.sorted())
        assertNoLinks(prompts)
    }

    private fun assertNoLinks(text: String) {
        for (link in listOf("http", "www.")) assertFalse(text.contains(link, ignoreCase = true), link)
    }
}

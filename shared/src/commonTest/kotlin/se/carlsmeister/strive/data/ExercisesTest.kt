package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.fixture.exerciseSeed
import se.carlsmeister.strive.library.LibraryFilter
import se.carlsmeister.strive.library.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExercisesTest {
    private val driver = memoryDriver()
    private val database = StriveDatabase(driver)
    private val settings = SqlSettings(database)
    private val exercises = SqlExercises(database)

    private fun seed(name: String = "Bench Press BB", steps: String = "1. Press.") = """
        [{"name": "$name", "aliases": "bench | Bänkpress", "primary_muscle": "chest", "secondary_muscles": ["triceps", "shoulders"],
          "pattern": "Horisontell press", "equipment": "Skivstång", "type": "weight_reps", "per_side": false, "step": 2.5, "bar": 20,
          "category": "strength", "steps_en": "$steps", "tips_en": "Tip.", "steps_sv": "1. Pressa.", "tips_sv": "Tips.",
          "prompt": {"view": "side"}, "verified": false}]
    """.trimIndent()

    @Test
    fun aFreshDatabaseGetsTheSeed() = runTest {
        seedExercises(seed(), version = 1, exercises, settings)
        val bench = exercises.all().first().single()
        assertEquals("Bench Press BB", bench.name)
        assertEquals(listOf("bench", "Bänkpress"), bench.aliases)
        assertEquals(Muscle.Chest, bench.primary)
        assertEquals(listOf(Muscle.Triceps, Muscle.Shoulders), bench.secondary)
        assertEquals(ExerciseType.WeightReps, bench.type)
        assertEquals(20.0, bench.bar)
        assertNull(bench.mark)
    }

    @Test
    fun aNewerSeedUpdatesAnExerciseButKeepsItsMark() = runTest {
        seedExercises(seed(), version = 1, exercises, settings)
        val id = exercises.all().first().single().id
        exercises.setMark(id, Mark.Yes)
        seedExercises(seed(steps = "1. Press harder."), version = 2, exercises, settings)
        val bench = exercises.all().first().single()
        assertEquals("1. Press harder.", bench.stepsEn)
        assertEquals(Mark.Yes, bench.mark)
    }

    @Test
    fun theSameSeedVersionDoesNotRunAgain() = runTest {
        seedExercises(seed(), version = 1, exercises, settings)
        seedExercises(seed(steps = "1. Changed."), version = 1, exercises, settings)
        assertEquals("1. Press.", exercises.all().first().single().stepsEn)
    }

    @Test
    fun anExerciseReadsBackById() = runTest {
        seedExercises(seed(), version = 1, exercises, settings)
        val id = exercises.all().first().single().id
        assertEquals("Bench Press BB", exercises.byId(id).first()?.name)
    }

    @Test
    fun aChosenUnitIsKeptThroughAReseed() = runTest {
        seedExercises(seed(), version = 1, exercises, settings)
        val bench = exercises.all().first().single().id
        exercises.setSettings(bench, 2.5, 20.0, WeightUnit.Lb)
        seedExercises(seed(steps = "1. Press harder."), version = 2, exercises, settings)
        assertEquals(WeightUnit.Lb, exercises.byId(bench).first()!!.unit)
    }

    @Test
    fun aNewerSeedInsertsNoExerciseRenamedDeletedOrInOtherCapitals() = runTest {
        var version = 0
        suspend fun take(steps: String, vararg names: String) = names.forEach { seedExercises(seed(it, steps), ++version, exercises, settings) }
        take("1. Press.", "Bench Press BB", "Squat BB", "copenhagen plank")
        driver.execute(null, "UPDATE exercise SET name = 'Bänkpress', edited = 1 WHERE name = 'Bench Press BB'", 0)
        driver.execute(null, "DELETE FROM exercise WHERE name = 'Squat BB'", 0)
        driver.execute(null, "INSERT INTO deleted_seed VALUES ('Squat BB')", 0)
        take("1. New.", "Bench Press BB", "Squat BB", "Copenhagen Plank")
        val steps = exercises.all().first().associate { it.name to it.stepsEn }
        assertEquals(mapOf("Bänkpress" to "1. Press.", "copenhagen plank" to "1. Press."), steps)
    }

    /** ADR 0008: the gym's EZ bar weighs 7.5 kg, so Curl EZ at 27.5 kg takes 10 a side (#92). */
    @Test
    fun theEzBarExercisesAreSeededWithTheGymsEzBar() = runTest {
        seedExercises(exerciseSeed(), EXERCISE_SEED, exercises, settings)
        val ez = exercises.all().first().filter { it.equipment == "EZ-stång" }
        assertEquals(List(8) { 7.5 }, ez.map { it.bar })
        val load = load(27.5, ez.first { it.name == "Curl EZ" }.bar!!, WeightUnit.Kg.defaultPlates)
        assertEquals("10", plateText((load as Load.Plates).perSide, swedish = false))
    }

    /**
     * Seed 2 shipped the EZ bar as 10 kg; an app that took it gets the corrected one, as long as its bar is not Carl's own, its unit is not
     * lb and it is not `edited`.
     */
    @Test
    fun anInstalledAppTakesTheCorrectedEzBar() = runTest {
        seedExercises(seed(name = "Curl EZ").replace("\"bar\": 20", "\"bar\": 10"), version = 2, exercises, settings)
        assertEquals(10.0, exercises.all().first().single().bar)
        seedExercises(exerciseSeed(), EXERCISE_SEED, exercises, settings)
        assertEquals(7.5, exercises.all().first().first { it.name == "Curl EZ" }.bar)
    }

    private val stations = mapOf(
        "Wall Balls" to ExerciseType.WeightReps, "Sandbag Lunges" to ExerciseType.WeightReps, "Burpee Broad Jump" to ExerciseType.Distance,
        "Sled Pull" to ExerciseType.Distance, "Rowing Machine" to ExerciseType.Distance,
    )

    /** Seed 3 lacked them, so an app that took it needs a newer seed to get them (#93). */
    @Test
    fun anAppThatTookSeedThreeGetsTheMissingStations() = runTest {
        seedExercises(seed(), version = 3, exercises, settings)
        seedExercises(exerciseSeed(), EXERCISE_SEED, exercises, settings)
        assertEquals(stations, exercises.all().first().filter { it.name in stations }.associate { it.name to it.type })
    }

    @Test
    fun theMissingStationsAreFoundBySearch() = runTest {
        seedExercises(exerciseSeed(), EXERCISE_SEED, exercises, settings)
        val all = exercises.all().first()
        fun found(query: String) = filter(all, LibraryFilter(query = query)).values.flatten().map { it.name }
        assertTrue("Wall Balls" in found("wall"))
        assertEquals(listOf("Sandbag Lunges"), found("sandbag"))
        assertTrue("Rowing Machine" in found("rower"))
        assertTrue("Rowing Machine" in found("roddmaskin"))
    }
}

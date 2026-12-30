package se.carlsmeister.strive.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OwnExercisesTest {
    private val driver = memoryDriver()
    private val database = StriveDatabase(driver)
    private val exercises = SqlExercises(database)
    private val sessions = SqlSessions(database)
    private val settings = SqlSettings(database)

    private val plank = ExerciseDraft(name = "Copenhagen Plank", primary = Muscle.Core, secondary = listOf(Muscle.Glutes), pattern = "Bål",
        equipment = "Kroppsvikt", type = ExerciseType.Time, perSide = true, steps = "Lie on your side.\nLift your hips.")
    private val press = ExerciseDraft(name = "Floor Press", primary = Muscle.Chest)

    private suspend fun made(draft: ExerciseDraft) = assertNotNull(exercises.create(draft, false))

    private suspend fun read(id: Long) = exercises.byId(id).first()!!

    private suspend fun named(name: String) = exercises.library().first().first { it.name == name }

    /** An open workout with [id] in it, and its one empty set. */
    private suspend fun started(id: Long): Long = sessions.start("Pass", 0).also { sessions.add(it, listOf(id)) }

    private suspend fun Long.sets() = sessions.workout(this).first()!!.exercises.single().sets

    /** A finished workout with two done sets of [id]. */
    private suspend fun finished(id: Long): Long {
        val workout = started(id)
        sessions.saveSet(workout.sets().single().copy(weight = 80.0, reps = 8, done = true))
        sessions.addSet(sessions.workout(workout).first()!!.exercises.single().id)
        sessions.saveSet(workout.sets().last().copy(done = true))
        sessions.finish(workout, Finish.WithoutThem, 1)
        return workout
    }

    /** The exercise named [broken] has a muscle the app does not know. */
    private suspend fun seed(
        version: Int, steps: String, vararg names: String, step: Double? = 2.5, bar: Double? = 20.0, broken: String? = null,
    ) = seedExercises(
        names.joinToString(",", "[", "]") {
            """{"name": "$it", "primary_muscle": "${if (it == broken) "neck" else "chest"}", "secondary_muscles": [],
                "pattern": "Horisontell press", "equipment": "Skivstång",
                "type": "weight_reps", "per_side": false, "step": $step, "bar": $bar, "category": "strength",
                "steps_en": "$steps", "tips_en": "Tip.", "steps_sv": "$steps", "tips_sv": "Tips."}"""
        },
        version, exercises, settings,
    )

    /** What a seed correction can reach of [id], and its unit. */
    private suspend fun seeded(id: Long) = read(id).let { listOf(it.stepsEn, it.step, it.bar, it.unit) }

    /** The whole library as it is stored, with `edited` and the own step and bar flags. */
    private fun rows() = database.exerciseQueries.library().executeAsList()

    @Test
    fun aCreatedExerciseReadsBackAsItWasFilledIn() = runTest {
        val e = read(made(plank))
        assertEquals("Copenhagen Plank", e.name)
        assertEquals(ExerciseType.Time, e.type)
        assertTrue(e.perSide)
        assertEquals(Muscle.Core, e.primary)
        assertEquals(listOf(Muscle.Glutes), e.secondary)
        assertEquals("Bål" to "Kroppsvikt", e.pattern to e.equipment)
        assertEquals(Category.Strength, e.category)
        assertNull(e.step)
        assertNull(e.bar)
        assertNull(e.note)
        assertEquals("1. Lie on your side.\n2. Lift your hips.", e.stepsEn)
        assertEquals("", e.stepsSv)
        assertEquals(e.stepsEn, e.stepsIn(true))
    }

    @Test
    fun aNoteIsStoredTrimmedAndABlankOneNotAtAll() = runTest {
        assertEquals("Slow down", read(made(plank.copy(note = " Slow down "))).note)
        assertNull(read(made(press.copy(note = "  "))).note)
    }

    @Test
    fun instructionsAreNumberedOnce() = runTest {
        assertEquals("1. Sit.\n2. Stand.", read(made(plank.copy(steps = "1. Sit.\n\n 2. Stand."))).stepsEn)
    }

    @Test
    fun aStepThatStartsWithADecimalKeepsIt() = runTest {
        val id = made(plank.copy(steps = "2.5 kg in each hand.\n3."))
        assertEquals("1. 2.5 kg in each hand.", read(id).stepsEn)
        assertEquals("2.5 kg in each hand.", read(id).draft(false).steps)
    }

    @Test
    fun instructionsAreWrittenInTheAppsLanguageOnly() = runTest {
        val id = made(plank)
        val english = read(id).stepsEn
        assertTrue(exercises.update(id, read(id).draft(true).copy(pattern = "Annat"), true))
        assertEquals("", read(id).stepsSv)
        assertTrue(exercises.update(id, read(id).draft(true).copy(steps = "Ligg på sidan."), true))
        assertEquals("1. Ligg på sidan." to english, read(id).let { it.stepsSv to it.stepsEn })
    }

    @Test
    fun aNameAlreadyTakenIsRefused() = runTest {
        val first = made(plank.copy(name = "Övning ett"))
        val other = made(plank)
        assertNull(exercises.create(plank.copy(name = " övning ETT "), false))
        assertFalse(exercises.update(other, plank.copy(name = " övning ETT "), false))
        assertEquals("Copenhagen Plank", read(other).name)
        exercises.setArchived(first, true)
        assertNull(exercises.create(plank.copy(name = " övning ETT "), false))
        assertTrue(exercises.update(first, read(first).draft(false), false))
    }

    @Test
    fun anExerciseWithSetsRefusesAnotherType() = runTest {
        val id = made(press)
        val before = read(id)
        val workout = started(id)
        assertFalse(exercises.update(id, press.copy(name = "Other", type = ExerciseType.Reps), false))
        assertEquals(before, read(id))
        assertTrue(exercises.update(id, press.copy(name = "Other"), false))
        assertEquals("Other", read(id).name)
        assertEquals(1, workout.sets().size)

        val unused = made(press)
        assertTrue(exercises.update(unused, press.copy(type = ExerciseType.Reps), false))
        assertEquals(ExerciseType.Reps, read(unused).type)
        assertNull(read(unused).step)
    }

    @Test
    fun aTimeExerciseWithSetsRefusesAnotherPerSide() = runTest {
        val time = made(plank)
        val weight = made(press)
        started(time)
        started(weight)
        assertFalse(exercises.update(time, plank.copy(perSide = false), false))
        assertTrue(read(time).perSide)
        assertTrue(exercises.update(weight, press.copy(perSide = true), false))
        assertTrue(read(weight).perSide)
    }

    @Test
    fun usageCountsLoggedSetsOnceWhileAnEditIsOpen() = runTest {
        val id = made(press)
        assertEquals(Usage(), exercises.usage(id).first())
        sessions.edit(finished(id))
        assertEquals(Usage(true, 4, 2), exercises.usage(id).first())
    }

    @Test
    fun aUsedExerciseCanBeArchivedButNotDeleted() = runTest {
        val id = made(press)
        finished(id)
        val history = sessions.history().first()
        assertFalse(exercises.delete(id))

        exercises.setArchived(id, true)
        assertEquals(emptyList(), exercises.all().first())
        assertEquals(emptyList(), sessions.recent(6).first())
        assertTrue(exercises.library().first().single().archived)
        assertEquals(history, sessions.history().first())

        exercises.setArchived(id, false)
        assertEquals(id, exercises.all().first().single().id)
        assertEquals(listOf(id to "Floor Press"), sessions.recent(6).first())
    }

    @Test
    fun anExerciseNeverUsedCanBeDeleted() = runTest {
        val id = made(press)
        val other = made(plank.copy(alternativeId = id))
        assertEquals(id, read(other).alternativeId)
        assertTrue(exercises.delete(id))
        assertEquals(listOf(other), exercises.library().first().map { it.id })
        assertNull(read(other).alternativeId)
    }

    @Test
    fun anExerciseSkippedInAFinishedWorkoutCannotBeDeleted() = runTest {
        val id = made(press)
        val workout = started(id)
        val entry = sessions.workout(workout).first()!!.exercises.single()
        sessions.skip(entry.id, true)
        sessions.deleteSet(entry.sets.single().id)
        sessions.finish(workout, Finish.WithoutThem, 1)
        assertEquals(Usage(true, 0, 0), exercises.usage(id).first())
        assertFalse(exercises.delete(id))
    }

    @Test
    fun anExerciseInATemplateCannotBeDeleted() = runTest {
        val id = made(press)
        SqlTemplates(database).create("Push A", "", listOf(PlannedExercise(id, listOf(PlannedSet(reps = 6..8)))))
        assertEquals(Usage(true, 0, 0), exercises.usage(id).first())
        assertFalse(exercises.delete(id))
        assertEquals("Floor Press", read(id).name)
    }

    @Test
    fun aNewerSeedLeavesOwnAndRenamedExercisesAlone() = runTest {
        seed(1, "1. Old.", "Bench Press BB", "Squat BB")
        val bench = named("Bench Press BB")
        val renamed = bench.draft(false).copy(name = "Bänkpress", mark = Mark.Yes, note = "Slow down")
        assertTrue(exercises.update(bench.id, renamed, false))
        assertTrue(exercises.delete(named("Squat BB").id))
        made(plank.copy(mark = Mark.Test, note = "Left first"))
        made(press.copy(name = "sissy squat"))
        val before = exercises.library().first()
        assertEquals(listOf("Bänkpress", "Copenhagen Plank", "sissy squat"), before.map { it.name })
        assertEquals(listOf(Mark.Yes to "Slow down", Mark.Test to "Left first", null to null), before.map { it.mark to it.note })

        seed(2, "1. New.", "Bench Press BB", "Squat BB", "Copenhagen Plank", "Sissy Squat")
        assertEquals(before, exercises.library().first())
    }

    @Test
    fun aMarkOrNoteAloneKeepsSeedCorrectionsComing() = runTest {
        seed(1, "1. Old.", "Bench Press BB")
        val id = named("Bench Press BB").id
        assertTrue(exercises.update(id, read(id).draft(false).copy(mark = Mark.Sub, note = "Slow down"), false))
        seed(2, "1. New.", "Bench Press BB")
        assertEquals("1. New.", read(id).stepsEn)
        assertEquals(Mark.Sub to "Slow down", read(id).let { it.mark to it.note })

        assertTrue(exercises.update(id, read(id).draft(false).copy(pattern = "Annat"), false))
        seed(3, "1. Newest.", "Bench Press BB")
        assertEquals("1. New." to "Annat", read(id).let { it.stepsEn to it.pattern })
    }

    /** About writes each by itself, without a draft. */
    @Test
    fun aMarkAndAnAlternativeSetOnAboutKeepSeedCorrectionsComing() = runTest {
        seed(1, "1. Old.", "Bench Press BB", "Push Up")
        val id = named("Bench Press BB").id
        val other = named("Push Up").id
        exercises.setMark(id, Mark.Sub)
        exercises.setAlternative(id, other)
        seed(2, "1. New.", "Bench Press BB", "Push Up")
        assertEquals(Triple("1. New.", Mark.Sub, other), read(id).let { Triple(it.stepsEn, it.mark, it.alternativeId) })
        assertNull(read(other).alternativeId)
        exercises.setAlternative(id, null)
        assertNull(read(id).alternativeId)
    }

    /** Most bodyweight exercises are seeded without a step, which the form shows as 2.5. */
    @Test
    fun aMarkOnAnExerciseWithoutAStepKeepsSeedCorrectionsComing() = runTest {
        database.exerciseQueries.insertSeed("Pull Up", "", "back", "", "", "", "bodyweight_reps", false, null, null, "strength", "", "", "", "")
        val id = named("Pull Up").id
        assertTrue(exercises.update(id, read(id).draft(false).copy(mark = Mark.Yes), false))
        seed(1, "1. New.", "Pull Up")
        assertEquals("1. New.", read(id).stepsEn)
    }

    /** The form hides Unit for the other types, so one tapped before the type was changed would be stored out of sight. */
    @Test
    fun aUnitIsStoredOnlyForATypeThatWeighs() = runTest {
        assertEquals(WeightUnit.Lb, read(made(press.copy(unit = WeightUnit.Lb))).unit)
        assertNull(read(made(plank.copy(unit = WeightUnit.Lb))).unit)
    }

    @Test
    fun aMarkOnATimeExerciseWithAUnitKeepsSeedCorrectionsComing() = runTest {
        database.exerciseQueries.insertSeed("Plank", "", "core", "", "", "", "time", false, null, null, "strength", "", "", "", "")
        driver.execute(null, "UPDATE exercise SET unit = 'lb'", 0)
        val id = named("Plank").id
        assertEquals(WeightUnit.Lb, read(id).unit)
        assertTrue(exercises.update(id, read(id).draft(false).copy(mark = Mark.Yes), false))
        seed(1, "1. New.", "Plank")
        assertEquals("1. New.", read(id).stepsEn)
    }

    @Test
    fun aStepBarOrUnitSetInAWorkoutKeepsTheOtherCorrectionsComing() = runTest {
        val names = arrayOf("Bench Press BB", "Incline Press BB", "Squat BB")
        seed(5, "1. Old.", *names)
        val (bench, incline, squat) = names.map { named(it).id }
        exercises.setSettings(bench, 1.25, 20.0, null)
        exercises.setSettings(incline, 2.5, null, null)
        exercises.setSettings(squat, 2.5, 20.0, WeightUnit.Lb)
        seed(6, "1. New.", *names, step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 1.25, 15.0, null), seeded(bench))
        assertEquals(listOf("1. New.", 5.0, null, null), seeded(incline))
        // The seed's numbers are kg, so an exercise set to lb keeps its own.
        assertEquals(listOf("1. New.", 2.5, 20.0, WeightUnit.Lb), seeded(squat))
    }

    @Test
    fun aStepBarOrUnitSetInTheFormKeepsTheOtherCorrectionsComing() = runTest {
        val names = arrayOf("Bench Press BB", "Incline Press BB", "Squat BB")
        seed(5, "1. Old.", *names)
        val (bench, incline, squat) = names.map { named(it).id }
        suspend fun save(id: Long, change: ExerciseDraft.() -> ExerciseDraft) =
            assertTrue(exercises.update(id, read(id).draft(false).change(), false))
        save(bench) { copy(step = 1.25, mark = Mark.Yes, note = "Slow down", alternativeId = incline) }
        save(incline) { copy(bar = null) }
        save(squat) { copy(unit = WeightUnit.Lb) }
        seed(6, "1. New.", *names, step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 1.25, 15.0, null), seeded(bench))
        assertEquals(Triple(Mark.Yes, "Slow down", incline), read(bench).let { Triple(it.mark, it.note, it.alternativeId) })
        assertEquals(listOf("1. New.", 5.0, null, null), seeded(incline))
        assertEquals(listOf("1. New.", 2.5, 20.0, WeightUnit.Lb), seeded(squat))
    }

    /** The settings sheet and the form turn a named bar with the unit: Olympic 20 kg is Olympic 45 lb. */
    @Test
    fun aUnitChangeMakesANamedBarCarls() = runTest {
        seed(5, "1. Old.", "Squat BB")
        val id = named("Squat BB").id
        exercises.setSettings(id, 2.5, 45.0, WeightUnit.Lb)
        seed(6, "1. New.", "Squat BB", step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 2.5, 45.0, WeightUnit.Lb), seeded(id))
        exercises.setSettings(id, 2.5, 20.0, WeightUnit.Kg)
        seed(7, "1. New.", "Squat BB", step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 5.0, 20.0, WeightUnit.Kg), seeded(id))
    }

    /** Done in the settings sheet stores a missing step as 2.5 without Carl having chosen it. */
    @Test
    fun settingsSavedUnchangedTakeTheCorrectedStepAndBar() = runTest {
        seed(5, "1. Old.", "Bench Press BB")
        seed(6, "1. Old.", "Pull Up", step = null, bar = null)
        val bench = named("Bench Press BB").id
        val pullUp = named("Pull Up").id
        exercises.setSettings(bench, 2.5, 20.0, null)
        exercises.setSettings(pullUp, 2.5, null, null)
        seed(7, "1. New.", "Bench Press BB", "Pull Up", step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 5.0, 15.0, null), seeded(bench))
        assertEquals(listOf("1. New.", 5.0, 15.0, null), seeded(pullUp))
    }

    @Test
    fun anotherFieldChangedWithTheStepEndsEveryCorrection() = runTest {
        seed(5, "1. Old.", "Bench Press BB", "Squat BB")
        val bench = named("Bench Press BB").id
        val squat = named("Squat BB").id
        assertTrue(exercises.update(bench, read(bench).draft(false).copy(pattern = "Annat", step = 1.25), false))
        assertTrue(exercises.update(squat, read(squat).draft(false).copy(name = "Knäböj"), false))
        val before = exercises.library().first()
        seed(6, "1. New.", "Bench Press BB", "Squat BB", step = 5.0, bar = 15.0)
        assertEquals(before, exercises.library().first())
    }

    /** Until version 10 a changed step, bar or unit set edited too, so such a row is written here by hand. */
    @Test
    fun anExerciseEditedBeforeTheSplitKeepsWhatCarlChanged() = runTest {
        val names = arrayOf("Bench Press BB", "Incline Press BB", "Squat BB", "Deadlift BB", "Row BB", "Overhead Press BB")
        seed(4, "1. Old.", *names)
        val ids = names.map { named(it).id }
        val (bench, incline, squat, deadlift) = ids
        val (row, overhead) = ids.drop(4)
        fun edit(id: Long, change: String) = driver.execute(null, "UPDATE exercise SET $change, edited = 1 WHERE id = $id", 0)
        edit(bench, "step = 1.25")
        edit(incline, "bar = NULL, unit = 'kg'")
        edit(squat, "step = 1.25, pattern = 'Annat'")
        edit(deadlift, "name = 'Marklyft'")
        edit(row, "step = 1.25, bar = NULL, archived = 1")
        edit(overhead, "bar = 45, unit = 'lb'")
        val before = exercises.library().first()
        seed(5, "1. Old.", *names)
        assertEquals(before, exercises.library().first())

        seed(6, "1. New.", *names, step = 5.0, bar = 15.0)
        assertEquals(listOf("1. New.", 1.25, 15.0, null), seeded(bench))
        assertEquals(listOf("1. New.", 5.0, null, WeightUnit.Kg), seeded(incline))
        assertEquals(listOf("1. Old.", 1.25, 20.0, null), seeded(squat))
        assertEquals(listOf("1. Old.", 2.5, 20.0, null), seeded(deadlift))
        assertEquals(listOf("1. New.", 1.25, null, null), seeded(row))
        assertTrue(read(row).archived)
        assertEquals(listOf("1. New.", 2.5, 45.0, WeightUnit.Lb), seeded(overhead))
    }

    @Test
    fun aSeedThatFailsHalfWayLeavesEveryExerciseAsItWas() = runTest {
        val names = arrayOf("Bench Press BB", "Squat BB")
        seed(4, "1. Old.", *names)
        driver.execute(null, "UPDATE exercise SET edited = 1", 0)
        driver.execute(null, "UPDATE exercise SET step = 1.25 WHERE name = 'Bench Press BB'", 0)
        val before = rows()
        assertFailsWith<NoSuchElementException> { seed(5, "1. Old.", *names, broken = "Squat BB") }
        assertEquals(before, rows())
        assertEquals("4", settings.get(SEED_VERSION).first())
    }

    /** An app killed between a seed's transaction and the write of its number takes the same seed again. */
    @Test
    fun aReleaseRunAgainChangesNothing() = runTest {
        val names = arrayOf("Bench Press BB", "Squat BB")
        seed(4, "1. Old.", *names)
        driver.execute(null, "UPDATE exercise SET step = 1.25, edited = 1", 0)
        driver.execute(null, "UPDATE exercise SET pattern = 'Annat' WHERE name = 'Squat BB'", 0)
        seed(5, "1. Old.", *names)
        // Bench Press BB is released; Squat BB stays edited, so each repeat compares it again.
        assertEquals(listOf(false to true, true to false), rows().sortedBy { it.name }.map { it.edited to it.own_step })
        exercises.setSettings(named("Bench Press BB").id, 1.25, 15.0, null)
        val before = rows()
        for (stored in listOf("4", "no number")) {
            settings.put(SEED_VERSION, stored)
            seed(5, "1. Old.", *names)
            assertEquals(before, rows())
            assertEquals("5", settings.get(SEED_VERSION).first())
        }
    }

    @Test
    fun aFieldSetToWhatALaterSeedShipsStaysCarls() = runTest {
        seed(5, "1. Old.", "Bench Press BB")
        val id = named("Bench Press BB").id
        for (swedish in listOf(false, true)) assertTrue(exercises.update(id, read(id).draft(swedish).copy(steps = "Own."), swedish))
        seed(6, "1. Own.", "Bench Press BB")
        seed(7, "1. New.", "Bench Press BB")
        assertEquals("1. Own." to "1. Own.", read(id).let { it.stepsEn to it.stepsSv })
    }
}

package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.workout.changed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TemplatesTest {
    private val driver = memoryDriver()
    private val database = StriveDatabase(driver)
    private val sessions = SqlSessions(database)
    private val templates = SqlTemplates(database)
    private val bench = exercise("Bench Press BB")
    private val incline = exercise("Incline Press DB")
    private val row = exercise("Row BB")
    private val plank = exercise("Plank", "time")
    private val sled = exercise("Sled Push", "distance")
    private var clock = 0L

    private val target = PlannedSet(reps = 6..8, rir = 2..3, weight = 80.0, rest = 120)

    private fun exercise(name: String, type: String = "weight_reps"): Long {
        database.exerciseQueries.insertSeed(name, "", "chest", "", "", "", type, false, 2.5, 20.0, "strength", "", "", "", "")
        return database.exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private suspend fun opened(id: Long) = sessions.workout(id).first()!!

    private suspend fun read(template: Long) = templates.byId(template).first()!!

    /** Adds the exercise to the workout with [sets], stored as they are. */
    private suspend fun fill(workout: Long, exercise: Long, sets: List<WorkoutSet>) {
        sessions.add(workout, listOf(exercise))
        repeat(sets.size - 1) { sessions.addSet(opened(workout).exercises.last().id) }
        sets.zip(opened(workout).exercises.last().sets) { set, stored ->
            sessions.saveSet(set.copy(id = stored.id))
            database.sessionQueries.setKind(set.kind.key, stored.id)
        }
    }

    /** A finished workout, each one later than the one before. */
    private suspend fun finished(name: String, vararg exercises: Pair<Long, List<WorkoutSet>>): Workout {
        val id = sessions.start(name, ++clock)
        for ((exercise, sets) in exercises) fill(id, exercise, sets)
        sessions.finish(id, Finish.WithoutThem, clock)
        return opened(id)
    }

    /** A template with one bench set, [target]. */
    private suspend fun benchTemplate() = templates.create("Push A", "Long rests.", listOf(PlannedExercise(bench, listOf(target), "Slow down.")))

    /** A finished workout from [template], started at [at]. */
    private suspend fun doneFrom(template: Long, at: Long): Workout {
        val id = templates.start(template, at)!!
        sessions.finish(id, Finish.LogAsTheyStand, at)
        return opened(id)
    }

    /** What a workout from a template keeps of it. */
    private fun Workout.kept() = exercises.single().let { e -> listOf(templateId, e.cue, e.sets.map { it.repGoal to it.rirGoal }) }

    @Test
    fun aCreatedTemplateReadsBackAsItWasMade() = runTest {
        SqlExercises(database).setSettings(bench, 5.0, 45.0, WeightUnit.Lb)
        val plans = listOf(
            PlannedExercise(bench, listOf(PlannedSet(SetKind.Warmup, 10..10), target), "Slow down.", progression = false),
            PlannedExercise(plank, listOf(PlannedSet(seconds = 45)), superset = 1),
            PlannedExercise(sled, listOf(PlannedSet(metres = 40.0, weight = 100.0)), superset = 1),
        )
        val id = templates.create("Push A", "Long rests.", plans)
        val expected = Template(
            id, "Push A", "Long rests.", archived = false, lastDone = null,
            exercises = listOf(
                TemplateExercise(plans[0], "Bench Press BB", ExerciseType.WeightReps, Muscle.Chest, WeightUnit.Lb),
                TemplateExercise(plans[1], "Plank", ExerciseType.Time, Muscle.Chest, null),
                TemplateExercise(plans[2], "Sled Push", ExerciseType.Distance, Muscle.Chest, null),
            ),
        )
        assertEquals(expected, read(id))
        assertNull(templates.byId(id + 1).first())
    }

    @Test
    fun aStartedTemplateOpensWithItsExercisesTargetsAndCue() = runTest {
        finished("Pass", bench to listOf(
            WorkoutSet(0, 40.0, 10, rir = 5, done = true, kind = SetKind.Warmup), WorkoutSet(0, 77.5, 8, rir = 2, done = true),
            WorkoutSet(0, 80.0, 5, rir = 0, done = true),
        ))
        val working = PlannedSet(reps = 6..8, rir = 2..3, rest = 120)
        val template = templates.create("Push A", "", listOf(
            PlannedExercise(bench, listOf(PlannedSet(SetKind.Warmup, 10..10), working, working), "Skulderbladen ihop."),
            PlannedExercise(incline, listOf(PlannedSet(reps = 8..12)), superset = 1),
            PlannedExercise(row, listOf(PlannedSet(reps = 10..15)), superset = 1),
        ))
        val id = templates.start(template, 9)!!
        val open = sessions.open().first()!!
        assertEquals(listOf(id, "Push A", 9L, template), listOf(open.id, open.name, open.startedAt, open.templateId))
        assertEquals(
            listOf(Triple(bench, "Skulderbladen ihop.", null), Triple(incline, "", 1L), Triple(row, "", 1L)),
            open.exercises.map { Triple(it.exerciseId, it.cue, it.superset) },
        )
        assertEquals(
            listOf(
                WorkoutSet(0, 40.0, 10, kind = SetKind.Warmup, repGoal = 10..10),
                WorkoutSet(0, 77.5, 8, rest = 120, repGoal = 6..8, rirGoal = 2..3),
                WorkoutSet(0, 80.0, 5, rest = 120, repGoal = 6..8, rirGoal = 2..3),
            ),
            open.exercises.first().sets.map { it.copy(id = 0) },
        )
        assertEquals(
            listOf(listOf(WorkoutSet(0, reps = 12, repGoal = 8..12)), listOf(WorkoutSet(0, reps = 15, repGoal = 10..15))),
            open.exercises.drop(1).map { e -> e.sets.map { it.copy(id = 0) } },
        )
    }

    @Test
    fun aTemplateSavedFromAWorkoutOpensWithLastTimesRepsAndTheSavedGoals() = runTest {
        fun sets(weight: Double, vararg reps: Int) = reps.map { WorkoutSet(0, weight, it, done = true) }
        val template = templates.save(finished("Push", bench to sets(80.0, 8, 8, 7)), "Push A")
        finished("Other", bench to sets(85.0, 6, 6, 5))
        val open = opened(templates.start(template, 9)!!).exercises.single().sets
        assertEquals(listOf(85.0 to 6, 85.0 to 6, 85.0 to 5), open.map { it.weight to it.reps })
        assertEquals(listOf(8..8, 8..8, 7..7), open.map { it.repGoal })
    }

    @Test
    fun aSledPushOpensWithItsMetresAndItsWeight() = runTest {
        val first = finished("Sled", sled to listOf(WorkoutSet(0, weight = 100.0, metres = 40.0, done = true)))
        val template = templates.save(first, "Sled")
        // Done lighter and shorter since, so the values can only be the template's.
        finished("Other", sled to listOf(WorkoutSet(0, weight = 60.0, metres = 20.0, done = true)))
        val set = opened(templates.start(template, 9)!!).exercises.single().sets.single()
        assertEquals(100.0 to 40.0, set.weight to set.metres)
        assertFalse(set.done)
    }

    @Test
    fun aSledPushSavedWithItsTimeOpensWithLastTimes() = runTest {
        fun push(weight: Double, metres: Double, seconds: Int) = listOf(WorkoutSet(0, weight, seconds = seconds, metres = metres, done = true))
        val template = templates.save(finished("Sled", sled to push(100.0, 40.0, 45)), "Sled")
        finished("Other", sled to push(60.0, 20.0, 38))
        val set = opened(templates.start(template, 9)!!).exercises.single().sets.single()
        assertEquals(Triple(100.0, 40.0, 38), Triple(set.weight, set.metres, set.seconds))
    }

    private fun opens(plan: List<PlannedSet>, vararg last: WorkoutSet, type: ExerciseType = ExerciseType.WeightReps) =
        openingSets(plan, type, last.toList().ifEmpty { null }).map { it.weight to it.reps }

    @Test
    fun aSetWithoutALastTimeOpensLikeTheOneBeforeIt() {
        assertEquals(List(3) { 50.0 to 9 }, opens(List(3) { PlannedSet(reps = 8..10) }, WorkoutSet(1, 50.0, 9)))
        assertEquals(
            List(2) { 10.0 to 9 },
            opens(listOf(PlannedSet(reps = 8..12), PlannedSet(SetKind.Failure, 8..12)), WorkoutSet(1, 10.0, 9), type = ExerciseType.BodyweightReps),
        )
        assertEquals(
            listOf(50.0 to 9, null to 15),
            opens(listOf(PlannedSet(reps = 8..10), PlannedSet(SetKind.Drop, 12..15)), WorkoutSet(1, 50.0, 9)),
        )
        assertEquals(listOf(50.0 to 9, 50.0 to 10), opens(listOf(PlannedSet(reps = 8..10), PlannedSet(reps = 10..12)), WorkoutSet(1, 50.0, 9)))
        assertEquals(List(3) { null to 10 }, opens(List(3) { PlannedSet(reps = 8..10) }))
    }

    @Test
    fun aWarmUpAndADropSetOpenWithTheirOwnLastTimesRepsOutsideTheRange() {
        val plan = listOf(PlannedSet(SetKind.Warmup, 10..10), PlannedSet(reps = 8..10), PlannedSet(SetKind.Drop, 12..15))
        val last = arrayOf(WorkoutSet(1, 20.0, 6, kind = SetKind.Warmup), WorkoutSet(2, 50.0, 7), WorkoutSet(3, 30.0, 18, kind = SetKind.Drop))
        assertEquals(listOf(20.0 to 6, 50.0 to 7, 30.0 to 18), opens(plan, *last))
    }

    @Test
    fun aPlannedWeightWinsOverLastTimes() {
        assertEquals(
            listOf(10.0 to 9),
            opens(listOf(PlannedSet(reps = 8..12, weight = 10.0)), WorkoutSet(1, 15.0, 9), type = ExerciseType.BodyweightReps),
        )
    }

    /** An exercise in a template alone can still be given another type. */
    @Test
    fun aSetOpensOnlyWithWhatItsTypeRecords() {
        val plan = listOf(PlannedSet(reps = 6..8, rir = 2..3, weight = 80.0, metres = 40.0, seconds = 30, rest = 120))
        val goals = WorkoutSet(0, rest = 120, repGoal = 6..8, rirGoal = 2..3)
        val expected = mapOf(
            ExerciseType.WeightReps to goals.copy(weight = 80.0, reps = 8),
            ExerciseType.BodyweightReps to goals.copy(weight = 80.0, reps = 8),
            ExerciseType.Reps to goals.copy(reps = 8),
            ExerciseType.Time to WorkoutSet(0, seconds = 30, rest = 120),
            ExerciseType.Distance to WorkoutSet(0, weight = 80.0, metres = 40.0, seconds = 30, rest = 120),
        )
        assertEquals(expected, ExerciseType.entries.associateWith { openingSets(plan, it, null).single() })
    }

    @Test
    fun aWorkoutKeepsItsTargetsWhenItsTemplateIsGone() = runTest {
        val template = benchTemplate()
        val id = templates.start(template, 1)!!
        templates.delete(template)
        assertEquals(listOf(template, "Slow down.", listOf(6..8 to 2..3)), opened(id).kept())
        assertEquals("", read(templates.save(opened(id), "Push A")).note)
    }

    @Test
    fun anEditKeepsTheTemplateItsCueAndItsTargets() = runTest {
        val template = benchTemplate()
        val original = doneFrom(template, 1_000)
        val copy = sessions.edit(original.id)
        assertFalse(changed(original, opened(copy)))
        sessions.setStart(copy, 3_601_000)
        assertEquals(1_000, read(template).lastDone)
        sessions.saveEdit(original.id, Finish.WithoutThem)
        assertEquals(3_601_000, read(template).lastDone)
        assertEquals(original.kept(), opened(original.id).kept())
    }

    @Test
    fun doingItAgainKeepsTheTemplate() = runTest {
        val template = benchTemplate()
        val first = doneFrom(template, 1)
        val again = sessions.again(first.id, 5)!!
        assertEquals(first.kept(), opened(again).kept())
        assertEquals(1, read(template).lastDone)
        sessions.finish(again, Finish.LogAsTheyStand, 6)
        assertEquals(5, read(template).lastDone)
    }

    @Test
    fun aTemplateSavedFromAnExerciseSwappedToATimedOneHasNoGoals() = runTest {
        val id = templates.start(benchTemplate(), 1)!!
        val swapped = opened(id).exercises.single()
        assertTrue(sessions.swap(swapped.id, plank))
        sessions.saveSet(opened(id).exercises.single().sets.single().copy(seconds = 45))
        val saved = read(templates.save(opened(id), "Core"))
        assertEquals(PlannedExercise(plank, listOf(PlannedSet(seconds = 45, rest = 120))), saved.exercises.single().plan)
    }

    @Test
    fun savingLeavesOutSkippedExercisesWeightsAndRir() = runTest {
        val id = sessions.start("Push", 1)
        sessions.add(id, listOf(bench, row), superset = true)
        val (first, partner) = opened(id).exercises
        sessions.saveSet(first.sets.single().copy(weight = 80.0, reps = 8, rir = 2, rest = 90, done = true))
        sessions.skip(partner.id, true)
        val template = read(templates.save(opened(id), "Push A"))
        assertEquals("Push A" to "", template.name to template.note)
        assertEquals(listOf(PlannedExercise(bench, listOf(PlannedSet(reps = 8..8, rest = 90)))), template.exercises.map { it.plan })
    }

    @Test
    fun aWorkoutFromATemplateSavedAgainKeepsTheGoalsTheCueAndTheTemplatesNote() = runTest {
        val id = templates.start(benchTemplate(), 1)!!
        sessions.saveSet(opened(id).exercises.single().sets.single().copy(reps = 5, rir = 0, done = true))
        sessions.setNote(id, "Tired today.")
        sessions.finish(id, Finish.WithoutThem, 2)
        val saved = read(templates.save(opened(id), "Push B"))
        assertEquals("Long rests.", saved.note)
        assertEquals(PlannedExercise(bench, listOf(target.copy(weight = null)), "Slow down."), saved.exercises.single().plan)
    }

    @Test
    fun aTemplateDoesNotStartOverAnOpenWorkout() = runTest {
        val template = benchTemplate()
        assertNull(templates.start(template + 1, 1))
        assertNull(sessions.open().first())
        val open = templates.start(template, 2)!!
        assertNull(templates.start(template, 3))
        assertEquals(listOf(open), database.sessionQueries.openRows().executeAsList().map { it.id })
    }

    @Test
    fun lastDoneIsTheLatestFinishedWorkout() = runTest {
        val template = benchTemplate()
        val id = templates.start(template, 3)!!
        assertNull(read(template).lastDone)
        sessions.finish(id, Finish.LogAsTheyStand, 4)
        assertEquals(3, read(template).lastDone)
        doneFrom(template, 7)
        doneFrom(benchTemplate(), 9)
        assertEquals(7, read(template).lastDone)
    }

    @Test
    fun templatesComeNewestFirst() = runTest {
        for (name in listOf("Push", "Pull", "Legs")) templates.create(name, "", emptyList())
        assertEquals(listOf("Legs", "Pull", "Push"), templates.all().first().map { it.name })
    }

    @Test
    fun aDeletedTemplatesIdIsNotUsedAgain() = runTest {
        val old = benchTemplate()
        doneFrom(old, 1)
        templates.delete(old)
        val new = benchTemplate()
        assertNotEquals(old, new)
        assertNull(read(new).lastDone)
    }

    @Test
    fun anArchivedTemplateIsKeptAndComesBack() = runTest {
        val id = benchTemplate()
        benchTemplate()
        val before = templates.all().first()
        templates.setArchived(id, true)
        assertEquals(before.map { if (it.id == id) it.copy(archived = true) else it }, templates.all().first())
        templates.setArchived(id, false)
        assertEquals(before, templates.all().first())
    }

    @Test
    fun aDuplicateHasEverythingButTheName() = runTest {
        val id = templates.create("Push A", "Long rests.", listOf(
            PlannedExercise(bench, listOf(PlannedSet(SetKind.Warmup, 10..10), target), "Slow down.", progression = false),
            PlannedExercise(incline, listOf(PlannedSet(reps = 8..12)), superset = 1),
            PlannedExercise(row, listOf(PlannedSet(reps = 10..15)), superset = 1),
        ))
        doneFrom(id, 1)
        templates.setArchived(id, true)
        val original = read(id)
        val copy = templates.duplicate(id, "Push A copy")!!
        assertEquals(original.copy(id = copy, name = "Push A copy", archived = false, lastDone = null), read(copy))
        assertEquals(original, read(id))
        assertNull(templates.duplicate(id + 99, "x"))
        assertEquals(listOf(copy, id), templates.all().first().map { it.id })
    }

    @Test
    fun deletingATemplateLeavesItsWorkoutsAndTheOtherTemplates() = runTest {
        val id = benchTemplate()
        val other = read(benchTemplate())
        val done = doneFrom(id, 1)
        val open = opened(templates.start(id, 2)!!)
        templates.delete(id)
        assertNull(templates.byId(id).first())
        assertEquals(listOf(other), templates.all().first())
        assertEquals(listOf(done, open), listOf(opened(done.id), opened(open.id)))
        assertEquals(listOf<Long?>(id, id), listOf(done.templateId, open.templateId))
        // A template_exercise id can be given again, and the new exercise would take over a set left behind.
        for (left in listOf(
            "template_exercise WHERE template_id = $id", "template_set WHERE template_exercise_id NOT IN (SELECT id FROM template_exercise)",
        )) assertEquals(0L, count(left), left)
    }

    @Test
    fun anEditedTemplateReadsBackAsItWasLeft() = runTest {
        val id = benchTemplate()
        templates.setArchived(id, true)
        val plans = listOf(PlannedExercise(sled, listOf(PlannedSet(metres = 40.0, seconds = 45, rest = 90))), PlannedExercise(bench, listOf(target), "New cue.", progression = false))
        templates.edit(id, "Push B", "Short rests.", plans)
        val t = read(id)
        assertEquals(listOf("Push B", "Short rests.", true, plans), listOf(t.name, t.note, t.archived, t.exercises.map { it.plan }))
    }

    @Test
    fun anEditOfTheOpenWorkoutsTemplateForgetsItsPlaces() = runTest {
        val id = benchTemplate()
        val other = templates.create("Other", "", listOf(PlannedExercise(bench, listOf(target))))
        val workout = templates.start(id, 1)!!
        val before = opened(workout)
        // A new name or another template's edit leaves the places as they were.
        templates.edit(id, "New name", "", read(id).exercises.map { it.plan })
        templates.edit(other, "Other", "", listOf(PlannedExercise(sled, listOf(PlannedSet(metres = 40.0)))))
        assertNotNull(templates.firstRows(workout))
        templates.edit(id, "New name", "", listOf(PlannedExercise(sled, listOf(PlannedSet(metres = 40.0))), PlannedExercise(bench, listOf(target.copy(reps = 3..5)))))
        assertNull(templates.firstRows(workout))
        assertEquals(before, opened(workout))
    }

    @Test
    fun aNewNameAndOnlyOtherSupersetNumbersKeepTheOpenWorkoutsPlaces() = runTest {
        fun pair(superset: Long) = listOf(bench, row).map { PlannedExercise(it, listOf(target), superset = superset) }
        val id = templates.create("Push A", "", pair(1))
        val workout = templates.start(id, 1)!!
        val rows = templates.firstRows(workout)
        templates.edit(id, "Push B", "", pair(2))
        assertEquals("Push B", read(id).name)
        assertNotNull(rows)
        assertEquals(rows, templates.firstRows(workout))
    }

    private fun count(rows: String) = driver.executeQuery(null, "SELECT COUNT(*) FROM $rows", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value

    @Test
    fun aWriteThatFailsHalfwayLeavesEveryTemplateAndWorkout() = runTest {
        val id = templates.create("Push A", "Long rests.", listOf(PlannedExercise(bench, List(2) { target }, "Slow down.")))
        val other = read(benchTemplate())
        val done = doneFrom(id, 1)
        val open = opened(templates.start(id, 2)!!)
        val update = TemplateUpdate(id, "Push A", emptyList(), listOf(PlannedExercise(row, List(3) { target }), PlannedExercise(bench, listOf(target))))
        suspend fun stored() = listOf(templates.all().first(), opened(done.id), opened(open.id), count("template_exercise"), count("template_set"))
        val before = stored()

        val secondSet = "INSERT ON template_set WHEN NEW.position = 1"
        val writes = listOf<Triple<String, String, suspend () -> Unit>>(
            Triple("update", secondSet) { templates.update(update) },
            Triple("edit", secondSet) { templates.edit(id, "Push B", "", update.exercises) },
            Triple("duplicate", secondSet) { templates.duplicate(id, "Push A copy") },
            Triple("delete", "DELETE ON template") { templates.delete(id) },
        )
        for ((name, event, write) in writes) {
            driver.execute(null, "CREATE TRIGGER failing BEFORE $event BEGIN SELECT RAISE(ABORT, 'failing'); END", 0)
            assertFails(name) { write() }
            driver.execute(null, "DROP TRIGGER failing", 0)
            assertEquals(before, stored(), name)
        }

        templates.update(update)
        assertEquals(update.exercises, read(id).exercises.map { it.plan })
        assertEquals(listOf(other, done, open), listOf(read(other.id), opened(done.id), opened(open.id)))
    }
}

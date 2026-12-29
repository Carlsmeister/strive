package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.data.TemplateChange.Added
import se.carlsmeister.strive.data.TemplateChange.Kinds
import se.carlsmeister.strive.data.TemplateChange.Order
import se.carlsmeister.strive.data.TemplateChange.Removed
import se.carlsmeister.strive.data.TemplateChange.Rest
import se.carlsmeister.strive.data.TemplateChange.Sets
import se.carlsmeister.strive.data.TemplateChange.Supersets
import se.carlsmeister.strive.db.StriveDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BENCH = "Bench Press BB"
private const val INCLINE = "Incline Press DB"
private const val LATERAL = "Lateral Raise DB"
private const val DIPS = "Dips"
private const val PUSHDOWN = "Pushdown Rope"
private const val SLED = "Sled Push"

class TemplateUpdateTest {
    private val driver = memoryDriver()
    private val database = StriveDatabase(driver)
    private val sessions = SqlSessions(database)
    private val templates = SqlTemplates(database)
    private val bench = exercise(BENCH)
    private val incline = exercise(INCLINE)
    private val lateral = exercise(LATERAL)
    private val dips = exercise(DIPS, "bodyweight_reps")
    private val pushdown = exercise(PUSHDOWN)
    private var clock = 0L

    private val warmup = PlannedSet(SetKind.Warmup, 10..10, rest = 120)
    private val working = PlannedSet(reps = 6..8, rir = 2..3, rest = 120)
    private val paired = PlannedSet(reps = 8..10, rest = 90)
    private val dip = PlannedSet(reps = 8..12, weight = 10.0, rest = 120)

    private fun exercise(name: String, type: String = "weight_reps"): Long {
        database.exerciseQueries.insertSeed(name, "", "chest", "", "", "", type, false, 2.5, 20.0, "strength", "", "", "", "")
        return database.exerciseQueries.all().executeAsList().first { it.name == name }.id
    }

    private suspend fun base() = templates.create("Push A", "Long rests.", listOf(
        PlannedExercise(bench, listOf(warmup, working, working, working), "Slow down.", progression = false),
        PlannedExercise(incline, List(3) { paired }, superset = 1),
        PlannedExercise(lateral, List(3) { paired }, superset = 1),
        PlannedExercise(dips, listOf(dip, dip.copy(kind = SetKind.Failure))),
    ))

    private suspend fun opened(id: Long) = sessions.workout(id).first()!!

    private suspend fun read(template: Long) = templates.byId(template).first()!!

    private suspend fun plans(template: Long) = read(template).exercises.map { it.plan }

    private fun Workout.of(exercise: Long) = exercises.first { it.exerciseId == exercise }

    private suspend fun log(set: WorkoutSet) = sessions.saveSet(set.copy(weight = set.weight ?: 50.0, reps = set.reps ?: 8, done = true))

    /** What a workout from [template] changed in it, when [act] is done in the workout and it is finished as [how] says. */
    private suspend fun changed(template: Long, how: Finish = Finish.WithoutThem, act: suspend (Workout) -> Unit): TemplateUpdate? {
        val id = templates.start(template, ++clock)!!
        act(opened(id))
        val before = opened(id)
        sessions.finish(id, how, ++clock)
        return templateUpdate(read(template), templates.firstRows(id)!!, before, opened(id), defaultRest = 120)
    }

    /** The changes of a workout from [template], a new base template when null, and the template's exercises after the update. */
    private suspend fun updated(template: Long? = null, act: suspend (Workout) -> Unit): Pair<List<TemplateChange>, List<PlannedExercise>> {
        val id = template ?: base()
        val update = changed(id, act = act)!!
        templates.update(update)
        return update.changes to plans(id)
    }

    private val shortWarmup = warmup.copy(rest = 60)

    /** A template whose warm-up rests shorter than its three working sets. */
    private suspend fun shortWarmupTemplate() =
        templates.create("Push D", "", listOf(PlannedExercise(bench, listOf(shortWarmup, working, working, working))))

    /** Adds a set to the bench and makes it a warm-up, which moves it before the first set not logged. */
    private suspend fun addWarmup(w: Workout): WorkoutSet {
        sessions.addSet(w.of(bench).id)
        val added = opened(w.id).of(bench).sets.last()
        sessions.setKind(added.id, SetKind.Warmup)
        return added
    }

    @Test
    fun weightRepsAndRirAloneAreNoChange() = runTest {
        assertNull(changed(base()) { w ->
            for (set in w.exercises.flatMap { it.sets }) log(set.copy(weight = 42.5, reps = 4, rir = 0))
        })
    }

    @Test
    fun setsNotReachedAndSkippedExercisesAreNoChange() = runTest {
        for (how in Finish.entries) assertNull(changed(base(), how) { w ->
            log(w.of(bench).sets[1])
            sessions.skip(w.of(dips).id, true)
        }, "$how")
    }

    @Test
    fun anAdditionThatWasNeverLoggedIsNoChange() = runTest {
        suspend fun add(w: Workout): Workout {
            sessions.addSet(w.of(bench).id)
            sessions.add(w.id, listOf(pushdown))
            return opened(w.id)
        }
        assertNull(changed(base()) { add(it) })
        val logged = changed(base()) { w ->
            val added = add(w)
            log(added.of(bench).sets.last())
            log(added.of(pushdown).sets.single())
        }
        assertEquals(listOf(Added(PUSHDOWN), Sets(BENCH, 4, 5)), logged?.changes)
    }

    @Test
    fun anAddedARemovedAndANewRestAreListedAndWritten() = runTest {
        val (changes, after) = updated { w ->
            sessions.add(w.id, listOf(pushdown))
            log(opened(w.id).of(pushdown).sets.single())
            sessions.removeExercise(w.of(dips).id)
            sessions.setRestAll(w.of(incline).id, 120)
        }
        assertEquals(listOf(Added(PUSHDOWN), Removed(DIPS), Rest(INCLINE, 90, 120)), changes)
        assertEquals(listOf(bench, incline, lateral, pushdown), after.map { it.exerciseId })
        assertEquals(List(3) { paired.copy(rest = 120) } to List(3) { paired }, after[1].sets to after[2].sets)
        assertEquals(PlannedExercise(pushdown, listOf(PlannedSet(reps = 8..8))), after.last())
    }

    @Test
    fun aRestEqualToTheDefaultIsNoChange() = runTest {
        val template = templates.create("Push B", "", listOf(PlannedExercise(bench, listOf(PlannedSet(reps = 6..8)))))
        assertNull(changed(template) { sessions.setRestAll(it.of(bench).id, 120) })
        assertEquals(listOf<TemplateChange>(Rest(BENCH, 120, 121)), changed(template) { sessions.setRestAll(it.of(bench).id, 121) }?.changes)
    }

    @Test
    fun aSwapIsOneRemovedAndOneAddedInItsPlace() = runTest {
        val swapped = updated { w ->
            assertTrue(sessions.swap(w.of(bench).id, pushdown))
            log(opened(w.id).of(pushdown).sets[1])
        }
        assertEquals(listOf(Added(PUSHDOWN), Removed(BENCH)), swapped.first)
        assertEquals(PlannedExercise(pushdown, listOf(warmup, working, working, working)), swapped.second.first())
        assertEquals(listOf(pushdown, incline, lateral, dips), swapped.second.map { it.exerciseId })
        assertEquals(swapped, updated { w -> sessions.swap(w.of(bench).id, pushdown) })
    }

    @Test
    fun aSetMoreOrLessAndAWarmUpForAWorkingSetAreListed() = runTest {
        val (fewer, left) = updated { sessions.deleteSet(it.of(bench).sets.last().id) }
        assertEquals(listOf<TemplateChange>(Sets(BENCH, 4, 3)), fewer)
        assertEquals(listOf(warmup, working, working), left.first().sets)

        for (logged in listOf(true, false)) {
            val (changes, after) = updated { w ->
                val set = w.of(bench).sets[1]
                if (logged) log(set)
                sessions.setKind(set.id, SetKind.Warmup)
            }
            assertEquals(listOf<TemplateChange>(Kinds(BENCH)), changes, "logged: $logged")
            assertEquals(listOf(warmup, warmup, working, working), after.first().sets, "logged: $logged")
        }

        val (dropped, drops) = updated { w ->
            sessions.addSet(w.of(bench).id)
            opened(w.id).of(bench).sets.takeLast(2).forEach { sessions.setKind(it.id, SetKind.Drop) }
        }
        assertEquals(listOf<TemplateChange>(Kinds(BENCH)), dropped)
        assertEquals(listOf(warmup, working, working, working.copy(kind = SetKind.Drop)), drops.first().sets)

        assertNull(changed(base()) { sessions.setKind(it.of(bench).sets.last().id, SetKind.Failure) })
    }

    @Test
    fun anAddedSetNeverLoggedIsLeftOutThoughAnotherWasRetyped() = runTest {
        val (changes, after) = updated(shortWarmupTemplate()) { w ->
            val sets = w.of(bench).sets
            log(sets[0])
            sessions.setKind(sets[1].id, SetKind.Warmup)
            sets.drop(1).forEach { log(it) }
            sessions.addSet(w.of(bench).id)
        }
        assertEquals(listOf<TemplateChange>(Kinds(BENCH)), changes)
        assertEquals(listOf(shortWarmup, warmup, working, working), after.single().sets)
    }

    @Test
    fun anAddedWarmUpNeverLoggedIsNoChange() = runTest {
        assertNull(changed(shortWarmupTemplate()) { w ->
            addWarmup(w)
            w.of(bench).sets.drop(1).forEach { log(it) }
        })
    }

    @Test
    fun aWorkingSetMadeAWarmUpLeavesTheOldWarmUpsRest() = runTest {
        val (changes, after) = updated(shortWarmupTemplate()) { w ->
            sessions.setKind(w.of(bench).sets[1].id, SetKind.Warmup)
            w.of(bench).sets.forEach { log(it) }
        }
        assertEquals(listOf<TemplateChange>(Kinds(BENCH)), changes)
        assertEquals(listOf(warmup, shortWarmup, working, working), after.single().sets)
    }

    @Test
    fun anAddedWarmUpThatWasLoggedIsListedThoughTheOldOneWasNot() = runTest {
        val (changes, after) = updated(shortWarmupTemplate()) { w ->
            log(addWarmup(w))
            w.of(bench).sets.drop(1).forEach { log(it) }
        }
        assertEquals(listOf<TemplateChange>(Sets(BENCH, 4, 5)), changes)
        assertEquals(listOf(warmup, shortWarmup, working, working, working), after.single().sets)
    }

    @Test
    fun aDeletedSetTakesItsOwnTargetWithIt() = runTest {
        val top = PlannedSet(reps = 4..6, rir = 1..2, rest = 180)
        val planned = listOf(warmup, top, working, working)
        for ((deleted, left) in listOf(1 to listOf(warmup, working, working), 3 to listOf(warmup, top, working))) {
            val template = templates.create("Push C", "", listOf(PlannedExercise(bench, planned)))
            val update = changed(template) { w ->
                w.of(bench).sets.forEachIndexed { i, set -> if (i == deleted) sessions.deleteSet(set.id) else log(set) }
            }!!
            assertEquals(listOf<TemplateChange>(Sets(BENCH, 4, 3)), update.changes, "deleted: $deleted")
            templates.update(update)
            assertEquals(left, plans(template).single().sets, "deleted: $deleted")
        }
    }

    @Test
    fun aDeletedSetTakesItsOwnTargetWithItThoughTheOthersGoalsAreTheSame() = runTest {
        val sled = exercise(SLED, "distance")
        val pushes = listOf(40.0, 50.0, 60.0).map { PlannedSet(metres = it) }
        val rested = listOf(120, 120, 180).map { PlannedSet(reps = 6..8, rest = it) }
        for ((exercise, planned) in listOf(sled to pushes, bench to rested)) {
            val template = templates.create("Push C", "", listOf(PlannedExercise(exercise, planned)))
            val (changes, after) = updated(template) { w ->
                val sets = w.of(exercise).sets
                sessions.deleteSet(sets.first().id)
                sets.drop(1).forEach { log(it.copy(metres = it.metres?.plus(5))) }
            }
            assertEquals(listOf<TemplateChange>(Sets(if (exercise == sled) SLED else BENCH, 3, 2)), changes)
            assertEquals(planned.drop(1), after.single().sets)
        }
    }

    @Test
    fun theSameExerciseTwiceKeepsEachOnesOwnPlan() = runTest {
        val heavy = PlannedExercise(bench, List(3) { PlannedSet(reps = 3..5, rest = 180) }, "Heavy.")
        val between = PlannedExercise(incline, List(3) { paired })
        val light = PlannedExercise(bench, List(3) { PlannedSet(reps = 10..12, rest = 60) }, "Light.")
        suspend fun template() = templates.create("Bench day", "", listOf(heavy, between, light))

        val (removed, left) = updated(template()) { w -> sessions.removeExercise(w.exercises.first().id) }
        assertEquals(listOf<TemplateChange>(Removed(BENCH)), removed)
        assertEquals(listOf(between, light), left)

        val (moved, order) = updated(template()) { w -> sessions.reorder(w.exercises.asReversed().map { it.id }) }
        assertEquals(listOf<TemplateChange>(Order), moved)
        assertEquals(listOf(light, between, heavy), order)
    }

    @Test
    fun aSwapThatWasSkippedLeavesTheTemplatesOwn() = runTest {
        suspend fun swapAndSkip(w: Workout) {
            val row = w.of(bench).id
            sessions.swap(row, pushdown)
            sessions.skip(row, true)
        }
        assertNull(changed(base()) { swapAndSkip(it) })
        val template = base()
        val planned = plans(template)
        val (changes, after) = updated(template) { w ->
            swapAndSkip(w)
            sessions.removeExercise(w.of(dips).id)
        }
        assertEquals(listOf<TemplateChange>(Removed(DIPS)), changes)
        assertEquals(planned.dropLast(1), after)
    }

    @Test
    fun anUnloggedAdditionIsNotListedBesideARemoval() = runTest {
        val (changes, after) = updated { w ->
            sessions.removeExercise(w.of(lateral).id)
            sessions.add(w.id, listOf(pushdown))
        }
        assertEquals(listOf<TemplateChange>(Removed(LATERAL)), changes)
        assertEquals(listOf(bench, incline, dips), after.map { it.exerciseId })
    }

    @Test
    fun anExerciseRemovedAndAddedAgainKeepsItsPlan() = runTest {
        val (changes, after) = updated { w ->
            sessions.removeExercise(w.of(bench).id)
            sessions.add(w.id, listOf(bench))
            log(opened(w.id).of(bench).sets.single())
        }
        assertEquals(listOf(Sets(BENCH, 4, 1), Order), changes)
        assertEquals(PlannedExercise(bench, listOf(working), "Slow down.", progression = false), after.last())
    }

    /** Three sets that aim at different reps, so a set with another one's target shows. */
    private fun ladder(exercise: Long) =
        PlannedExercise(exercise, listOf(3..5, 6..8, 9..11).map { PlannedSet(reps = it, rest = 120) }, "Slow down.", progression = false)

    private suspend fun ladders(vararg exercises: Long) = templates.create("Push E", "", exercises.map(::ladder))

    /** Adds the exercise with [sets] sets, all logged. SQLite gives their rows the ids the last rows had, when those are gone. */
    private suspend fun addLogged(w: Workout, exercise: Long, sets: Int) {
        sessions.add(w.id, listOf(exercise))
        repeat(sets - 1) { sessions.addSet(opened(w.id).of(exercise).id) }
        opened(w.id).of(exercise).sets.forEach { log(it) }
    }

    @Test
    fun anExerciseAddedAgainUnderAnothersIdKeepsItsPlan() = runTest {
        val (changes, after) = updated(ladders(bench, incline, lateral, pushdown)) { w ->
            for (gone in listOf(lateral, pushdown)) sessions.removeExercise(w.of(gone).id)
            addLogged(w, pushdown, sets = 3)
        }
        assertEquals(listOf<TemplateChange>(Removed(LATERAL)), changes)
        assertEquals(listOf(bench, incline, pushdown).map(::ladder), after)
    }

    @Test
    fun anExerciseAddedAgainUnderAnothersIdAndSkippedKeepsItsPlan() = runTest {
        val (changes, after) = updated(ladders(bench, incline, lateral, pushdown)) { w ->
            for (gone in listOf(lateral, pushdown)) sessions.removeExercise(w.of(gone).id)
            sessions.add(w.id, listOf(pushdown))
            sessions.skip(opened(w.id).of(pushdown).id, true)
        }
        assertEquals(listOf<TemplateChange>(Removed(LATERAL)), changes)
        assertEquals(listOf(bench, incline, pushdown).map(::ladder), after)
    }

    @Test
    fun anExerciseAddedAgainKeepsItsTargetsThoughAnotherTookASetsId() = runTest {
        val (changes, after) = updated(ladders(bench, pushdown)) { w ->
            sessions.removeExercise(w.of(pushdown).id)
            sessions.addSet(w.of(bench).id)
            addLogged(w, pushdown, sets = 3)
            opened(w.id).of(bench).sets.forEach { log(it) }
        }
        assertEquals(listOf<TemplateChange>(Sets(BENCH, 3, 4)), changes)
        assertEquals(ladder(pushdown), after.last())
    }

    @Test
    fun anExerciseAddedAgainAfterAnotherKeepsItsTargets() = runTest {
        val (changes, after) = updated(ladders(bench, pushdown)) { w ->
            sessions.removeExercise(w.of(pushdown).id)
            addLogged(w, dips, sets = 1)
            addLogged(w, pushdown, sets = 3)
        }
        assertEquals(listOf<TemplateChange>(Added(DIPS)), changes)
        assertEquals(ladder(pushdown), after.last())
    }

    @Test
    fun anExerciseAddedAgainWithASetMoreKeepsItsTargets() = runTest {
        val (changes, after) = updated(ladders(bench, incline, lateral, pushdown)) { w ->
            for (gone in listOf(lateral, pushdown)) sessions.removeExercise(w.of(gone).id)
            addLogged(w, pushdown, sets = 4)
        }
        assertEquals(listOf(Removed(LATERAL), Sets(PUSHDOWN, 3, 4)), changes)
        assertEquals(ladder(pushdown).let { it.copy(sets = it.sets + it.sets.last()) }, after.last())
    }

    @Test
    fun anotherRestOnASetInPlaceOfADeletedOneIsListed() = runTest {
        val template = templates.create("Push B", "", listOf(PlannedExercise(bench, List(3) { working })))
        val update = changed(template) { w ->
            sessions.deleteSet(w.of(bench).sets.first().id)
            sessions.addSet(w.of(bench).id)
            log(opened(w.id).of(bench).sets.last().copy(rest = 60))
        }
        assertEquals(listOf<TemplateChange>(Rest(BENCH, 120, 60)), update?.changes)
        assertEquals(listOf<Int?>(120, 120, 60), update?.exercises?.single()?.sets?.map { it.rest })
    }

    @Test
    fun aTemplateIsNeverLeftWithoutExercises() = runTest {
        suspend fun template() = templates.create("Push B", "", listOf(PlannedExercise(bench, listOf(working, working))))
        assertNull(changed(template()) { w ->
            val row = w.of(bench).id
            sessions.swap(row, pushdown)
            log(opened(w.id).of(pushdown).sets.first())
            sessions.skip(row, true)
        })
        assertNull(changed(template()) { sessions.removeExercise(it.of(bench).id) })
    }

    @Test
    fun everyDifferentRestIsListedOnce() = runTest {
        val (changes, after) = updated { w ->
            val sets = w.of(bench).sets
            sessions.saveSet(sets.first().copy(rest = 90))
            sessions.saveSet(sets.last().copy(rest = 180))
        }
        assertEquals(listOf<TemplateChange>(Rest(BENCH, 120, 90), Rest(BENCH, 120, 180)), changes)
        assertEquals(listOf<Int?>(90, 120, 120, 180), after.first().sets.map { it.rest })
        assertEquals(listOf<TemplateChange>(Rest(BENCH, 120, 180)), updated { sessions.setRestAll(it.of(bench).id, 180) }.first)
    }

    @Test
    fun anotherOrderAndAnotherSupersetAreListed() = runTest {
        val (moved, order) = updated { w -> sessions.reorder(listOf(dips, bench, incline, lateral).map { w.of(it).id }) }
        assertEquals(listOf<TemplateChange>(Order), moved)
        assertEquals(listOf(dips, bench, incline, lateral), order.map { it.exerciseId })

        val (joined, supersets) = updated { w -> sessions.superset(w.of(bench).id, w.of(dips).id) }
        assertTrue(Supersets in joined)
        assertEquals(listOf(bench, dips, incline, lateral), supersets.map { it.exerciseId })
        assertEquals(listOf(true, false, true), supersets.zipWithNext { a, b -> a.superset == b.superset })

        val (removed, alone) = updated { w -> sessions.removeExercise(w.of(lateral).id) }
        assertEquals(listOf<TemplateChange>(Removed(LATERAL)), removed)
        assertEquals(listOf<Long?>(null, null, null), alone.map { it.superset })
    }

    @Test
    fun anUpdateKeepsWhatTheTemplateAimsAt() = runTest {
        val template = base()
        val old = read(template)
        val update = changed(template) { w ->
            sessions.addSet(w.of(bench).id)
            sessions.addSet(w.of(dips).id)
            for (set in opened(w.id).exercises.flatMap { it.sets }) log(set.copy(weight = 42.5, reps = 4, rir = 0))
        }!!
        assertEquals(listOf<TemplateChange>(Sets(BENCH, 4, 5), Sets(DIPS, 2, 3)), update.changes)
        templates.update(update)
        val (benched, inclined, raised, dipped) = old.exercises
        val expected = listOf(
            benched.copy(plan = benched.plan.copy(sets = benched.plan.sets + working)), inclined, raised,
            dipped.copy(plan = dipped.plan.copy(sets = dipped.plan.sets + dip)),
        )
        val after = read(template)
        assertEquals(old.copy(exercises = expected, lastDone = after.lastDone), after)
    }

    @Test
    fun anUpdateOfADeletedTemplateWritesNothing() = runTest {
        val template = base()
        val update = changed(template) { sessions.removeExercise(it.of(dips).id) }!!
        templates.delete(template)
        templates.update(update)
        assertNull(templates.byId(template).first())
        val rows = driver.executeQuery(
            null, "SELECT COUNT(*) FROM template_exercise WHERE template_id = $template", { it.next(); QueryResult.Value(it.getLong(0)) }, 0,
        ).value
        assertEquals(0L, rows)
    }

    @Test
    fun aDuplicateIsItsOwn() = runTest {
        for (changesTheCopy in listOf(false, true)) {
            val original = base()
            val copy = templates.duplicate(original, "Push A copy")!!
            val (target, other) = if (changesTheCopy) copy to original else original to copy
            val untouched = read(other)
            templates.update(changed(target) { sessions.removeExercise(it.of(dips).id) }!!)
            assertEquals(3, plans(target).size)
            assertEquals(untouched, read(other))
            templates.delete(target)
            assertEquals(untouched, read(other))
        }
    }

    @Test
    fun aRepeatedWorkoutIsKnown() = runTest {
        val template = base()
        suspend fun repeated(): Long {
            val first = templates.start(template, ++clock)!!
            log(opened(first).of(bench).sets[1])
            sessions.finish(first, Finish.WithoutThem, ++clock)
            assertNotNull(templates.firstRows(first))
            return sessions.again(first, ++clock)!!
        }
        val again = repeated()
        assertNull(templates.firstRows(again))
        sessions.setStart(again, ++clock)
        assertNull(templates.start(template, ++clock))
        assertNull(templates.firstRows(again))
        sessions.discard(again)
        val started = templates.start(template, ++clock)!!
        val (exercise, set) = opened(started).exercises.first().let { it.id to it.sets.first().id }
        assertEquals(FirstRows(exercise, set), SqlTemplates(database).firstRows(started))

        // Discarded, its id goes to the next workout.
        val finished = sessions.history().first().first().id
        sessions.discard(started)
        assertEquals(started, sessions.again(finished, ++clock))
        assertNull(templates.firstRows(started))

        // One started empty has no template to ask about, whatever id it gets.
        sessions.discard(started)
        assertNull(opened(sessions.start("Workout", ++clock)).templateId)
    }
}

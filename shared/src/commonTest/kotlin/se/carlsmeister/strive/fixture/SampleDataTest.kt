package se.carlsmeister.strive.fixture

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.plan.muscles
import se.carlsmeister.strive.plan.rirGoal
import se.carlsmeister.strive.workout.Segment
import se.carlsmeister.strive.workout.WeekSum
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.summary
import se.carlsmeister.strive.workout.wallClock
import se.carlsmeister.strive.workout.weekSum
import se.carlsmeister.strive.workout.weeks
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Instant

class SampleDataTest {
    private val graph = AppGraph(memoryDriver())

    /** A test that left the clock pinned fails the next one here, in whatever order the runner takes them (Review Focus 2). */
    @BeforeTest
    fun theClockStartsReleased() = check(wallClock === Clock.System) { "a test left the clock pinned" }

    @AfterTest
    fun releaseTheClock() { wallClock = Clock.System }

    private fun Long.at() = Instant.fromEpochMilliseconds(this).toLocalDateTime(SampleData.zone)

    @Test
    fun todaysPushAIsInProgressAt2413WithOneOf14Sets() = runTest {
        val id = SampleData.load(graph)
        val w = graph.sessions.open().first()!!
        assertEquals(id to "Push A", w.id to w.name)
        assertEquals(LocalDateTime(2026, 11, 9, 17, 2), w.startedAt.at())
        assertEquals("24:13", clock((now() - w.startedAt) / 1_000))
        assertEquals(1 to 14, w.countedLogged to w.countedSets)
        assertEquals("Arch, feet planted.", w.exercises.first().pinned)
    }

    @Test
    fun theFinishedPushAOfMonday2NovemberIsLastTimesSets() = runTest {
        val today = SampleData.load(graph)
        val last = graph.sessions.history().first().single()
        assertEquals(LocalDateTime(2026, 11, 2, 17, 5) to LocalDateTime(2026, 11, 2, 18, 3), last.startedAt.at() to last.endedAt!!.at())
        assertEquals(listOf("Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown"), last.exercises.map { it.name })
        assertEquals(last.exercises[1].superset, last.exercises[2].superset)
        assertNotNull(last.exercises[1].superset)
        val bench = graph.exercises.all().first().first { it.name == "Bench Press BB" }
        val previous = graph.sessions.previous(today).first()[bench.id]!!
        assertEquals(
            listOf(Triple(40.0, 10, null), Triple(77.5, 8, 3), Triple(80.0, 8, 3), Triple(80.0, 7, 2)),
            previous.map { Triple(it.weight, it.reps, it.rir) },
        )
        assertEquals(SetKind.Warmup, previous.first().kind)
        assertEquals(listOf(SetKind.Normal, SetKind.Failure), last.exercises[3].sets.map { it.kind })
        assertEquals(SetKind.Drop, last.exercises[4].sets.last().kind)
        assertEquals(15 to 15, last.logged to last.sets) // every set logged, the warm-up included (R8)
        assertEquals("Kändes stark idag." to 7, last.note to last.rpe)
    }

    @Test
    fun lastMondaysBenchCarriesItsNote() = runTest {
        val today = SampleData.load(graph)
        val bench = graph.exercises.all().first().first { it.name == "Bench Press BB" }
        assertEquals("Kändes stark idag.", graph.sessions.previousNote(bench.id, today).first())
    }

    @Test
    fun carlsExerciseMarksReadBack() = runTest {
        SampleData.load(graph)
        val marks = graph.exercises.all().first().filter { it.mark != null }.associate { it.name to it.mark }
        assertEquals(
            mapOf(
                "Bench Press BB" to Mark.Yes, "Squat BB" to Mark.Yes, "Deadlift BB" to Mark.Yes, "Overhead Press BB" to Mark.Yes,
                "Pull Up" to Mark.Yes, "Incline Press DB" to Mark.Yes, "Lateral Raise DB" to Mark.Yes, "Romanian Deadlift DB" to Mark.Yes,
                "Seated Row Cable" to Mark.Sub, "Bulgarian Split Squat DB" to Mark.Test, "Leg Extension Machine" to Mark.No,
            ),
            marks,
        )
    }

    @Test
    fun theFinishedWeeksAddUpAsHistoryDrawsThem() = runTest {
        SampleData.load(graph)
        SampleData.history(graph)
        val finished = graph.sessions.history().first()
        assertEquals(
            listOf(
                "Push B 2026-11-07 55 12 4610.0", "Pull A 2026-11-05 57 13 6420.0", "Ben A 2026-11-03 65 14 7940.0", "Push A 2026-11-02 58 14 3916.0",
                "Push B 2026-10-31 54 12 4480.0", "Armar 2026-10-28 28 9 1930.0", "Ben A 2026-10-27 63 14 7820.0", "Push A 2026-10-26 57 14 3870.0",
            ),
            finished.map { w -> summary(w, now()).let { "${w.name} ${w.startedAt.at().date} ${it.minutes} ${it.sets} ${it.volume}" } },
        )
        assertEquals(
            listOf(45 to WeekSum(4, 22_886.0), 44 to WeekSum(4, 18_100.0)),
            weeks(finished, SampleData.zone).map { it.week to weekSum(it, Segment.Strength, WeightUnit.Kg) },
        )
    }

    @Test
    fun theTemplatesAreTheInventorys() = runTest {
        val today = SampleData.load(graph)
        SampleData.history(graph)
        graph.sessions.discard(today)
        assertEquals(
            listOf(
                listOf("Push A", 15, LocalDate(2026, 11, 2), listOf(Muscle.Chest, Muscle.Shoulders, Muscle.Triceps)),
                listOf("Pull A", 13, LocalDate(2026, 11, 5), listOf(Muscle.Back, Muscle.Biceps)),
                listOf("Ben A", 14, LocalDate(2026, 11, 3), listOf(Muscle.Quads, Muscle.Hamstrings, Muscle.Calves)),
                listOf("Push B", 12, LocalDate(2026, 11, 7), listOf(Muscle.Shoulders, Muscle.Chest, Muscle.Triceps)),
                listOf("Armar", 9, LocalDate(2026, 10, 28), listOf(Muscle.Biceps, Muscle.Triceps)),
            ),
            graph.templates.all().first().map { t -> listOf(t.name, t.exercises.sumOf { it.plan.sets.size }, t.lastDone!!.at().date, t.muscles) },
        )
    }

    @Test
    fun helkroppIsArchivedAndLastDone14September() = runTest {
        SampleData.load(graph)
        SampleData.history(graph)
        val others = graph.templates.all().first()
        val id = SampleData.helkropp(graph)
        val (helkropp, rest) = graph.templates.all().first().partition { it.id == id }
        val t = helkropp.single()
        assertEquals(listOf("Helkropp", true, LocalDate(2026, 9, 14)), listOf(t.name, t.archived, t.lastDone!!.at().date))
        assertEquals(listOf("Squat BB", "Bench Press BB", "Seated Row Cable"), t.exercises.map { it.name })
        assertEquals(others, rest)
    }

    /** The board shots add the history to an app that is already on screen. */
    @Test
    fun templatesAlreadyShownGetTheirLastDoneFromTheHistory() = runTest {
        SampleData.load(graph)
        val shown = graph.templates.all().stateIn(backgroundScope)
        SampleData.history(graph)
        // In real time: the queries run on real threads, which runTest's virtual time would not wait for.
        withContext(Dispatchers.Default) { withTimeout(5_000) { shown.first { all -> all.all { it.lastDone != null } } } }
    }

    @Test
    fun bothPushAsKeepWhatTheirTemplateAimsAt() = runTest {
        val today = SampleData.load(graph)
        val template = graph.templates.all().first().first { it.name == "Push A" }
        for (w in listOf(graph.sessions.workout(today).first()!!, graph.sessions.history().first().single())) {
            assertEquals(template.id, w.templateId)
            assertEquals("Skulderbladen ihop.", w.exercises.first().cue)
            assertEquals(template.exercises.map { it.plan.sets.map { s -> s.reps to s.rir } }, w.exercises.map { it.sets.map { s -> s.repGoal to s.rirGoal } })
        }
    }

    @Test
    fun todaysSummaryAddsUp() = runTest {
        val id = SampleData.load(graph)
        SampleData.finishToday(graph, id)
        val w = graph.sessions.workout(id).first()!!
        val s = summary(w, now())
        assertEquals(LocalDateTime(2026, 11, 9, 18, 6), w.endedAt!!.at())
        assertEquals(listOf<Any>(64L, 14, 13, 4_141.5), listOf<Any>(s.minutes, s.sets, s.rirSets, s.volume))
        assertEquals(1.75..2.25, rirGoal(w))
        assertEquals("Sov 7 h. Axeln okej." to 8, w.note to w.rpe)
    }
}

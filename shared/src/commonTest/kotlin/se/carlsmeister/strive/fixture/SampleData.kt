package se.carlsmeister.strive.fixture

import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.EXERCISE_SEED
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.SqlExercises
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.seedExercises
import se.carlsmeister.strive.workout.wallClock
import kotlin.time.Clock
import kotlin.time.Instant

/** `files/exercises.json`, read the way this platform's tests can reach it. */
internal expect suspend fun exerciseSeed(): String

/**
 * Carl's sample data (`docs/design/18-approved/inventory.md` section 5), the state every board shot loads: Monday 9 November 2026 at
 * 17:26:13, 24:13 into today's Push A, with last Monday's Push A finished behind it. [history] and [finishToday] add to it for the boards
 * that need more. Written through the app's own calls only.
 */
internal object SampleData {
    val zone = TimeZone.of("Europe/Stockholm")
    val now: Instant = LocalDateTime(2026, 11, 9, 17, 26, 13).toInstant(zone)

    /** Pins [wallClock] at [now] and writes the data; returns today's open workout's id. The caller resets [wallClock] after. */
    suspend fun load(graph: AppGraph): Long {
        wallClock = object : Clock {
            override fun now() = SampleData.now
        }
        seed(graph)
        marks(graph)
        lastMonday(graph)
        return today(graph)
    }

    private suspend fun seed(graph: AppGraph) {
        seedExercises(exerciseSeed(), EXERCISE_SEED, graph.exercises as SqlExercises, graph.settings)
        graph.exercises.setNote(graph.id("Bench Press BB"), "Arch, feet planted.")
    }

    private suspend fun marks(graph: AppGraph) {
        val marks = listOf("Bench Press BB", "Squat BB", "Deadlift BB", "Overhead Press BB", "Pull Up", "Incline Press DB", "Lateral Raise DB",
            "Romanian Deadlift DB").associateWith { Mark.Yes } +
            mapOf("Seated Row Cable" to Mark.Sub, "Bulgarian Split Squat DB" to Mark.Test, "Leg Extension Machine" to Mark.No)
        marks.forEach { (name, mark) -> graph.exercises.setMark(graph.id(name), mark) }
    }

    private suspend fun lastMonday(graph: AppGraph) {
        val id = pushA(
            graph, at(2, 17, 5),
            listOf(set(40.0, 10, kind = SetKind.Warmup), set(77.5, 8, 3), set(80.0, 8, 3), set(80.0, 7, 2)),
            listOf(set(26.0, 9, 2), set(26.0, 9, 2), set(26.0, 8, 1)),
            listOf(set(10.0, 13, 2), set(10.0, 13, 2), set(10.0, 12, 1)),
            listOf(set(10.0, 9, 2), set(10.0, 8, 0, SetKind.Failure)),
            listOf(set(30.0, 11, 2), set(30.0, 10, 1), set(20.0, 12, kind = SetKind.Drop)),
            done = true,
        )
        graph.sessions.finish(id, Finish.WithoutThem, at(2, 18, 3))
        // The note is both the workout's and Bench Press's: the focus card's Previous row reads the exercise's (#42 P2).
        val bench = graph.sessions.workout(id).first()!!.exercises.first { it.name == "Bench Press BB" }
        graph.sessions.setExerciseNote(bench.id, "Kändes stark idag.")
        graph.sessions.setNote(id, "Kändes stark idag.")
        graph.sessions.setRpe(id, 7)
    }

    private suspend fun today(graph: AppGraph): Long {
        val id = pushA(
            graph, at(9, 17, 2),
            listOf(set(40.0, 10, kind = SetKind.Warmup, done = true), set(80.0, 8, 2, done = true), set(82.5, 8), set(80.0, 7)),
            List(3) { set(26.0, 9) },
            List(3) { set(10.0, 13) },
            listOf(set(10.0, 9), set(10.0, 9, kind = SetKind.Failure)),
            listOf(set(30.0, 11), set(30.0, 11), set(20.0, 12, kind = SetKind.Drop)),
        )
        return id
    }

    /** Adds the other finished workouts of weeks 45 and 44 to what [load] wrote (inventory section 5, History). */
    suspend fun history(graph: AppGraph) {
        val pushdown = listOf(set(30.0, 11, 2), set(30.0, 10, 1), set(20.0, 12, kind = SetKind.Drop))
        suspend fun finished(name: String, startedAt: Long, endedAt: Long, vararg exercises: Pair<String, List<WorkoutSet>>) =
            graph.sessions.finish(workout(graph, name, startedAt, exercises.toList(), done = true), Finish.WithoutThem, endedAt)

        finished(
            "Push B", at(7, 11, 0), at(7, 11, 55),
            "Overhead Press BB" to sets(50.0, 8, 8, 8), "Incline Press BB" to sets(70.0, 10, 10, 9), "Fly Cable" to sets(15.0, 12, 12, 10),
            "Tricep Pushdown" to pushdown,
        )
        finished(
            "Pull A", at(5, 18, 10), at(5, 19, 7),
            "Deadlift BB" to sets(125.0, 5, 5, 5), "Lat Pulldown Cable" to sets(60.0, 10, 10, 8), "Seated Row Cable" to sets(65.0, 12, 11, 10),
            "Curl DB" to sets(16.0, 12, 12, 11, 10),
        )
        finished(
            "Ben A", at(3, 17, 30), at(3, 18, 35),
            "Squat BB" to sets(107.5, 6, 6, 6), "Romanian Deadlift DB" to sets(32.0, 10, 10, 10, 10), "Leg Press" to sets(100.0, 12, 12, 11),
            "Standing Calf Raise Machine" to sets(25.0, 13, 12, 12, 12),
        )
        finished(
            "Push B", at(31, 11, 0, month = 10), at(31, 11, 54, month = 10),
            "Overhead Press BB" to sets(50.0, 8, 8, 8), "Incline Press BB" to sets(70.0, 10, 10, 8), "Fly Cable" to sets(15.0, 10, 10, 10),
            "Tricep Pushdown" to pushdown,
        )
        finished(
            "Armar", at(28, 18, 0, month = 10), at(28, 18, 28, month = 10),
            "Curl DB" to sets(14.0, 13, 13, 12), "Hammer Curl DB" to sets(16.0, 12, 11, 10), "Tricep Pushdown" to pushdown,
        )
        finished(
            "Ben A", at(27, 17, 30, month = 10), at(27, 18, 33, month = 10),
            "Squat BB" to sets(105.0, 6, 6, 6), "Romanian Deadlift DB" to sets(32.0, 10, 10, 10, 10), "Leg Press" to sets(100.0, 12, 12, 10),
            "Standing Calf Raise Machine" to sets(25.0, 14, 12, 12, 12),
        )
        val pushA = pushA(
            graph, at(26, 17, 5, month = 10),
            listOf(set(40.0, 10, kind = SetKind.Warmup)) + sets(80.0, 8, 8, 7),
            sets(26.0, 9, 8, 8),
            sets(10.0, 12, 12, 11),
            sets(10.0, 8, 8),
            pushdown,
            done = true,
        )
        graph.sessions.finish(pushA, Finish.WithoutThem, at(26, 18, 2, month = 10))
    }

    /** Logs the rest of today's Push A, the workout [load] returned as [id], and finishes it at 18:06 as the app does. */
    suspend fun finishToday(graph: AppGraph, id: Long) {
        val s = graph.sessions
        val logged = listOf(
            listOf(set(40.0, 10), set(80.0, 8, 2), set(82.5, 8, 2), set(82.5, 7, 1)),
            listOf(set(26.0, 10, 2), set(26.0, 10, 2), set(26.0, 9, 1)),
            listOf(set(10.0, 14, 2), set(10.0, 13, 1), set(10.0, 12, 1)),
            listOf(set(10.0, 10, 2), set(10.0, 9, 0)),
            listOf(set(30.0, 12, 2), set(30.0, 11, 1), set(20.0, 12)),
        )
        val exercises = s.workout(id).first()!!.exercises
        check(exercises.map { it.sets.size } == logged.map { it.size }) { "today's sets are not the ones load wrote" }
        exercises.flatMap { it.sets }.zip(logged.flatten()) { planned, set ->
            s.saveSet(planned.copy(weight = set.weight, reps = set.reps, rir = set.rir, done = true))
        }
        s.finish(id, Finish.WithoutThem, at(9, 18, 6))
        s.setRpe(id, 8)
        s.setNote(id, "Sov 7 h. Axeln okej.")
    }

    /** Push A started at [startedAt], Incline Press DB and Lateral Raise DB as one superset; [sets] in the exercises' order. */
    private suspend fun pushA(graph: AppGraph, startedAt: Long, vararg sets: List<WorkoutSet>, done: Boolean = false): Long {
        val names = listOf("Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown")
        check(names.size == sets.size) { "Push A has ${names.size} exercises, not ${sets.size}" }
        val id = workout(graph, "Push A", startedAt, names.zip(sets), done)
        val (_, incline, lateral) = graph.sessions.workout(id).first()!!.exercises
        graph.sessions.superset(incline.id, lateral.id)
        return id
    }

    /** A workout with [exercises] and their sets in order, every set logged if [done]; rest 2:00 on the first exercise, 1:30 on the others. */
    private suspend fun workout(
        graph: AppGraph, name: String, startedAt: Long, exercises: List<Pair<String, List<WorkoutSet>>>, done: Boolean,
    ): Long {
        val s = graph.sessions
        val id = s.start(name, startedAt)
        s.add(id, exercises.map { graph.id(it.first) })
        s.workout(id).first()!!.exercises.forEachIndexed { i, e ->
            val sets = exercises[i].second
            repeat(sets.size - 1) { s.addSet(e.id) }
            val ids = s.workout(id).first()!!.exercises[i].sets.map { it.id }
            check(sets.size == ids.size) { "${e.name} has ${ids.size} sets, not ${sets.size}" }
            sets.zip(ids) { set, setId ->
                s.saveSet(set.copy(id = setId, done = done || set.done))
                if (set.kind != SetKind.Normal) s.setKind(setId, set.kind)
            }
            s.setRestAll(e.id, if (i == 0) 120 else 90)
        }
        return id
    }

    private fun sets(weight: Double, vararg reps: Int) = reps.map { set(weight, it) }

    private fun set(weight: Double, reps: Int, rir: Int? = null, kind: SetKind = SetKind.Normal, done: Boolean = false) =
        WorkoutSet(0, weight, reps, rir = rir, done = done, kind = kind)

    /** [day] [month] 2026 at [hour]:[minute] in [zone], in epoch milliseconds. */
    private fun at(day: Int, hour: Int, minute: Int, month: Int = 11) =
        LocalDateTime(2026, month, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private suspend fun AppGraph.id(name: String) = exercises.all().first().first { it.name == name }.id
}

package se.carlsmeister.strive.workout

import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RestWordsTest {
    private val xml = File("src/commonMain/composeResources/values/strings.xml").readText()

    private fun string(key: String) = Regex("""<string name="$key">(.*?)</string>""").find(xml)!!.groupValues[1]

    private fun bench(sets: List<WorkoutSet>) =
        Workout(1, "Pass", 0, null, "", null, listOf(SessionExercise(1, 1, "Bench Press BB", ExerciseType.WeightReps, 2.5, "", sets)))

    /** The notification's title and body as English reads them, with sets 1 and 2 of [of] logged. */
    private fun afterSetTwo(of: Int): String {
        val (line, args) = nextLine(nextSet(bench((1..of).map { WorkoutSet(it.toLong(), done = it <= 2) })))!!
        return string("rest_is_over") + " · " + String.format(string(line.key), *args.toTypedArray())
    }

    @Test
    fun theNotificationAfterSetTwoReadsAsTheIssueWordsIt() {
        // Four sets catch a swapped number and count.
        assertEquals("Rest is over · Bench Press BB · set 3 of 4 next", afterSetTwo(of = 4))
        assertEquals("Rest is over · Bench Press BB · set 3 of 3 next", afterSetTwo(of = 3))
    }

    @Test
    fun theEndedCardReadsAsTheBoard() = assertEquals("Rest over. Set 3 is yours.", String.format(string("rest_over_set"), 3))

    /** WO-07-menu, WO-07-replace and WO-07-custom. */
    @Test
    fun theFreeRestMenuReadsAsTheBoards() {
        assertEquals("Free rest", string("free_rest"))
        assertEquals("Replaces the rest running now", string("rest_replaces"))
        assertEquals("Start", string("rest_start"))
    }

    /** SH-08-notif-pre and SH-08-notif-denied. */
    @Test
    fun thePermissionLinesReadAsTheBoards() {
        assertEquals("Get a buzz when rest is over", string("notif_title"))
        assertEquals("Even with the phone locked. Strive only notifies you about rest.", string("notif_body"))
        assertEquals("Allow notifications", string("notif_allow"))
        assertEquals("Not now", string("not_now"))
        assertEquals("Rest alerts are off. Turn on in Settings.", string("notif_off"))
    }

    @Test
    fun aNextSetWithoutANumberIsNamedAlone() {
        val (line, args) = nextLine(nextSet(bench(listOf(WorkoutSet(1, kind = SetKind.Warmup), WorkoutSet(2)))))!!
        assertEquals("rest_next", line.key)
        assertEquals(listOf<Any>("Bench Press BB"), args)
        assertNull(nextLine(nextSet(bench(listOf(WorkoutSet(1, done = true))))))
    }

    /** What the phone is told of a rest in a workout of [sets]. */
    private fun notice(vararg sets: WorkoutSet): RestNotice {
        val w = bench(sets.toList())
        return RestNotice(Rest(0, 120), w.name, w.startedAt, nextSet(w), nextUp(w)?.let { (e, i) -> Planned(e.sets[i], e.type) })
    }

    /** WO-19-counting and WO-19-ended. */
    @Test
    fun theActivitysNextSetReadsAsTheBoards() {
        val n = notice(WorkoutSet(1, done = true), WorkoutSet(2, weight = 82.5, reps = 8, rir = 2))
        assertEquals("Bench Press BB · 82.5 × 8", n.plannedLine(swedish = false))
        assertEquals("Bench Press BB · 82,5 × 8", n.plannedLine(swedish = true))
        val (line, args) = n.overLine()!!
        assertEquals("Bench Press BB · set 2", String.format(string(line.key), *args.toTypedArray()))
        assertEquals("elapsed", string("activity_elapsed"))
        assertEquals("of 2:00", String.format(string("activity_of"), clock(120)))
    }

    @Test
    fun anActivitysNextSetWithoutValuesIsItsExerciseAlone() {
        assertEquals("Bench Press BB", notice(WorkoutSet(1)).plannedLine(swedish = false))
        assertNull(notice(WorkoutSet(1, kind = SetKind.Warmup)).overLine())
        assertNull(notice(WorkoutSet(1, done = true)).overLine())
        assertNull(notice(WorkoutSet(1, done = true)).plannedLine(swedish = false))
    }
}

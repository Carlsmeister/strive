package se.carlsmeister.strive.boards

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.SeedExercise
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.SqlExercises
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.flows.weightLabel
import se.carlsmeister.strive.workout.FakeRestAlerts
import se.carlsmeister.strive.workout.NoRestAlerts
import se.carlsmeister.strive.workout.Permission
import se.carlsmeister.strive.workout.RestAlerts
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.now
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.collapse
import strive.shared.generated.resources.custom_time
import strive.shared.generated.resources.discard_workout
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.free_rest
import strive.shared.generated.resources.exercise_details
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.exercise_settings
import strive.shared.generated.resources.rest_all
import strive.shared.generated.resources.next
import strive.shared.generated.resources.note
import strive.shared.generated.resources.remove_exercise
import strive.shared.generated.resources.rest_change
import strive.shared.generated.resources.order_skip
import strive.shared.generated.resources.plates_key
import strive.shared.generated.resources.set_type
import strive.shared.generated.resources.superset_create
import strive.shared.generated.resources.swap
import strive.shared.generated.resources.workout
import strive.shared.generated.resources.workout_options
import strive.shared.generated.resources.change_start
import strive.shared.generated.resources.rename
import strive.shared.generated.resources.session_note
import strive.shared.generated.resources.sticky_note
import strive.shared.generated.resources.clear_text
import se.carlsmeister.strive.ui.MENU_ICON
import org.jetbrains.compose.resources.StringResource
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** The workout's boards (#42), shot from Carl's sample data into [BOARD_SHOTS] for a person to set beside the boards. */
@OptIn(ExperimentalTestApi::class)
class WorkoutShotTest {
    /** The reference board: Push A at 24:13, Bench Press BB's warm-up and set 1 logged, set 2 in focus. */
    @Test
    fun wo02S2InDarkAndDarkHc() = workoutBoard("WO-02-s2", waitFor = "1 of 14 sets")

    /** WO-02-s2 with RIR 2 picked on the focus card. */
    @Test
    fun wo02RirInDarkAndDarkHc() = workoutBoard("WO-02-rir", waitFor = "1 of 14 sets") {
        val two = hasText("2") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasAnyAncestor(hasTestTag("focus"))
        onNode(two).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(two and isSelected()).fetchSemanticsNodes().isNotEmpty() }
    }

    /** WO-02-s2 scrolled under the strip, with Bench Press BB's note for today opened from its ⋯. The keyboard is the system's. */
    @Test
    fun wo02NoteInDarkAndDarkHc() = workoutBoard("WO-02-note", waitFor = "Note for today") { graph ->
        onAllNodes(hasContentDescription(getString(Res.string.exercise_options)))[0].performClick()
        waitForIdle()
        onNode(hasText(getString(Res.string.note))).performClick()
        waitForIdle()
        pastTheFocusCard(graph)
    }

    /** WO-02-s2 resting: the rest after Bench Press BB's set 1 at 1:43 of 2:00. */
    @Test
    fun wo02S3InDarkAndDarkHc() = workoutBoard("WO-02-s3", waitFor = "1:43") { graph -> restAfterSet1(graph) }

    /** Bench Press BB all logged at 31:05, its last rest at 1:52, the A/B superset next. */
    @Test
    fun wo02S4InDarkAndDarkHc() = workoutBoard("WO-02-s4", waitFor = "3 of 14 sets") { graph ->
        val bench = benchLogged(graph, at = 31 * 60 + 5)
        graph.resting.start(Rest(now() - 8_000, 120, bench.sets.last().id))
    }

    /** At 38:40, A1 in focus in the A/B superset, no rest running. */
    @Test
    fun wo02S5InDarkAndDarkHc() = workoutBoard("WO-02-s5", waitFor = "rest 1:30 after the round") { graph ->
        benchLogged(graph, at = 38 * 60 + 40)
    }

    /** Half a round: B1 logged (10 x 13 @2), A1 still next, and no rest until A1 is logged. */
    @Test
    fun wo02S5bInDarkAndDarkHc() = workoutBoard("WO-02-s5b", waitFor = "4 of 14 sets") { graph ->
        benchLogged(graph, at = 39 * 60 + 22)
        logFirst(graph, "Lateral Raise DB")
    }

    /** Round 1 and its rest over: A1 and B1 logged, A2 in focus. */
    @Test
    fun wo02S5cInDarkAndDarkHc() = workoutBoard("WO-02-s5c", waitFor = "5 of 14 sets") { graph ->
        benchLogged(graph, at = 41 * 60 + 38)
        logFirst(graph, "Incline Press DB")
        logFirst(graph, "Lateral Raise DB")
    }

    /** O-21's giant set: Tricep Pushdown joined to the A/B superset as C at 40:15, A1 and B1 logged, C1 in focus. */
    @Test
    fun wo02AbcInDarkAndDarkHc() = workoutBoard("WO-02-abc", waitFor = "5 of 14 sets") { graph ->
        benchLogged(graph, at = 40 * 60 + 15)
        val w = today(graph)
        graph.sessions.superset(w.exercises.first { it.name == "Lateral Raise DB" }.id, w.exercises.first { it.name == "Tricep Pushdown" }.id)
        logFirst(graph, "Incline Press DB")
        logFirst(graph, "Lateral Raise DB")
        val label = hasText("Tricep Pushdown", substring = true, ignoreCase = true) and hasAnyAncestor(hasTestTag("focus"))
        waitUntil(timeoutMillis = 10_000) { onAllNodes(label).fetchSemanticsNodes().isNotEmpty() }
    }

    /** At 52:40, Dips' set 1 logged (+10 x 10 @2), set 2 to failure in focus. */
    @Test
    fun wo02S9fInDarkAndDarkHc() = workoutBoard("WO-02-s9f", waitFor = "TO FAILURE") { graph ->
        logAll(graph, at = 52 * 60 + 40, "Bench Press BB", "Incline Press DB", "Lateral Raise DB")
        val dips = today(graph).exercises.first { it.name == "Tricep Dips" }
        graph.sessions.saveSet(dips.sets[0].copy(reps = 10, rir = 2, done = true))
    }

    /** At 58:20, everything logged but Tricep Pushdown's drop set, which is in focus. */
    @Test
    fun wo02S9dInDarkAndDarkHc() = workoutBoard("WO-02-s9d", waitFor = "DROP SET") { graph -> pushdownLeft(graph, at = 58 * 60 + 20, logged = 2) }

    /** At 48:55, Bench Press BB and the A/B superset logged, Tricep Dips' set 1 in focus: a bodyweight exercise's added weight. */
    @Test
    fun wo02S10bwInDarkAndDarkHc() = workoutBoard("WO-02-s10bw", waitFor = "+kg") { graph ->
        logAll(graph, at = 48 * 60 + 55, "Bench Press BB", "Incline Press DB", "Lateral Raise DB")
    }

    /** At 1:03:40, all 14 sets logged, then Plank (time) and Walking Lunge (distance) added from last time, Plank in focus. */
    @Test
    fun wo02S10tdInDarkAndDarkHc() = workoutBoard("WO-02-s10td", waitFor = "14 of 18 sets") { graph -> plankAndLungeAdded(graph) }

    /** At 1:02:10, every set logged: the count and every exercise's count turn lime, and Finish is filled. */
    @Test
    fun wo02S13InDarkAndDarkHc() = workoutBoard("WO-02-s13", waitFor = "14 of 14 sets") { graph ->
        logAll(graph, at = 62 * 60 + 10, "Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown")
    }

    /**
     * WO-02-s2 with Tricep Dips skipped: "1 of 12 sets". The overview's "Tricep Dips · Skipped" lies below the board's window, where
     * the list composes nothing, so the shot waits for the count.
     */
    @Test
    fun wo02S14InDarkAndDarkHc() = workoutBoard("WO-02-s14", waitFor = "1 of 12 sets") { graph ->
        graph.sessions.skip(today(graph).exercises.first { it.name == "Tricep Dips" }.id, true)
    }

    /** At 1:03:30, all 14 logged and Copenhagen Plank added: Carl's own exercise, time per side, never done, three empty sets. */
    @Test
    fun wo02S15InDarkAndDarkHc() = workoutBoard("WO-02-s15", waitFor = "14 of 17 sets") { graph ->
        (graph.exercises as SqlExercises).seed(listOf(
            SeedExercise("Copenhagen Plank", primaryMuscle = "core", secondaryMuscles = emptyList(), pattern = "core", equipment = "none",
                type = "time", perSide = true, category = "strength", stepsEn = "", tipsEn = "", stepsSv = "", tipsSv = ""),
        ))
        logAll(graph, at = 63 * 60 + 30, "Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown")
        graph.sessions.add(today(graph).id, listOf(exerciseId(graph, "Copenhagen Plank")), lastTime = true)
        val copenhagen = today(graph).exercises.first { it.name == "Copenhagen Plank" }
        repeat(2) { graph.sessions.addSet(copenhagen.id) }
    }

    /** WO-02-s2 as it opens from the left-open bar after the app was killed: the restore toast under the bar, not dismissed. */
    @Test
    fun wo02S16InDarkAndDarkHc() = workoutBoard("WO-02-s16", waitFor = "Restored.", dismissToast = false)

    /** WO-02-s2 at 24:20 with Bench Press BB removed through its menu: Incline Press DB in focus, the toast with Undo at the bottom. */
    @Test
    fun wo02RemovedInDarkAndDarkHc() = workoutBoard("WO-02-removed", waitFor = "Undo") { graph ->
        setClock(graph, at = 24 * 60 + 20)
        onAllNodes(hasContentDescription(getString(Res.string.exercise_options)))[0].performClick()
        waitForIdle()
        onNode(hasText(getString(Res.string.remove_exercise))).performClick()
        waitForIdle()
    }

    /** WO-02-s2 at 24:31 with Bench Press BB swapped for Chest Press Machine through its menu and the picker (F-19, EX-04). */
    @Test
    fun wo02SwapInDarkAndDarkHc() = workoutBoard("WO-02-swap", waitFor = "Swapped for") { graph ->
        setClock(graph, at = 24 * 60 + 31)
        onAllNodes(hasContentDescription(getString(Res.string.exercise_options)))[0].performClick()
        waitForIdle()
        onNode(hasText(getString(Res.string.swap))).performClick()
        val machine = hasText("Chest Press Machine") and hasClickAction()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(machine).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(machine)[0].performClick()
        // The toast names it too, and can show before the list does.
        val label = hasText("Chest Press Machine", substring = true, ignoreCase = true) and hasAnyAncestor(hasTestTag("focus"))
        waitUntil(timeoutMillis = 10_000) { onAllNodes(label).fetchSemanticsNodes().isNotEmpty() }
    }

    /** WO-02-s2 with Change start time opened from the workout's ⋯: the wheel at Push A's 17:02. */
    @Test
    fun wo08TimeInDarkAndDarkHc() = workoutBoard("WO-08-time", waitFor = "Change start time") { openWorkoutMenu(Res.string.change_start) }

    /** WO-02-s2 with the workout's ⋯ open: Rename, Workout note and Change start time, each with its glyph. */
    @Test
    fun wo08MenuInDarkAndDarkHc() = workoutBoard("WO-08-menu", waitFor = "Change start time") {
        openWorkoutMenu()
        waitUntil("the three rows' glyphs", 10_000) { onAllNodes(hasTestTag(MENU_ICON), useUnmergedTree = true).fetchSemanticsNodes().size == 3 }
    }

    /** Rename from the workout's ⋯: the prompt holding Push A, its field ringed teal with a clear glyph. */
    @Test
    fun wo08RenameInDarkAndDarkHc() = workoutBoard("WO-08-rename", waitFor = "Rename") {
        openWorkoutMenu(Res.string.rename)
        val clear = hasContentDescription(getString(Res.string.clear_text))
        waitUntil("the clear glyph", 10_000) { onAllNodes(clear).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Workout note on a workout without one: the placeholder and the caption under the field. */
    @Test
    fun wo08NoteEmptyInDarkAndDarkHc() = workoutBoard("WO-08-note-empty", waitFor = "Energy, sleep, pain…") { graph ->
        graph.sessions.setNote(today(graph).id, "")
        openWorkoutMenu(Res.string.session_note)
    }

    /** Workout note holding "Sov 7 h. Axeln okej.". */
    @Test
    fun wo08NoteInDarkAndDarkHc() = workoutBoard("WO-08-note", waitFor = "Sov 7 h. Axeln okej.") { graph ->
        graph.sessions.setNote(today(graph).id, "Sov 7 h. Axeln okej.")
        openWorkoutMenu(Res.string.session_note)
    }

    /** Sticky note from Bench Press BB's ⋯: the body names the exercise, the field holds its note. */
    @Test
    fun wo09StickyInDarkAndDarkHc() = workoutBoard("WO-09-sticky", waitFor = "Shown every time you do Bench Press BB, in every template.") {
        onAllNodes(hasContentDescription(getString(Res.string.exercise_options)))[0].performClick()
        waitForIdle()
        onNode(hasText(getString(Res.string.sticky_note))).performClick()
        waitForIdle()
    }

    /** Bench Press BB's ⋯: Note and Swap tiles; Sticky note; Rest for all sets with its chevron, Create superset, Order and skip; settings, details; Remove. */
    @Test
    fun wo09MenuInDarkAndDarkHc() = workoutBoard("WO-09-menu", waitFor = "Exercise details") { exerciseMenu("Bench Press BB") }

    /** Rest for all sets from Bench Press BB's ⋯: the back row, then 1:00 to 3:00 with 2:00, Bench's rest, checked. */
    @Test
    fun wo09RestInDarkAndDarkHc() = workoutBoard("WO-09-rest", waitFor = "3:00") {
        exerciseMenu("Bench Press BB")
        onNode(hasText(getString(Res.string.rest_all))).performClick()
        waitUntil("2:00 checked", 10_000) { onAllNodes(hasText("2:00") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Incline Press DB's ⋯ over WO-02-s5, in superset A: Remove from superset instead of Create superset. The superset moves first, so it sits under the focus card as drawn. */
    @Test
    fun wo09SupersetInDarkAndDarkHc() = workoutBoard("WO-09-superset", waitFor = "Remove from superset") { graph ->
        benchLogged(graph, at = 38 * 60 + 40)
        moveFirst(graph, "Incline Press DB", "Lateral Raise DB")
        exerciseMenu("Incline Press DB")
    }

    /** Plank's ⋯ over WO-02-s10td, Plank resting 1:00 as this board draws it: a time exercise has no Exercise settings row. Plank moves first, so it sits under the focus card as drawn. */
    @Test
    fun wo09NoweightInDarkAndDarkHc() = workoutBoard("WO-09-noweight", waitFor = "Exercise details") { graph ->
        plankAndLungeAdded(graph)
        graph.sessions.setRestAll(today(graph).exercises.first { it.name == "Plank" }.id, 60)
        moveFirst(graph, "Plank")
        exerciseMenu("Plank")
    }

    /** Create superset from Bench Press BB's ⋯ over WO-02-s2: the line, the four other exercises left-aligned in a list, a ghost Cancel. */
    @Test
    fun wo10InDarkAndDarkHc() = workoutBoard("WO-10", waitFor = "The one you pick moves next to Bench Press BB.") {
        exerciseMenu("Bench Press BB")
        onNode(hasText(getString(Res.string.superset_create))).performClick()
        waitForIdle()
    }

    /** WO-01-picked with Bench Press BB's ⋯ open: the workout holds no other exercise, so the menu has no Create superset row. */
    @Test
    fun wo10OneInDarkAndDarkHc() = emptyWorkoutBoard("WO-10-one", "Exercise details", at = 31) { graph ->
        graph.sessions.add(today(graph).id, listOf(exerciseId(graph, "Bench Press BB")), lastTime = true)
        exerciseMenu("Bench Press BB")
        assertTrue(onAllNodes(hasText(getString(Res.string.superset_create))).fetchSemanticsNodes().isEmpty())
    }

    /** Order and skip from Bench Press BB's ⋯ over WO-02-s2: four rows, the superset Incline + Lateral as one with its edge and line. */
    @Test
    fun wo11InDarkAndDarkHc() = workoutBoard("WO-11", waitFor = "Superset · moves as one") { openOrderAndSkip() }

    /** The same with Tricep Dips skipped: its name grey, its button Include, and the footnote under the list. */
    @Test
    fun wo11SkipInDarkAndDarkHc() =
        workoutBoard("WO-11-skip", waitFor = "Skipped exercises stay in the log; sets not logged are dropped at Finish.") { graph ->
            graph.sessions.skip(today(graph).exercises.first { it.name == "Tricep Dips" }.id, true)
            openOrderAndSkip()
        }

    /** Exercise details from Bench Press BB's ⋯: EX-05 in a full sheet over WO-02-s2, its name in the head with Done. */
    @Test
    fun ex05SheetInDarkAndDarkHc() = workoutBoard("EX-05-sheet", waitFor = "No illustration yet.") {
        exerciseMenu("Bench Press BB")
        onNode(hasText(getString(Res.string.exercise_details))).performClick()
        waitForIdle()
    }

    /** Exercise settings from Bench Press BB's ⋯ over WO-02-s2: Step 2.5 kg and Bar Olympic 20 kg pull-downs, Unit on kg. */
    @Test
    fun wo12BbInDarkAndDarkHc() = workoutBoard("WO-12-bb", waitFor = "Saved for Bench Press BB in every workout and template.") {
        exerciseSettings("Bench Press BB")
    }

    /** Armar at 6:40 with only Curl DB, in lb with a 5 lb step and no bar: the Bar row reads None 0 lb (#92), Unit on lb. */
    @Test
    fun wo12DbInDarkAndDarkHc() = emptyWorkoutBoard("WO-12-db", "Saved for Curl DB in every workout and template.", at = 6 * 60 + 40) { graph ->
        val curl = exerciseId(graph, "Curl DB")
        graph.exercises.setSettings(curl, step = 5.0, bar = null, unit = WeightUnit.Lb)
        // Last time's sets, 25 × 12 @2 with 1:30 rest, from an arms day two days back (P14).
        val day = 86_400_000L
        val past = graph.sessions.start("Armar", now() - 2 * day)
        graph.sessions.add(past, listOf(curl))
        repeat(2) { graph.sessions.addSet(graph.sessions.workout(past).first()!!.exercises.single().id) }
        graph.sessions.workout(past).first()!!.exercises.single().sets.forEach {
            graph.sessions.saveSet(it.copy(weight = 25.0, reps = 12, rir = 2, rest = 90, done = true))
        }
        graph.sessions.finish(past, Finish.WithoutThem, now() - 2 * day + 30 * 60_000L)
        graph.sessions.rename(today(graph).id, "Armar")
        graph.sessions.add(today(graph).id, listOf(curl), lastTime = true)
        exerciseSettings("Curl DB")
    }

    /** A new empty workout at 0:12, Push A discarded: the quick picks are the exercises marked Yes. */
    @Test
    fun wo01MarksInDarkAndDarkHc() = emptyWorkoutBoard("WO-01-marks", "What are you training today?", at = 12)

    /** The same with no marks, so the quick picks are the exercises done most recently, from a pull day two days back. */
    @Test
    fun wo01RecentInDarkAndDarkHc() = emptyWorkoutBoard("WO-01-recent", "Recently done", at = 12) { graph ->
        unmarkAll(graph)
        val day = 86_400_000L
        val pull = graph.sessions.start("Pull", now() - 2 * day)
        val names = listOf("Curl DB", "Hammer Curl DB", "Tricep Pushdown", "Deadlift BB", "Lat Pulldown Cable", "Seated Row Cable")
        graph.sessions.add(pull, names.map { exerciseId(graph, it) })
        graph.sessions.workout(pull).first()!!.exercises.flatMap { it.sets }.forEach { graph.sessions.saveSet(it.copy(weight = 20.0, reps = 10, done = true)) }
        graph.sessions.finish(pull, Finish.WithoutThem, now() - 2 * day + 60 * 60_000L)
        // Last Monday's exercises are "Recently done" too, until the pull day is read.
        waitUntil("the pull day's picks", 10_000) { onAllNodes(hasText("Hammer Curl DB")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** No marks and no history: the card alone, no quick picks. */
    @Test
    fun wo01NoneInDarkAndDarkHc() = emptyWorkoutBoard("WO-01-none", "What are you training today?", at = 12) { graph -> noPicks(graph) }

    /** Bench Press BB from its quick pick at 0:31, with last time's sets (P14): the warm-up in focus. */
    @Test
    fun wo01PickedInDarkAndDarkHc() = emptyWorkoutBoard("WO-01-picked", "Log warm-up", at = 31) { graph ->
        graph.sessions.add(today(graph).id, listOf(exerciseId(graph, "Bench Press BB")), lastTime = true)
    }

    /** WO-01-picked at 31:40 with every set logged, and Finish filled. */
    @Test
    fun wo01LoggedInDarkAndDarkHc() = emptyWorkoutBoard("WO-01-logged", "3 of 3 sets", at = 31 * 60 + 40) { graph ->
        graph.sessions.add(today(graph).id, listOf(exerciseId(graph, "Bench Press BB")), lastTime = true)
        logAll(graph, at = 31 * 60 + 40, "Bench Press BB")
    }

    /** WO-02-s2 scrolled past the focus card: the bar on glass with the progress line, and the strip under it. */
    @Test
    fun wo03StripInDarkAndDarkHc() = workoutBoard("WO-03-strip", waitFor = "24:13 · 1/14 sets") { graph -> pastTheFocusCard(graph) }

    /** WO-03-strip with the rest after Bench Press BB's set 1 at 1:43 of 2:00. */
    @Test
    fun wo03RestInDarkAndDarkHc() = workoutBoard("WO-03-rest", waitFor = "1:43") { graph ->
        restAfterSet1(graph)
        pastTheFocusCard(graph)
    }

    /** WO-02-s2 scrolled to the list's end, the strip on top. */
    @Test
    fun wo03EndInDarkAndDarkHc() = workoutBoard("WO-03-end", waitFor = "Discard workout") {
        onNode(hasScrollToIndexAction()).performScrollToKey("end")
        waitForIdle()
    }

    /** WO-02-s2 with the dock open on Bench Press BB's set 2, as a tap on its row opens it. */
    @Test
    fun wo04NewInDarkAndDarkHc() = workoutBoard("WO-04-new", waitFor = "Bench Press BB · Set 2") { benchDock(row = 3) }

    /**
     * The dock on set 2 of an exercise in lb with a 5 lb step and no bar (#58). The board draws Curl DB with Bench Press BB's rows, so
     * Curl DB takes Bench Press BB's place and sets, its set 2 at 25 × 12 and its rest 1:30. Its focus card's "up 5 lb" and
     * "Previous 20 × 12 @2" come from an arm day two days back, and it carries Bench Press BB's pinned note and last time's note.
     */
    @Test
    fun wo04LbInDarkAndDarkHc() = workoutBoard("WO-04-lb", waitFor = "Curl DB · Set 2") { graph ->
        val curl = exerciseId(graph, "Curl DB")
        graph.exercises.setNote(curl, "Arch, feet planted.")
        val day = 86_400_000L
        val arms = graph.sessions.start("Arms", now() - 2 * day)
        graph.sessions.add(arms, listOf(curl))
        val last = graph.sessions.workout(arms).first()!!.exercises.single()
        repeat(2) { graph.sessions.addSet(last.id) }
        graph.sessions.workout(arms).first()!!.exercises.single().sets.forEach {
            graph.sessions.saveSet(it.copy(weight = 20.0, reps = 12, rir = 2, done = true))
        }
        graph.sessions.setExerciseNote(last.id, "Kändes stark idag.")
        graph.sessions.finish(arms, Finish.WithoutThem, now() - 2 * day + 45 * 60_000L)
        val e = today(graph).exercises.first { it.name == "Bench Press BB" }
        graph.sessions.swap(e.id, curl)
        // In lb only after the swap: a swap across units is refused once a set is logged (#92).
        graph.exercises.setSettings(curl, step = 5.0, bar = null, unit = WeightUnit.Lb)
        // The set first: saving the copy read before would write its old rest back over the new one.
        graph.sessions.saveSet(e.sets[2].copy(weight = 25.0, reps = 12))
        graph.sessions.setRestAll(e.id, 90)
        // The rest is the last write; the dock would open on whatever the list has by then.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("rest 1:30 after", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        dock("Curl DB", row = 3, weightLabel("lb", "5"))
    }

    /**
     * The dock on a heavy bar (#48): Deadlift BB, bar 20, added and moved first, as the board's focus card has it next. Its sets 1 and
     * 2 logged at 220 × 3, set 3 at 222.5 × 3 with the default rest, the dock's 2:00 (the card's "rest 3:00 after" is "last set" on an
     * exercise's last set, deviations-48); "up 2.5 kg" and "Previous 220 × 3 @2" come from a pull day two days back. The dock covers
     * the list, which the board draws as WO-02-s2's.
     */
    @Test
    fun wo04HeavyInDarkAndDarkHc() = workoutBoard("WO-04-heavy", waitFor = "Deadlift BB · Set 3") { graph ->
        val deadlift = exerciseId(graph, "Deadlift BB")
        graph.exercises.setSettings(deadlift, step = 2.5, bar = 20.0, unit = WeightUnit.Kg)
        val day = 86_400_000L
        val pull = graph.sessions.start("Pull", now() - 2 * day)
        graph.sessions.add(pull, listOf(deadlift))
        val last = graph.sessions.workout(pull).first()!!.exercises.single()
        repeat(2) { graph.sessions.addSet(last.id) }
        graph.sessions.workout(pull).first()!!.exercises.single().sets.forEach {
            graph.sessions.saveSet(it.copy(weight = 220.0, reps = 3, rir = 2, done = true))
        }
        graph.sessions.finish(pull, Finish.WithoutThem, now() - 2 * day + 45 * 60_000L)
        graph.sessions.add(today(graph).id, listOf(deadlift))
        val added = today(graph).exercises.first { it.exerciseId == deadlift }
        repeat(2) { graph.sessions.addSet(added.id) }
        today(graph).exercises.first { it.id == added.id }.sets.forEachIndexed { i, s ->
            graph.sessions.saveSet(s.copy(weight = if (i < 2) 220.0 else 222.5, reps = 3, rir = if (i < 2) 2 else null, done = i < 2))
        }
        moveFirst(graph, "Deadlift BB")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("set Deadlift BB 3")).fetchSemanticsNodes().isNotEmpty() }
        dock("Deadlift BB", row = 3, weightLabel("kg"))
    }

    /** The dock on the logged set 1. */
    @Test
    fun wo04LoggedInDarkAndDarkHc() = workoutBoard("WO-04-logged", waitFor = "Save change") { benchDock(row = 2) }

    /** The dock opened from the rest line after set 2: the rest field focused with the keypad, and Save. */
    @Test
    fun wo04RestInDarkAndDarkHc() = workoutBoard("WO-04-rest", waitFor = "Rest after set 2") { graph ->
        // The Plan note puts the line's middle below the board's window. Scrolled to, it lies under the strip, so its own action presses it.
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToKey("r${today(graph).exercises.first { it.name == "Bench Press BB" }.sets[2].id}")
        waitForIdle()
        onAllNodes(hasContentDescription(getString(Res.string.rest_change, "2")))[0].performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        list.performScrollToIndex(0)
        waitForIdle()
    }

    /** The dock on set 2 with 4+ tapped and 6 chosen: the 4 to 10 row open under the segments, the segment reading 6. */
    @Test
    fun wo04Rir4InDarkAndDarkHc() = workoutBoard("WO-04-rir4", waitFor = "Bench Press BB · Set 2") {
        benchDock(row = 3)
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        onAllNodes(hasText("4+") and tab).let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        waitForIdle()
        onNode(hasText("6") and tab).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("6") and tab and isSelected()).fetchSemanticsNodes().size == 2 }
    }

    /** The keypad on the weight, 8 then 5 typed. */
    @Test
    fun wo05WeightInDarkAndDarkHc() = workoutBoard("WO-05-weight", waitFor = "85") { benchKeypad(nexts = 0) }

    /** WO-05-weight with Plates tapped (#48): 85 seeds 25 + 5 + 2.5, ⌫ takes the 2.5 off and 1.25 goes on, so the weight reads 82.5. */
    @Test
    fun wo05PlatesInDarkAndDarkHc() = workoutBoard("WO-05-plates", waitFor = "123") {
        benchKeypad(nexts = 0)
        onNode(hasText(getString(Res.string.plates_key)) and hasClickAction()).performClick()
        waitForIdle()
        onNode(hasTestTag("key-⌫")).performClick()
        waitForIdle()
        onNode(hasTestTag("key-1.25")).performClick()
        waitForIdle()
    }

    /** The keypad on the reps, fresh: 85 typed into the weight, then Next. */
    @Test
    fun wo05RepsInDarkAndDarkHc() = workoutBoard("WO-05-reps", waitFor = "Next") { benchKeypad(nexts = 1) }

    /** The keypad on the rest, where the button reads Log ›. */
    @Test
    fun wo05RestInDarkAndDarkHc() = workoutBoard("WO-05-rest", waitFor = "Log ›") { benchKeypad(nexts = 2) }

    /** At 40:06, round 1 just logged: its rest at 1:30 with the ring full, A2 in focus. */
    @Test
    fun wo06RoundInDarkAndDarkHc() = workoutBoard("WO-06-round", waitFor = "5 of 14 sets") { graph ->
        benchLogged(graph, at = 40 * 60 + 6)
        logFirst(graph, "Incline Press DB")
        logFirst(graph, "Lateral Raise DB")
        // Half a second in, the card stands in its place and still reads 1:30; one started now would rise into the shot.
        graph.resting.start(Rest(now() - 500, 90, today(graph).exercises.first { it.name == "Lateral Raise DB" }.sets[0].id))
        // On the card itself: the focus card reads 1:30 too.
        val time = hasText("1:30") and hasAnyAncestor(hasTestTag("rest-card"))
        waitUntil("the rest card at 1:30", 10_000) { onAllNodes(time).fetchSemanticsNodes().isNotEmpty() }
    }

    /** WO-02-s2 with a free rest of 2:00 two seconds in. */
    @Test
    fun wo06FreeInDarkAndDarkHc() = workoutBoard("WO-06-free", waitFor = "Free rest") { graph -> graph.resting.start(Rest(now() - 2_000, 120)) }

    /** At 28:38, the rest after Bench Press BB's set 2 at 0:03: ring and digits teal, the ring a sliver. */
    @Test
    fun wo06LastInDarkAndDarkHc() = workoutBoard("WO-06-last", waitFor = "0:03") { graph -> restAfterSet2(graph, at = 28 * 60 + 38, ago = 117) }

    /** Three seconds later the rest is over: ring, digits and edge lime, held for as long as the shots take. */
    @Test
    fun wo06EndedInDarkAndDarkHc() = workoutBoard("WO-06-ended", waitFor = "Rest over. Set 3 is yours.") { graph ->
        graph.resting.visible = true // one that ends out of sight is not shown
        graph.resting.holdMillis = Long.MAX_VALUE
        restAfterSet2(graph, at = 28 * 60 + 41, ago = 120)
    }

    /** WO-02-s2 with the title bar's timer tapped: Free rest, its four times and Custom time…. */
    @Test
    fun wo07MenuInDarkAndDarkHc() = workoutBoard("WO-07-menu", waitFor = "Custom time…") { freeRestMenu() }

    /** The same over WO-02-s3: the menu says it replaces the rest running now. */
    @Test
    fun wo07ReplaceInDarkAndDarkHc() = workoutBoard("WO-07-replace", waitFor = "Replaces the rest running now") { graph ->
        restAfterSet1(graph)
        freeRestMenu()
    }

    /** Custom time… from the menu with 1:30 typed: the hint under the field, Cancel and a filled Start. */
    @Test
    fun wo07CustomInDarkAndDarkHc() = workoutBoard("WO-07-custom", waitFor = "Minutes and seconds, such as 1:30") {
        freeRestMenu()
        onNode(hasText(getString(Res.string.custom_time))).performClick()
        waitUntil("the time's field", 10_000) { onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction()).onLast().performTextReplacement("1:30")
        waitForIdle()
    }

    /** WO-02-s3 on a phone that has not been asked: Strive's own line why, before the system's dialog. */
    @Test
    fun sh08NotifPreInDarkAndDarkHc() =
        workoutBoard("SH-08-notif-pre", waitFor = "Get a buzz when rest is over", alerts = FakeRestAlerts(Permission.NotAsked)) { graph -> restAfterSet1(graph) }

    /** WO-02-s3 with notifications off: the line over the rest card, with the way to Settings. */
    @Test
    fun sh08NotifDeniedInDarkAndDarkHc() =
        workoutBoard("SH-08-notif-denied", waitFor = "Rest alerts are off. Turn on in Settings.", alerts = FakeRestAlerts(Permission.Denied)) { graph -> restAfterSet1(graph) }

    /** WO-03-strip's page with Bench Press BB's set 3 swiped open past 88 pt: it rests open on Delete. */
    @Test
    fun wo14RevealedInDarkAndDarkHc() = workoutBoard("WO-14-revealed", waitFor = "Delete") { graph ->
        pastTheFocusCard(graph)
        onNode(hasTestTag("set Bench Press BB 4")).performTouchInput { swipeLeft(startX = centerX, endX = centerX - 400f) }
    }

    /** The same set dragged past half and held there: the finger stays down, so the red fills the row and the set is not deleted yet. */
    @Test
    fun wo14FullInDarkAndDarkHc() = workoutBoard("WO-14-full", waitFor = "Delete") { graph ->
        pastTheFocusCard(graph)
        onNode(hasTestTag("set Bench Press BB 4")).performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.3f, 0f))
            moveBy(Offset(-width.toFloat(), 0f))
        }
    }

    /** WO-03-strip's page with a set 4 added under set 3, a copy of it, as "+ Add set" adds one. */
    @Test
    fun wo13AddedInDarkAndDarkHc() = workoutBoard("WO-13-added", waitFor = "Add set (2:00)") { graph -> benchSet4(graph) }

    /** The same page with set 4's badge menu open. */
    @Test
    fun wo13MenuInDarkAndDarkHc() = workoutBoard("WO-13-menu", waitFor = "To failure") { graph ->
        benchSet4(graph)
        setMenu("4")
    }

    /** Set 4 made a warm-up: it moves up to be next, above set 2, and the focus card shows it. */
    @Test
    fun wo13MovedInDarkAndDarkHc() = workoutBoard("WO-13-moved", waitFor = "Log warm-up") { graph ->
        val bench = today(graph).exercises.first { it.name == "Bench Press BB" }
        graph.sessions.addSet(bench.id)
        graph.sessions.setKind(today(graph).exercises.first { it.id == bench.id }.sets.last().id, SetKind.Warmup)
    }

    /** The reference board with the warm-up's W badge menu open (#48), Warm-up ticked. */
    @Test
    fun wo13WarmupInDarkAndDarkHc() = workoutBoard("WO-13-warmup", waitFor = "Working set") { setMenu("W") }

    /** The reference board with logged set 1's badge menu open: the caption says the set stays where it is. */
    @Test
    fun wo13LoggedInDarkAndDarkHc() = workoutBoard("WO-13-logged", waitFor = "The set stays where it is.") { setMenu("1") }

    /** WO-02-s9d with Tricep Pushdown moved first, then Finish: the one set left reads in the singular (#58). */
    @Test
    fun wo15OneInDarkAndDarkHc() = workoutBoard("WO-15-one", waitFor = "Log it as it is and save") { graph ->
        pushdownLeft(graph, at = 58 * 60 + 20, logged = 2)
        moveFirst(graph, "Tricep Pushdown")
        tapFinish()
    }

    /** At 56:10, Tricep Pushdown moved first, its set 2 in focus and its drop set after it: two left, then Finish. */
    @Test
    fun wo15SeveralInDarkAndDarkHc() = workoutBoard("WO-15-several", waitFor = "Log them as they are and save") { graph ->
        pushdownLeft(graph, at = 56 * 60 + 10, logged = 1)
        moveFirst(graph, "Tricep Pushdown")
        tapFinish()
    }

    /** WO-02-s2 with the list's Discard workout tapped, the list back at its top: both of the alert's buttons unfilled. */
    @Test
    fun wo16DiscardInDarkAndDarkHc() = workoutBoard("WO-16-discard", waitFor = "Discard the workout?") {
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToKey("end")
        waitForIdle()
        onAllNodes(hasText(getString(Res.string.discard_workout)) and hasClickAction())[0].performClick()
        waitForIdle()
        list.performScrollToIndex(0)
        waitForIdle()
    }

    /** WO-01-none with Finish tapped: a workout with no sets asks the same. */
    @Test
    fun wo16EmptyInDarkAndDarkHc() = emptyWorkoutBoard("WO-16-empty", "Discard the workout?", at = 12) { graph ->
        noPicks(graph)
        tapFinish()
    }
}

/** Everything logged up to Tricep Pushdown, then its first [logged] sets, the workout's clock at [at] seconds (WO-02-s9d, WO-15). */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.pushdownLeft(graph: AppGraph, at: Int, logged: Int) {
    logAll(graph, at = at, "Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips")
    val pushdown = today(graph).exercises.first { it.name == "Tricep Pushdown" }
    listOf(12 to 2, 11 to 1).take(logged).forEachIndexed { i, (reps, rir) -> graph.sessions.saveSet(pushdown.sets[i].copy(reps = reps, rir = rir, done = true)) }
}

/**
 * The named exercises moved to the top, as Order and skip would. The WO-15 and WO-09-superset and -noweight boards put the done
 * exercises' `.ov` above the focus card without `flex: none`, so it renders as nothing and the next exercise's header sits straight
 * under the focus card. The rendered board is the spec; the overview card, which the app keeps in list order, now follows. Waits for
 * the first one's header to stand above the row of the exercise it passed.
 */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.moveFirst(graph: AppGraph, vararg names: String) {
    val (moved, rest) = today(graph).exercises.partition { it.name in names }
    graph.sessions.reorder((moved + rest).map { it.id })
    val header = hasContentDescription(getString(Res.string.collapse, moved.first().name))
    val passed = hasText(rest.first().name) and hasClickAction()
    waitUntil("${moved.first().name} on top", 10_000) {
        val top = onAllNodes(header).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
        top != null && onAllNodes(passed).fetchSemanticsNodes().none { it.positionInRoot.y < top }
    }
}

/** No marks and no history, so the empty workout shows the card alone (WO-01-none). */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.noPicks(graph: AppGraph) {
    unmarkAll(graph)
    graph.sessions.history().first().forEach { graph.sessions.discard(it.id) }
    // The card's question shows before and after, so the first mode waits for the picks to go.
    waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Quick picks")).fetchSemanticsNodes().isEmpty() }
}

/** Taps Finish in the workout's bar. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tapFinish() {
    onNode(hasText(getString(Res.string.finish)) and hasClickAction()).performClick()
    waitForIdle()
}

/** WO-02-s10td: at 1:03:40, all 14 sets logged, then Plank (time) and Walking Lunge (distance) added from last time. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.plankAndLungeAdded(graph: AppGraph) {
    val names = listOf("Plank", "Walking Lunge")
    // Last time's sets, which an added exercise takes (P14), come from a finished workout of their own four days back.
    val day = 86_400_000L
    val core = graph.sessions.start("Core", now() - 4 * day)
    graph.sessions.add(core, names.map { exerciseId(graph, it) })
    for (e in graph.sessions.workout(core).first()!!.exercises) {
        graph.sessions.addSet(e.id)
        graph.sessions.workout(core).first()!!.exercises.first { it.id == e.id }.sets.forEach {
            graph.sessions.saveSet(if (e.name == "Plank") it.copy(seconds = 45, done = true) else it.copy(metres = 20.0, done = true))
        }
    }
    graph.sessions.finish(core, Finish.WithoutThem, now() - 4 * day + 30 * 60_000L)
    logAll(graph, at = 63 * 60 + 40, "Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown")
    graph.sessions.add(today(graph).id, names.map { exerciseId(graph, it) }, lastTime = true)
}

/** Bench Press BB's ⋯ → Order and skip. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openOrderAndSkip() {
    exerciseMenu("Bench Press BB")
    onNode(hasText(getString(Res.string.order_skip))).performClick()
    waitForIdle()
}

/** Opens [name]'s ⋯, the one level with its fold button, and waits for the menu's Exercise details row. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.exerciseMenu(name: String) {
    val fold = hasContentDescription(getString(Res.string.collapse, name))
    waitUntil("$name's header", 10_000) { onAllNodes(fold).fetchSemanticsNodes().isNotEmpty() }
    val row = onNode(fold).fetchSemanticsNode().boundsInRoot.center.y
    val pills = onAllNodes(hasContentDescription(getString(Res.string.exercise_options)))
    val i = pills.fetchSemanticsNodes().withIndex().minBy { abs(it.value.boundsInRoot.center.y - row) }.index
    pills[i].performClick()
    val details = getString(Res.string.exercise_details)
    waitUntil("the menu's $details", 10_000) { onAllNodes(hasText(details)).fetchSemanticsNodes().isNotEmpty() }
}

/** [name]'s ⋯ → Exercise settings. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.exerciseSettings(name: String) {
    exerciseMenu(name)
    onNode(hasText(getString(Res.string.exercise_settings))).performClick()
    waitForIdle()
}

/** Adds Bench Press BB's set 4, a copy of set 3, and scrolls to WO-03-strip's page. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.benchSet4(graph: AppGraph) {
    graph.sessions.addSet(today(graph).exercises.first { it.name == "Bench Press BB" }.id)
    pastTheFocusCard(graph)
    val badge = getString(Res.string.set_type, "4")
    waitUntil(timeoutMillis = 10_000) { onAllNodes(hasContentDescription(badge)).fetchSemanticsNodes().isNotEmpty() }
}

/** Opens the set type menu from the badge of Bench Press BB's set [badge]. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.setMenu(badge: String) {
    onNode(hasContentDescription(getString(Res.string.set_type, badge))).performClick()
    waitForIdle()
}

/**
 * Opens the dock on Bench Press BB's [row] (the warm-up is row 1) through the row's own action: a click at the row's centre lands on its
 * weight cell, which opens the keypad instead.
 */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.benchDock(row: Int) = dock("Bench Press BB", row, weightLabel("kg"))

/** Opens the dock on [exercise]'s [row] through the row's own action, and waits for its weight field, labelled [weight]. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.dock(exercise: String, row: Int, weight: String) {
    onNode(hasTestTag("set $exercise $row")).performSemanticsAction(SemanticsActions.OnClick)
    waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(weight)).fetchSemanticsNodes().isNotEmpty() }
}

/** The dock on set 2 with its weight typed as 8, 5 on the keypad, then Next tapped [nexts] times. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.benchKeypad(nexts: Int) {
    benchDock(row = 3)
    onNode(hasContentDescription(weightLabel("kg"))).performClick()
    waitForIdle()
    "85".forEach { onNode(hasTestTag("key-$it")).performClick(); waitForIdle() }
    repeat(nexts) { onNode(hasText(getString(Res.string.next)) and hasClickAction()).performClick(); waitForIdle() }
}

/**
 * Scrolls Bench Press BB's header to where WO-02-note and WO-03-strip draw it: the board's `.body` starts 72 pt under the bar, past the
 * strip, and 50 pt back from the header's item puts the name there, measured. The card's foot left under the bar is the strip's to cover.
 */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.pastTheFocusCard(graph: AppGraph) {
    val bench = today(graph).exercises.first { it.name == "Bench Press BB" }
    onNode(hasScrollToIndexAction()).performScrollToKey("h${bench.id}")
    onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -50f * 3) }
    waitForIdle()
}

/** Opens the workout's ⋯ and, given a [row], taps it. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openWorkoutMenu(row: StringResource? = null) {
    onAllNodes(hasContentDescription(getString(Res.string.workout_options)))[0].performClick()
    waitForIdle()
    if (row != null) { onNode(hasText(getString(row))).performClick(); waitForIdle() }
}

internal suspend fun exerciseId(graph: AppGraph, name: String) = graph.exercises.all().first().first { it.name == name }.id

/**
 * Puts the workout's clock at [at] seconds and waits for the screen to show it, in the header or the scrolled bar. The screen reads the
 * whole workout in one query, off the main thread where waitForIdle does not wait, so every write before this one then shows too.
 */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.setClock(graph: AppGraph, at: Int) {
    graph.sessions.setStart(today(graph).id, now() - at * 1_000L)
    val time = clock(at.toLong())
    waitUntil("the clock at $time", 10_000) { onAllNodes(hasText(time, substring = true)).fetchSemanticsNodes().isNotEmpty() }
}

/** Logs every set of the [names] exercises as it stands and puts the workout's clock at [at] seconds. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.logAll(graph: AppGraph, at: Int, vararg names: String) {
    today(graph).exercises.filter { it.name in names }.flatMap { it.sets }.filterNot { it.done }.forEach { graph.sessions.saveSet(it.copy(done = true)) }
    setClock(graph, at)
}

internal suspend fun today(graph: AppGraph) = graph.sessions.open().first()!!

/** Logs Bench Press BB's sets 2 and 3 as they stand and puts the workout's clock at [at] seconds. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.benchLogged(graph: AppGraph, at: Int): SessionExercise {
    val bench = today(graph).exercises.first { it.name == "Bench Press BB" }
    bench.sets.filterNot { it.done }.forEach { graph.sessions.saveSet(it.copy(done = true)) }
    setClock(graph, at)
    return bench
}

/** WO-02-s3's rest: the one after Bench Press BB's set 1, at 1:43 of 2:00. */
private suspend fun restAfterSet1(graph: AppGraph) =
    graph.resting.start(Rest(now() - 17_000, 120, today(graph).exercises.first { it.name == "Bench Press BB" }.sets[1].id))

/** Logs Bench Press BB's set 2 with RIR 2, puts the workout's clock at [at] seconds and starts the set's rest of 2:00, [ago] seconds in. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.restAfterSet2(graph: AppGraph, at: Int, ago: Int) {
    val set = today(graph).exercises.first { it.name == "Bench Press BB" }.sets[2]
    graph.sessions.saveSet(set.copy(done = true, rir = 2))
    setClock(graph, at)
    graph.resting.start(Rest(now() - ago * 1_000L, 120, set.id))
}

/** Opens the free rest menu from the title bar's timer. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.freeRestMenu() {
    onNode(hasContentDescription(getString(Res.string.free_rest))).performClick()
    waitForIdle()
}

/** Logs the exercise's first set as it stands, with RIR 2, as the boards draw it. */
private suspend fun logFirst(graph: AppGraph, name: String) {
    val set = today(graph).exercises.first { it.name == name }.sets.first()
    graph.sessions.saveSet(set.copy(done = true, rir = 2))
}

/**
 * A workout board: the fixture's left-open Push A opened from its bar, the restore toast dismissed unless [dismissToast] is false,
 * then [arrange]. Later tasks add one `<id>InDarkAndDarkHc` per board through it.
 */
@OptIn(ExperimentalTestApi::class)
private fun workoutBoard(
    id: String, waitFor: String, dismissToast: Boolean = true, alerts: RestAlerts = NoRestAlerts, arrange: suspend ComposeUiTest.(AppGraph) -> Unit = {},
) = boardShots(id, DarkModes, waitFor, alerts = alerts, arrange = { g -> openTheWorkout(); if (dismissToast) g.toasts.dismiss(); arrange(g) }) { ShellBoard() }

/** Takes every exercise's mark away, so the quick picks fall back to history. */
private suspend fun unmarkAll(graph: AppGraph) =
    graph.exercises.all().first().filter { it.mark != null }.forEach { graph.exercises.setMark(it.id, null) }

/**
 * An empty-workout board (WO-01): the fixture's Push A discarded and a new workout started [at] seconds ago, opened from its bar with the
 * restore toast dismissed, then [arrange].
 */
@OptIn(ExperimentalTestApi::class)
internal fun emptyWorkoutBoard(id: String, waitFor: String, at: Int, arrange: suspend ComposeUiTest.(AppGraph) -> Unit = {}) =
    boardShots(id, DarkModes, waitFor, arrange = { g ->
        g.sessions.discard(today(g).id)
        g.sessions.start(getString(Res.string.workout), now() - at * 1_000L)
        openTheWorkout()
        g.toasts.dismiss()
        arrange(g)
    }) { ShellBoard() }

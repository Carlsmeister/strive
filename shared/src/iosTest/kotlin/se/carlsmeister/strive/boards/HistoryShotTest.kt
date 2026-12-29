package se.carlsmeister.strive.boards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.TemplateUpdate
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.flows.clickLabel
import se.carlsmeister.strive.flows.weightLabel
import se.carlsmeister.strive.workout.SummaryScreen
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.back_to_workout
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.delete_workout
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.segment_strength
import strive.shared.generated.resources.tab_you
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The summary's, session detail's, edit's and History's boards (#59), shot from Carl's sample data into [BOARD_SHOTS]. */
@OptIn(ExperimentalTestApi::class)
class HistoryShotTest {
    /** Today's Push A as it was finished at 18:06, with RPE 8 and its note. */
    @Test
    fun wo21RecordsInDarkAndDarkHc() = summaryBoard("WO-21-records", waitFor = "Nailed it.")

    /** The same with Bench Press BB opened, scrolled to where the board has it. */
    @Test
    fun wo21ExpandedInDarkAndDarkHc() = summaryBoard("WO-21-expanded", waitFor = "80 × 8 @2") {
        expand("Bench Press BB")
        scrollBenchTo(176)
    }

    /** An empty workout of Bench Press BB alone, 17:02 to 17:38 and without RIR, just finished in the app. */
    @Test
    fun wo21PlainInDarkAndDarkHc() = emptyWorkoutBoard("WO-21-plain", "Off-script.", at = 24 * 60 + 13) { graph -> finishBenchAlone(graph) }

    /** Last Monday's Push A from History. */
    @Test
    fun wo24InDarkAndDarkHc() = boardShots("WO-24", DarkModes, waitFor = "↑ +1 rep vs last", arrange = { openMonday(it) }) { ShellBoard() }

    /** The same with Bench Press BB and Lateral Raise DB opened, scrolled to where the board has them. */
    @Test
    fun wo24ExpandedInDarkAndDarkHc() = boardShots("WO-24-expanded", DarkModes, waitFor = "77.5 × 8 @3",
        arrange = {
            openMonday(it)
            expand("Lateral Raise DB")
            expand("Bench Press BB")
            scrollBenchTo(88)
        },
    ) { ShellBoard() }

    /** Edit, from last Monday's Push A. */
    @Test
    fun wo25EditInDarkAndDarkHc() = boardShots("WO-25-edit", DarkModes, waitFor = "Add set (2:00)", arrange = { openEdit(it) }) { ShellBoard() }

    /** The dock on Bench Press BB's set 1, its second row. */
    @Test
    fun wo25DockInDarkAndDarkHc() = boardShots("WO-25-dock", DarkModes, waitFor = "Bench Press BB · Set 1 · Mon 2 Nov",
        arrange = { openEdit(it); dock("Bench Press BB", row = 2, weightLabel("kg")) }) { ShellBoard() }

    /** Delete workout tapped at the list's end, the list back at its top. */
    @Test
    fun wo25DeleteInDarkAndDarkHc() = boardShots("WO-25-delete", DarkModes, waitFor = "Delete this workout?",
        arrange = {
            openEdit(it)
            tapAtTheEditsEnd(Res.string.delete_workout)
        },
    ) { ShellBoard() }

    /** Cancel with a change unsaved: a rep more on the last set, below the screen, as the board draws every value it shows unchanged. */
    @Test
    fun wo25UnsavedInDarkAndDarkHc() = boardShots("WO-25-unsaved", DarkModes, waitFor = "Discard your changes?",
        arrange = { graph ->
            openEdit(graph)
            val copy = graph.sessions.workout(-monday(graph)).first()!!
            val set = copy.exercises.last().sets.last()
            graph.sessions.saveSet(set.copy(reps = set.reps!! + 1))
            tap(Res.string.cancel)
        },
    ) { ShellBoard() }

    /** Weeks 45 and 44, without the board's runs (#67). */
    @Test
    fun wo26AllInDarkAndDarkHc() = boardShots("WO-26-all", DarkModes, waitFor = "Week 44", arrange = { openHistory(it) }) { ShellBoard() }

    @Test
    fun wo26StrengthInDarkAndDarkHc() = boardShots("WO-26-strength", DarkModes, waitFor = "4 workouts · 22.9 t",
        arrange = { openHistory(it); tap(Res.string.segment_strength) }) { ShellBoard() }

    /** No workout at all, neither open nor finished. */
    @Test
    fun wo26EmptyInDarkAndDarkHc() = boardShots("WO-26-empty", DarkModes, waitFor = "No workouts yet",
        arrange = { graph ->
            graph.sessions.history().first().forEach { graph.sessions.discard(it.id) }
            toHistory(graph)
        },
    ) { ShellBoard() }
}

/** Today's Push A, finished, on the summary alone, then [arrange]. Done asks about [update], if there is one. */
@OptIn(ExperimentalTestApi::class)
internal fun summaryBoard(id: String, waitFor: String, update: TemplateUpdate? = null, arrange: suspend ComposeUiTest.() -> Unit = {}) {
    var finished by mutableStateOf<Long?>(null)
    boardShots(id, DarkModes, waitFor, arrange = { graph ->
        val today = today(graph).id
        SampleData.finishToday(graph, today)
        finished = today
        untilEntered()
        arrange()
    }) {
        finished?.let {
            Box(Modifier.padding(top = 54.dp)) {
                SummaryScreen(it, PaddingValues(), after = true, parent = null, saves = rememberCoroutineScope(), onClose = {}, update = update)
            }
        }
    }
}

/** Logs Bench Press BB alone in the empty workout on screen, a warm-up and three sets without RIR, and finishes it at 17:38. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.finishBenchAlone(graph: AppGraph) {
    graph.sessions.add(today(graph).id, listOf(exerciseId(graph, "Bench Press BB")), lastTime = true)
    // Last time's reps, 10, 8, 8 and 7, are the board's; its weights are not.
    today(graph).exercises.single().sets.forEach {
        graph.sessions.saveSet(it.copy(weight = if (it.kind == SetKind.Warmup) 40.0 else 80.0, rir = null, done = true))
    }
    waitUntil("every set logged", 10_000) { onAllNodes(hasText("3 of 3 sets", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    pinClock(SampleData.now + 11.minutes + 47.seconds)
    tapFinish()
    untilEntered()
}

/** Stops [wallClock] at [at]; [boardShots] sets it going again. */
internal fun pinClock(at: Instant) {
    wallClock = object : Clock {
        override fun now() = at
    }
}

/** Waits for the summary and past its entrance (MO-finish): waitForIdle does not wait for its delays, so the tiles would be shot unseen. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.untilEntered() {
    waitUntil("the summary", 10_000) { onAllNodes(hasText("Avg RIR")).fetchSemanticsNodes().isNotEmpty() }
    mainClock.advanceTimeBy(1_000)
    waitForIdle()
}

/** Discards today's workout and waits for its bar over the tab bar to go. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.discardToday(graph: AppGraph) {
    graph.sessions.discard(today(graph).id)
    val bar = clickLabel(getString(Res.string.back_to_workout))
    waitUntil("the workout's bar to go", 10_000) { onAllNodes(bar).fetchSemanticsNodes().isEmpty() }
}

/** You's History, from Home, with today's workout discarded: the boards have none open. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.toHistory(graph: AppGraph) {
    discardToday(graph)
    tap(Res.string.tab_you)
    tap(Res.string.all_activities)
}

/** [toHistory] over the workouts of weeks 45 and 44. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openHistory(graph: AppGraph) {
    SampleData.history(graph)
    toHistory(graph)
}

/** Last Monday's Push A from its row in History, the one of 58 minutes. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openMonday(graph: AppGraph) {
    openHistory(graph)
    val row = hasText("58 min", substring = true) and hasClickAction()
    waitUntil("Monday's Push A", 10_000) { onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
    onNode(row).performClick()
    waitUntil("its detail", 10_000) { onAllNodes(hasText("Exercises")).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
}

/** [openMonday], then Edit, until the edit's rows are there. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openEdit(graph: AppGraph) {
    openMonday(graph)
    tap(Res.string.edit)
    waitUntil("the edit's rows", 10_000) { onAllNodes(hasText("Add set (2:00)")).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
}

/** Taps [button] at the end of the edit's list, and puts the list back at its top, as the boards have it. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tapAtTheEditsEnd(button: StringResource) {
    val list = onNode(hasScrollToIndexAction())
    list.performScrollToKey("end")
    waitForIdle()
    tap(button)
    list.performScrollToIndex(0)
    waitForIdle()
}

/** Last Monday's Push A, the newest one. */
internal suspend fun monday(graph: AppGraph) = graph.sessions.history().first().first { it.name == "Push A" }.id

/** Taps the one [button] on screen, once it is there. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tap(button: StringResource) {
    val label = getString(button)
    val node = hasText(label) and hasClickAction()
    waitUntil("'$label' to tap", 10_000) { onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    onNode(node).performClick()
    waitForIdle()
}

/** Opens [exercise]'s row in the summary through its own action, as the tab bar may lie over it. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.expand(exercise: String) {
    onNode(hasText(exercise) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    waitForIdle()
}

/** Scrolls the summary until Bench Press BB's row, the first of the exercises, starts [top] pt down the screen, as the board's does. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.scrollBenchTo(top: Int) {
    val by = onNode(hasText("Bench Press BB") and hasClickAction()).fetchSemanticsNode().positionInRoot.y - top * 3
    // The page and not its note field, which scrolls too.
    val page = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(hasText("Exercises"))
    onNode(page).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
    waitForIdle()
}

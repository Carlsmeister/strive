package se.carlsmeister.strive.boards

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.fixture.SampleData
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.save
import strive.shared.generated.resources.save_as_template
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** The boards of templates, part 1 (#44), shot from Carl's sample data into [BOARD_SHOTS]. */
@OptIn(ExperimentalTestApi::class)
class TemplateShotTest {
    /** The library's seed alone: no template and no workout. */
    @Test
    fun pl01NotmplInDarkAndDarkHc() =
        boardShots("PL-01-notmpl", DarkModes, waitFor = "558 exercises", load = {}, arrange = { tap(Res.string.tab_plan) }) { ShellBoard() }

    /** Plan after Save on WO-23-summary. At its top, where the board is scrolled: without the week and the day card the page fits the screen. */
    @Test
    fun pl01SavedInDarkAndDarkHc() = benchAloneBoard("PL-01-saved", waitFor = "1 exercise · 4 sets") {
        nameTheTemplate()
        tap(Res.string.save)
    }

    @Test
    fun pl04PushaInDarkAndDarkHc() =
        boardShots("PL-04-pusha", DarkModes, waitFor = "rest 1:30 after the round", arrange = { openPreview(it, "Push A") }) { ShellBoard() }

    @Test
    fun pl04PullaInDarkAndDarkHc() =
        boardShots("PL-04-pulla", DarkModes, waitFor = "1 warm-up + 3 × 5 @ 2", arrange = { openPreview(it, "Pull A") }) { ShellBoard() }

    /** A template saved from 2 November's Push A and never started. */
    @Test
    fun pl04NeverInDarkAndDarkHc() = boardShots("PL-04-never", DarkModes, waitFor = "rest 1:30 after the round",
        arrange = { graph ->
            graph.templates.save(graph.sessions.workout(monday(graph)).first()!!, "Push A (copy)")
            openPreview(graph, "Push A (copy)")
        },
    ) { ShellBoard() }

    /** Push A 12 seconds in, its note's toast still up. */
    @Test
    fun wo02S1InDarkAndDarkHc() = startedBoard("WO-02-s1", "Push A", secondsAgo = 12, waitFor = "0:12")

    /** Ben A has no note, so no toast. */
    @Test
    fun wo02BenAInDarkAndDarkHc() = startedBoard("WO-02-benA", "Ben A", secondsAgo = 8, waitFor = "0:08")

    /** Pull A has no note, so no toast. */
    @Test
    fun wo02PullaInDarkAndDarkHc() = startedBoard("WO-02-pulla", "Pull A", secondsAgo = 6, waitFor = "0:06")

    /** WO-21-plain's workout: the app draws the two boards alike. */
    @Test
    fun wo21EmptyInDarkAndDarkHc() = benchAloneBoard("WO-21-empty", waitFor = "Save as template")

    @Test
    fun wo23SummaryInDarkAndDarkHc() = benchAloneBoard("WO-23-summary", waitFor = NAMING) { nameTheTemplate() }

    /** Save as template tapped at the end of the edit of 2 November's Push A, the list back at its top. */
    @Test
    fun wo23EditInDarkAndDarkHc() = boardShots("WO-23-edit", DarkModes, waitFor = NAMING,
        arrange = {
            openEdit(it)
            tapAtTheEditsEnd(Res.string.save_as_template)
        },
    ) { ShellBoard() }
}

/** The prompt's line, which only the prompt shows. */
private const val NAMING = "It appears in Plan, under Templates."

/** An untitled workout of Bench Press BB alone, 17:02 to 17:38, just finished over the history of weeks 45 and 44, then [arrange]. */
@OptIn(ExperimentalTestApi::class)
private fun benchAloneBoard(id: String, waitFor: String, arrange: suspend ComposeUiTest.() -> Unit = {}) =
    emptyWorkoutBoard(id, waitFor, at = 24 * 60 + 13) { graph ->
        SampleData.history(graph)
        finishBenchAlone(graph)
        arrange()
    }

/** Save as template under the summary, through its own action, as it may lie below the window. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.nameTheTemplate() {
    onNode(hasText(getString(Res.string.save_as_template)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    waitForIdle()
}

/** The preview of [template] from its card on Plan, over the history of weeks 45 and 44 and with no workout open. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openPreview(graph: AppGraph, template: String) {
    SampleData.history(graph)
    discardToday(graph)
    tap(Res.string.tab_plan)
    waitUntil("Plan's cards", 10_000) { onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
    val card = hasText(template) and hasClickAction()
    onNode(hasScrollToNodeAction()).performScrollToNode(card)
    onNode(card).performClick()
    waitForIdle()
}

/** A workout just started from [template]'s preview, its clock at [secondsAgo]. */
@OptIn(ExperimentalTestApi::class)
private fun startedBoard(id: String, template: String, secondsAgo: Int, waitFor: String) = boardShots(id, DarkModes, waitFor,
    arrange = { graph ->
        openPreview(graph, template)
        pinClock(SampleData.now - secondsAgo.seconds)
        tap(Res.string.start_template)
        // The start reads the clock some time after the tap, so it moves on only once the workout is there.
        val finish = getString(Res.string.finish)
        waitUntil("the workout", 10_000) { onAllNodes(hasText(finish)).fetchSemanticsNodes().isNotEmpty() }
        pinClock(SampleData.now)
    },
) { ShellBoard() }

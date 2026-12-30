package se.carlsmeister.strive.flows

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.boards.openTheWorkout
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.all_archived
import strive.shared.generated.resources.archive
import strive.shared.generated.resources.back
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.bubble_from_template
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.close_start
import strive.shared.generated.resources.create_template
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_named
import strive.shared.generated.resources.do_again
import strive.shared.generated.resources.done
import strive.shared.generated.resources.duplicate
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.keep_as_is
import strive.shared.generated.resources.nailed_it
import strive.shared.generated.resources.no_archived
import strive.shared.generated.resources.no_templates
import strive.shared.generated.resources.restore
import strive.shared.generated.resources.share
import strive.shared.generated.resources.show_archived
import strive.shared.generated.resources.start_run
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.tab_you
import strive.shared.generated.resources.template_archived
import strive.shared.generated.resources.templates_options
import strive.shared.generated.resources.undo
import strive.shared.generated.resources.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * What a template's ⋯ does (#44, PL-03), the archived list (PL-07), From template under Start (SH-04) and the question after a workout that
 * changed its template (WO-22), through the real screens.
 */
@OptIn(ExperimentalTestApi::class)
class TemplateActionFlowTest {
    /** Archives Push A from the ⋯ on screen, back on Plan by then, and takes it back. */
    private suspend fun ComposeUiTest.archiveAndUndo(graph: AppGraph) {
        graph.toastHoldMillis = Long.MAX_VALUE // so a slow machine cannot miss the toast
        suspend fun archived() = graph.templates.all().first().single { it.name == "Push A" }.archived
        openOptions("Push A")
        pick(Res.string.archive)
        val toast = hasText(getString(Res.string.template_archived, "Push A"))
        val start = button(getString(Res.string.start_template))
        see(toast)
        waitFor { !shows(PushACard) && !shows(start) }
        assertEquals(true, archived())
        tap(Res.string.undo)
        see(PushACard)
        waitFor { !shows(toast) }
        assertEquals(false, archived())
    }

    @Test
    fun anArchivedTemplateLeavesPlanAndUndoBringsItBack() {
        sample { graph, _ ->
            tap(Res.string.tab_plan)
            archiveAndUndo(graph)
        }
        sample { graph, _ ->
            openPreview()
            archiveAndUndo(graph)
        }
    }

    @Test
    fun theArchivedListRestoresATemplate() = sample { graph, _ ->
        SampleData.helkropp(graph)
        tap(Res.string.tab_plan)
        see(PushACard)
        assertEquals(false, shows(hasText("Helkropp")))
        tapIcon(Res.string.templates_options)
        see(inMenu(Res.string.show_archived) and hasText("1"))
        pick(Res.string.show_archived)
        see(hasText("Helkropp") and hasText("Squat BB, Bench Press BB, Seated Row Cable · last done Mon 14 Sep"))
        openOptions("Helkropp")
        pick(Res.string.restore)
        see(hasText(getString(Res.string.no_archived)))
        assertEquals(false, shows(hasText("Helkropp")))
        tap(hasTestTag("back"))
        see(hasText("Helkropp") and hasText("Last done Mon 14 Sep") and hasClickAction())
    }

    @Test
    fun planSaysWhenEveryTemplateIsArchived() = sample { graph, _ ->
        tap(Res.string.tab_plan)
        see(PushACard)
        for (t in graph.templates.all().first()) graph.templates.setArchived(t.id, true)
        see(hasText(getString(Res.string.all_archived)))
        assertEquals(false, shows(hasText(getString(Res.string.no_templates))))
    }

    @Test
    fun duplicateAddsACopyFirstInTheRow() = sample { _, _ ->
        tap(Res.string.tab_plan)
        openOptions("Push A")
        pick(Res.string.duplicate)
        val copy = hasText("Push A (copy)") and hasText("Never done") and hasClickAction()
        see(copy)
        // At the row's margin, as the row holds the old first card there until it scrolls back to its start.
        val margin = with(density) { 16.dp.toPx() }
        waitFor {
            val bounds = onNode(copy).fetchSemanticsNode().boundsInRoot
            bounds.left == margin && bounds.right <= onNode(PushACard).fetchSemanticsNode().boundsInRoot.left
        }
    }

    @Test
    fun deleteAsksFirst() = sample { graph, _ ->
        tap(Res.string.tab_plan)
        val question = hasText(getString(Res.string.delete_named, "Push A"))
        openOptions("Push A")
        pick(Res.string.delete)
        see(question)
        tap(Res.string.cancel)
        waitFor { !shows(question) }
        assertEquals(true, shows(PushACard))
        openOptions("Push A")
        pick(Res.string.delete)
        see(question)
        tap(Res.string.delete)
        waitFor { !shows(question) && !shows(PushACard) }
        assertEquals(false, graph.templates.all().first().any { it.name == "Push A" })
        // 2 November's workout, which was started from it.
        tap(Res.string.tab_you)
        tap(Res.string.all_activities)
        tap(hasText("58 min", substring = true) and hasClickAction())
        tap(button(Bench))
        see(hasText("77.5 × 8 @3"))
    }

    @Test
    fun shareHandsOverTheTemplateAsText() {
        val texts = mutableListOf<String>()
        val files = object : FileExchange {
            override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = error("no file is shared here")
            override fun shareText(text: String) {
                texts += text
            }
            override fun pick() = error("nothing is picked here")
        }
        sample(files) { _, _ ->
            tap(Res.string.tab_plan)
            openOptions("Push A")
            pick(Res.string.share)
        }
        val text = """
            Push A — chest, shoulders, triceps
            Bench Press BB: 1 warm-up + 3 × 6–8 @ 2–3, rest_2:00
            Superset, rest 1:30 after the round:
            A Incline Press DB: 3 × 8–10 @ 2
            B Lateral Raise DB: 3 × 12–15 @ 1–2
            Tricep Dips: +10 kg, 2 × 8–12 @ 2, set 2 to failure, rest_1:30
            Tricep Pushdown: 2 × 10–12 @ 2, then a drop set, rest_1:30
            Kontrollerad nedfirning, två sekunder.
        """.trimIndent().replace('_', '\u00A0')
        assertEquals(listOf(text), texts)
    }

    /**
     * Start on the sample's templates, with every workout but today's behind them. They are there before the app is, or Start could offer to
     * create one first and then move its bubbles.
     */
    private fun fromStart(block: suspend ComposeUiTest.(AppGraph) -> Unit) = inEnglish {
        try {
            flow(seed = { graph ->
                graph.sessions.discard(SampleData.load(graph))
                SampleData.history(graph)
            }) { graph ->
                tapIcon(Res.string.tab_start)
                see(hasContentDescription(getString(Res.string.bubble_from_template)))
                block(graph)
            }
        } finally {
            wallClock = Clock.System // the sample pins it
        }
    }

    /** The template Bench day, of [sets]: one at 60 kg unless told otherwise. */
    private suspend fun AppGraph.benchDay(vararg sets: PlannedSet = arrayOf(PlannedSet(weight = 60.0))) =
        templates.create("Bench day", "", listOf(PlannedExercise(named(Bench).single().id, sets.toList())))

    /** Taps [bubble], then [spot] six times while the bubbles and the grid swap places, which takes 350 ms. */
    private fun ComposeUiTest.tapThenKeepTapping(bubble: SemanticsNodeInteraction, spot: Offset) {
        mainClock.autoAdvance = false
        bubble.performClick()
        // The click itself takes a frame of the test's clock, 16 ms more: 288 ms in all.
        repeat(6) {
            mainClock.advanceTimeBy(32)
            onAllNodes(isRoot())[0].performTouchInput { click(spot) }
        }
        mainClock.autoAdvance = true
        waitForIdle()
    }

    @Test
    fun aTemplateStartsFromStart() = fromStart { graph ->
        tapIcon(Res.string.bubble_from_template)
        val done = hasContentDescription(", last done ", substring = true)
        fun offered() = onAllNodes(done).fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].single() }
        waitFor { offered().size == 5 }
        assertEquals(
            listOf(
                "Push B, last done Sat 7 Nov", "Pull A, last done Thu 5 Nov", "Ben A, last done Tue 3 Nov", "Push A, last done Mon 2 Nov",
                "Armar, last done Wed 28 Oct",
            ),
            offered(),
        )
        tap(hasContentDescription("Pull A, last done Thu 5 Nov"))
        see(hasText(getString(Res.string.finish)))
        waitFor { !shows(done) }
        assertEquals(graph.templates.all().first().single { it.name == "Pull A" }.id, graph.sessions.open().first()!!.templateId)
    }

    @Test
    fun aDoubleTapInTheGridStartsOneWorkout() = fromStart { graph ->
        tapIcon(Res.string.bubble_from_template)
        val pullA = hasContentDescription("Pull A, last done Thu 5 Nov")
        see(pullA)
        onNode(pullA).performTouchInput { click(); click() }
        see(hasText(getString(Res.string.finish)))
        onlyOpen(graph, graph.sessions.open().first()!!.id)
    }

    /** Push B's label comes to lie where From template was: taps there while the grid grows do nothing. */
    @Test
    fun moreTapsOnFromTemplateStartNoTemplate() = fromStart { graph ->
        val from = onNode(hasContentDescription(getString(Res.string.bubble_from_template)))
        val spot = from.fetchSemanticsNode().boundsInRoot.run { Offset(center.x, top + height / 4) }
        tapThenKeepTapping(from, spot)
        see(hasContentDescription("Push B, last done Sat 7 Nov"))
        assertEquals(null, graph.sessions.open().first())
    }

    /** With one template, Empty comes to lie where the grid's Back was, and until then the scrim is there. */
    @Test
    fun moreTapsOnBackLeaveStartOnItsBubbles() = flow { graph ->
        graph.benchDay()
        tapIcon(Res.string.tab_start)
        tapIcon(Res.string.bubble_from_template)
        val back = onNode(hasContentDescription(getString(Res.string.back)))
        tapThenKeepTapping(back, back.fetchSemanticsNode().boundsInRoot.center)
        assertEquals(null, graph.sessions.open().first())
        assertEquals(true, shows(hasContentDescription(getString(Res.string.close_start))))
        assertEquals(true, shows(hasContentDescription(getString(Res.string.bubble_empty_desc))))
    }

    /** By the grid's own Back and by the system's, which then closes Start. */
    @Test
    fun backLeavesTheGridForTheBubbles() {
        val back = DirectNavigationEventInput()
        flow(back = back) { graph ->
            graph.benchDay()
            val template = hasContentDescription("Bench day", substring = true)
            val run = hasContentDescription(getString(Res.string.start_run))
            suspend fun openGrid() {
                tapIcon(Res.string.bubble_from_template)
                see(template)
                waitFor { !shows(run) }
            }
            tapIcon(Res.string.tab_start)
            openGrid()
            tapIcon(Res.string.back)
            see(run)
            waitFor { !shows(template) }
            openGrid()
            runOnIdle { back.backCompleted() }
            see(run)
            waitFor { !shows(template) }
            runOnIdle { back.backCompleted() }
            waitFor { !shows(run) }
            see(hasContentDescription(getString(Res.string.tab_start)))
        }
    }

    @Test
    fun withoutATemplateStartOffersToCreateOne() {
        flow {
            tapIcon(Res.string.tab_start)
            see(hasContentDescription(getString(Res.string.create_template)))
        }
        fromStart { graph ->
            for (t in graph.templates.all().first()) graph.templates.setArchived(t.id, true)
            see(hasContentDescription(getString(Res.string.create_template)))
        }
    }

    private suspend fun AppGraph.pushA() = templates.all().first().single { it.name == "Push A" }

    /**
     * Finishes today's Push A on screen, with Incline Press DB's rest at 2:00 and Tricep Pushdown's removal still waiting on Undo, then taps
     * Done.
     */
    private suspend fun ComposeUiTest.finishChangedPushA(graph: AppGraph) {
        graph.toastHoldMillis = Long.MAX_VALUE // only the finish ends the removed toast
        openTheWorkout()
        val exercises = graph.sessions.open().first()!!.exercises
        graph.sessions.setRestAll(exercises.single { it.name == "Incline Press DB" }.id, 120)
        exercises.single { it.name == "Tricep Pushdown" }.let { graph.toasts.show(WorkoutToast.Removed(it.name, it.id)) }
        tap(Res.string.finish)
        tap(button("Save without them"))
        tap(Res.string.done)
        see(hasText("Update the template Push A?"))
    }

    /** Bench day, of [sets], started and opened from its bar. */
    private suspend fun ComposeUiTest.openBenchDay(graph: AppGraph, vararg sets: PlannedSet = arrayOf(PlannedSet(weight = 60.0))) {
        graph.templates.start(graph.benchDay(*sets), now())
        openTheWorkout()
    }

    private suspend fun ComposeUiTest.seeTheTabs() = see(hasContentDescription(getString(Res.string.tab_start)))

    @Test
    fun updateChangesTheTemplateAfterTheSummary() = sample { graph, _ ->
        val before = graph.pushA()
        finishChangedPushA(graph)
        for (line in listOf(
            "This workout changed two things.", "Removed Tricep Pushdown", "Rest 1:30 → 2:00 on Incline Press DB", "Weights are not changed.",
        )) assertEquals(true, shows(hasText(line)), line)
        tap(Res.string.update)
        seeTheTabs()
        // The write may land after the tabs show.
        waitFor { runBlocking { graph.pushA() }.exercises.size == 4 }
        val after = graph.pushA()
        assertEquals(before.exercises.map { it.name } - "Tricep Pushdown", after.exercises.map { it.name })
        assertEquals(List(3) { 120 }, after.exercises.single { it.name == "Incline Press DB" }.plan.sets.map { it.rest })
    }

    @Test
    fun keepAsItIsLeavesTheTemplate() = sample { graph, _ ->
        val before = graph.pushA()
        finishChangedPushA(graph)
        tap(Res.string.keep_as_is)
        seeTheTabs()
        // Long enough for a wrong write to have landed.
        val kept = TimeSource.Monotonic.markNow()
        waitFor { kept.elapsedNow() > 200.milliseconds }
        // The finish itself moves when the template was last done.
        assertEquals(before.exercises, graph.pushA().exercises)
    }

    /** The system's back comes while the summary is on its way out. Taps do not reach a screen that leaves; back does. */
    @Test
    fun anAnsweredQuestionIsNotAskedAgain() {
        val back = DirectNavigationEventInput()
        inEnglish {
            flow(back = back) { graph ->
                openBenchDay(graph)
                graph.sessions.setRestAll(graph.sessions.open().first()!!.exercises.single().id, 45)
                logAndFinish(graph)
                tap(Res.string.done)
                val question = hasText("Update the template Bench day?")
                see(question)
                mainClock.autoAdvance = false
                onNode(button(getString(Res.string.keep_as_is))).performClick()
                mainClock.advanceTimeBy(32)
                assertEquals(false, shows(question))
                runOnIdle { back.backCompleted() }
                mainClock.advanceTimeBy(32)
                onNode(button(getString(Res.string.done))).assertExists() // still leaving, so back came in time
                assertEquals(false, shows(question))
                mainClock.autoAdvance = true
                seeTheTabs()
            }
        }
    }

    @Test
    fun aTapBesideTheQuestionLeavesItForTheNextDone() = sample { graph, _ ->
        finishChangedPushA(graph)
        val question = hasText("Update the template Push A?")
        onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(centerX, 60f)) }
        waitFor { !shows(question) }
        assertEquals(true, shows(hasText(getString(Res.string.nailed_it))))
        tap(Res.string.done)
        see(question)
    }

    @Test
    fun aNewWeightAsksNothing() = on9November { graph ->
        openBenchDay(graph)
        logAndFinish(graph)
        tap(Res.string.done)
        seeTheTabs()
    }

    /** The finish drops the warm-up that was not logged, which a second finish must not take for one removed. */
    @Test
    fun aDoubleTapOnFinishAsksNothing() = on9November { graph ->
        openBenchDay(graph, PlannedSet(SetKind.Warmup), PlannedSet(weight = 60.0))
        graph.sessions.saveSet(graph.sessions.open().first()!!.exercises.single().sets.last().copy(reps = 8, done = true))
        see(hasText("1 of 1 sets", substring = true))
        onNode(button(getString(Res.string.finish))).performTouchInput { click(); click() }
        tap(Res.string.done)
        seeTheTabs()
    }

    /** The system's back. */
    @Test
    fun backAsksToo() {
        val back = DirectNavigationEventInput()
        inEnglish {
            flow(back = back) { graph ->
                openBenchDay(graph)
                graph.sessions.setRestAll(graph.sessions.open().first()!!.exercises.single().id, 45)
                logAndFinish(graph)
                see(hasText(getString(Res.string.nailed_it)))
                runOnIdle { back.backCompleted() }
                see(hasText("Update the template Bench day?"))
                assertEquals(true, shows(hasText("This workout changed one thing.")))
            }
        }
    }

    @Test
    fun aWorkoutWithoutATemplateAsksNothing() = on9November { graph ->
        startWorkout()
        graph.sessions.add(graph.sessions.open().first()!!.id, listOf(graph.named(Bench).single().id))
        logAndFinish(graph)
        tap(Res.string.done)
        seeTheTabs()
    }

    /** Today's Push A with only Bench Press BB's first sets logged, done again: far from its template, but no change made in the gym. */
    @Test
    fun aRepeatedWorkoutAsksNothing() = sample { graph, today ->
        graph.sessions.finish(today, Finish.WithoutThem, now())
        openPushAsEdit("24 min")
        tap(Res.string.do_again)
        see(hasText(getString(Res.string.finish)))
        logAndFinish(graph)
        tap(Res.string.done)
        seeTheTabs()
    }
}

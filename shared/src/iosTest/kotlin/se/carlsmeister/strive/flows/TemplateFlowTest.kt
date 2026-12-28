package se.carlsmeister.strive.flows

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_named
import strive.shared.generated.resources.already_open_body
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.done
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.keep_going
import strive.shared.generated.resources.minimise
import strive.shared.generated.resources.muscles_equipment
import strive.shared.generated.resources.no_templates
import strive.shared.generated.resources.start_empty
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock

/** Templates (#44) through the real screens. */
@OptIn(ExperimentalTestApi::class)
class TemplateFlowTest {
    /** A template of four sets of [Bench]. */
    private suspend fun AppGraph.template(name: String) =
        templates.create(name, "", listOf(PlannedExercise(named(Bench).single().id, List(4) { PlannedSet() })))

    /** Push A's card, and not the bar of the workout of the same name. */
    private val PushA = hasText("Push A") and hasText("Chest · shoulders · triceps") and hasClickAction()

    /** The app in English on Carl's sample data; [block] also gets the id of today's Push A, which is open. */
    private fun sample(block: suspend ComposeUiTest.(AppGraph, Long) -> Unit) = inEnglish {
        flow { graph ->
            try {
                block(graph, SampleData.load(graph))
            } finally {
                wallClock = Clock.System
            }
        }
    }

    private suspend fun ComposeUiTest.openPreview() {
        tap(Res.string.tab_plan)
        tap(PushA)
        see(button(getString(Res.string.start_template)))
    }

    /** Waits until [id] is the open workout, and proves that it is the only one: without it none is. */
    private fun ComposeUiTest.onlyOpen(graph: AppGraph, id: Long) {
        fun open() = runBlocking { graph.sessions.open().first()?.id }
        waitFor { open() == id }
        runBlocking { graph.sessions.discard(id) }
        waitFor { open() == null }
    }

    @Test
    fun planOffersAnEmptyWorkoutUntilThereIsATemplate() = flow { graph ->
        val empty = hasText(getString(Res.string.no_templates))
        tap(Res.string.tab_plan)
        see(empty)
        tap(Res.string.start_empty)
        see(hasText(getString(Res.string.finish)))
        tapIcon(Res.string.minimise)
        see(empty)
        graph.template("Bench day")
        see(hasText("Bench day"))
        assertEquals(false, shows(empty))
    }

    /** Each card is one node to a screen reader, so one matcher finds all its texts together. */
    @Test
    fun aCardSaysWhatTheTemplateIs() = sample { graph, _ ->
        tap(Res.string.tab_plan)
        see(PushA and hasText("5 exercises · about 30 min") and hasText("Last done Mon 2 Nov"))
        graph.template("Bench day")
        see(hasText("Bench day") and hasText("Chest") and hasText("1 exercise · 4 sets") and hasText("Never done"))
    }

    @Test
    fun aNewTemplateBringsAScrolledRowBackToItsStart() = flow { graph ->
        repeat(5) { graph.template("Old $it") }
        tap(Res.string.tab_plan)
        see(hasText("Old 4"))
        onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).performScrollToIndex(4)
        waitFor { !shows(hasText("Old 4")) }
        graph.template("New")
        see(hasText("New"))
        onNode(hasText("New")).assertIsDisplayed()
    }

    @Test
    fun aTemplateStartsFromItsPreviewWithItsNote() = sample { graph, today ->
        graph.sessions.discard(today)
        openPreview()
        val start = button(getString(Res.string.start_template))
        val finish = hasText(getString(Res.string.finish))
        tap(start)
        see(finish)
        // The preview shows the note too, so it goes first.
        waitFor { !shows(start) }
        see(hasText("Kontrollerad nedfirning, två sekunder."))
        see(hasText("Skulderbladen ihop."))
        val open = graph.sessions.open().first()!!
        assertEquals(graph.templates.all().first().first { it.name == "Push A" }.id, open.templateId)
        assertEquals(listOf("Bench Press BB", "Incline Press DB", "Lateral Raise DB", "Tricep Dips", "Tricep Pushdown"), open.exercises.map { it.name })
        tapIcon(Res.string.minimise)
        see(PushA)
        waitFor { !shows(finish) }
        assertEquals(false, shows(start))
    }

    /** The second tap neither starts another workout nor says that the first one's is already open. */
    @Test
    fun aDoubleTapOnStartStartsOneWorkout() = sample { graph, today ->
        graph.sessions.discard(today)
        openPreview()
        val start = button(getString(Res.string.start_template))
        onNode(start).performTouchInput { click(); click() }
        see(hasText(getString(Res.string.finish)))
        waitFor { !shows(start) }
        assertEquals(false, shows(hasText(getString(Res.string.already_open_body, "Push A"))))
        onlyOpen(graph, graph.sessions.open().first()!!.id)
    }

    @Test
    fun aTemplateDoesNotStartOverAnOpenWorkout() = sample { graph, today ->
        openPreview()
        val start = button(getString(Res.string.start_template))
        val alert = hasText(getString(Res.string.already_open_body, "Push A"))
        tap(start)
        see(alert)
        tap(Res.string.cancel)
        waitFor { !shows(alert) }
        assertEquals(true, shows(start))
        assertEquals(today, graph.sessions.open().first()?.id)
        tap(start)
        tap(Res.string.keep_going)
        see(hasText(getString(Res.string.finish)))
        waitFor { !shows(start) }
        onlyOpen(graph, today)
    }

    /** Each row is one node to a screen reader: its number or letter, its name and its line. */
    @Test
    fun thePreviewSaysWhatEachExerciseAimsAt() = sample { _, _ ->
        openPreview()
        see(hasText("Superset · rest 1:30 after the round"))
        for ((order, name, line) in listOf(
            Triple("1", "Bench Press BB", "1 warm-up + 3 × 6–8 @ 2–3 · rest 2:00"),
            Triple("A", "Incline Press DB", "3 × 8–10 @ 2"),
            Triple("B", "Lateral Raise DB", "3 × 12–15 @ 1–2"),
            Triple("3", "Tricep Dips", "+10 kg · 2 × 8–12 @ 2 · set 2 to failure · rest 1:30"),
            Triple("4", "Tricep Pushdown", "2 × 10–12 @ 2 · then a drop set · rest 1:30"),
        )) see(hasText(order) and hasText(name) and hasText(line))
    }

    /** The wordings Carl's sample templates have none of. The plank's reps and RIR are left out: a timed set records neither. */
    @Test
    fun thePreviewSaysTimeDistanceNoTargetAndSeveralSetsOfAKind() = inEnglish {
        flow { graph ->
            fun plan(name: String, vararg sets: PlannedSet) = PlannedExercise(graph.named(name).single().id, sets.toList())
            val eight = PlannedSet(reps = 8..8)
            val failure = eight.copy(kind = SetKind.Failure)
            val warmup = PlannedSet(SetKind.Warmup)
            val drop = PlannedSet(SetKind.Drop)
            graph.templates.create("Mixed", "", listOf(
                plan("Plank", PlannedSet(reps = 8..8, rir = 2..2, seconds = 60), PlannedSet(seconds = 60), PlannedSet(seconds = 90)),
                plan("Sled Push", PlannedSet(weight = 80.0, metres = 40.0), PlannedSet(weight = 102.5, metres = 40.0)),
                plan(Bench, PlannedSet(), PlannedSet(), PlannedSet()),
                plan("Tricep Pushdown", warmup, warmup, eight, failure, failure, drop, drop),
            ))
            tap(Res.string.tab_plan)
            tap(hasText("Mixed") and hasClickAction())
            for ((name, line) in listOf(
                "Plank" to "3 × 1:00–1:30",
                "Sled Push" to "80–102.5 kg · 2 × 40 m",
                Bench to "3 sets",
                "Tricep Pushdown" to "2 warm-ups + 3 × 8 · sets 2, 3 to failure · then 2 drop sets",
            )) see(hasText(name) and hasText(line))
        }
    }

    @Test
    fun anExerciseOpensFromThePreview() = sample { _, _ ->
        openPreview()
        tap(hasContentDescription(getString(Res.string.about_named, Bench)))
        val about = hasText(getString(Res.string.muscles_equipment))
        see(about)
        tap(Res.string.done)
        waitFor { !shows(about) }
        assertEquals(true, shows(button(getString(Res.string.start_template))))
    }
}

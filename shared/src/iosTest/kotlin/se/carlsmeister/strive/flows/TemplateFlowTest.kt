package se.carlsmeister.strive.flows

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.minimise
import strive.shared.generated.resources.no_templates
import strive.shared.generated.resources.start_empty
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
    fun aCardSaysWhatTheTemplateIs() = inEnglish {
        flow { graph ->
            try {
                SampleData.load(graph)
                tap(Res.string.tab_plan)
                see(hasText("Push A") and hasText("Chest · shoulders · triceps") and hasText("5 exercises · about 30 min") and hasText("Last done Mon 2 Nov"))
                graph.template("Bench day")
                see(hasText("Bench day") and hasText("Chest") and hasText("1 exercise · 4 sets") and hasText("Never done"))
            } finally {
                wallClock = Clock.System
            }
        }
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
}

package se.carlsmeister.strive.flows

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.chip_mobility
import strive.shared.generated.resources.create_named
import strive.shared.generated.resources.done
import strive.shared.generated.resources.equipment_dumbbells
import strive.shared.generated.resources.filter
import strive.shared.generated.resources.filter_clear
import strive.shared.generated.resources.filter_on
import strive.shared.generated.resources.mark_no
import strive.shared.generated.resources.muscle_chest
import strive.shared.generated.resources.no_match_hidden
import strive.shared.generated.resources.no_match_line
import strive.shared.generated.resources.pattern_horizontal_press
import strive.shared.generated.resources.remove_filter
import strive.shared.generated.resources.sort
import strive.shared.generated.resources.sort_most
import strive.shared.generated.resources.sort_name
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.unsaved_question
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Finding an exercise in the library, the picker and the Swap list (#60), through the real screens. */
@OptIn(ExperimentalTestApi::class)
class LibraryFlowTest {
    /** A chip and not a row, whose second line may hold the same word: only a chip says whether it is chosen. */
    private suspend fun chip(label: StringResource) = button(getString(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun ComposeUiTest.top(what: SemanticsMatcher) = onNode(what).fetchSemanticsNode().positionInRoot.y

    @Test
    fun theSortMenuTicksTheOrderInUse() = flow { graph ->
        // Too far down the alphabet for the list to have composed it before the sort.
        val wide = "Wide-Grip Bench Press"
        val workout = graph.sessions.start("Pass", 0)
        graph.sessions.add(workout, listOf(graph.named(wide).single().id))
        val set = graph.sessions.workout(workout).first()!!.exercises.single().sets.single()
        graph.sessions.saveSet(set.copy(weight = 60.0, reps = 8, done = true))
        graph.sessions.finish(workout, Finish.WithoutThem, 1)
        openLibrary()
        assertEquals(false, shows(button(wide)))
        tapIcon(Res.string.sort)
        see(inMenu(Res.string.sort_name) and isSelected())
        pick(Res.string.sort_most)
        see(button(wide))
        val chest = hasText(getString(Res.string.muscle_chest))
        val firstByName = button("Alternating Floor Press")
        assertTrue(top(chest) < top(button(wide)) && top(button(wide)) < top(firstByName))
        tapIcon(Res.string.sort)
        see(inMenu(Res.string.sort_most) and isSelected())
        assertEquals(false, shows(inMenu(Res.string.sort_name) and isSelected()))
    }

    @Test
    fun aTapOnAPinnedHeadingOpensNothing() = flow {
        openLibrary()
        // The seventh row under Chest comes to the top, under its heading.
        onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToIndex(10)
        waitForIdle()
        val chest = hasText(getString(Res.string.muscle_chest))
        assertTrue(shows(chest) && !shows(button("Alternating Floor Press")))
        onNode(chest).performTouchInput { click() }
        waitForIdle()
        // The library's own back label: an opened exercise's reads "Library", and its page may name the muscle too.
        assertTrue(shows(hasTestTag("back") and hasText(getString(Res.string.tab_plan))))
    }

    @Test
    fun createFromASearchOpensTheFormWithTheName() = flow {
        openLibrary()
        search(" zzzz ")
        see(hasText(getString(Res.string.no_match_line, "zzzz")))
        tap(button(getString(Res.string.create_named, "zzzz")))
        // The search field holds the spaces too, so only the form's is exactly this.
        val name = hasText("zzzz") and hasSetTextAction()
        see(name)
        tap(Res.string.cancel)
        waitFor { !shows(name) }
        assertEquals(false, shows(hasText(getString(Res.string.unsaved_question))))
    }

    @Test
    fun aSearchHiddenByTheFilterDoesNotOfferCreate() = flow { graph ->
        graph.exercises.create(ExerciseDraft("Zz Press", Muscle.Chest, mark = Mark.No), swedish = false)
        openLibrary()
        val hidden = hasText(getString(Res.string.no_match_hidden))
        val mobility = chip(Res.string.chip_mobility)
        onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).performScrollToNode(mobility)
        tap(mobility)
        search(Bench)
        see(hidden)
        assertEquals(false, shows(button(getString(Res.string.create_named, Bench))))
        tap(mobility)
        see(button(Bench))
        search("zz")
        see(hidden)
        assertEquals(false, shows(button(getString(Res.string.create_named, "zz"))))
    }

    @Test
    fun clearResetsTheFilterAndDoneClosesIt() = flow {
        openLibrary()
        search("press")
        val pattern = chip(Res.string.pattern_horizontal_press)
        tap(pattern)
        fun searchAndPatternStand() = assertTrue(shows(hasText("press") and hasSetTextAction()) && shows(pattern and isSelected()))
        val on = hasContentDescription(getString(Res.string.filter_on))
        val off = hasContentDescription(getString(Res.string.filter))
        tap(off)
        val clear = button(getString(Res.string.filter_clear))
        see(clear)
        onNode(clear).assertIsNotEnabled()
        // The row behind the sheet gets a chip for the same equipment.
        val remove = hasContentDescription(getString(Res.string.remove_filter, getString(Res.string.equipment_dumbbells)))
        val dumbbells = chip(Res.string.equipment_dumbbells) and !remove
        val no = chip(Res.string.mark_no)
        tap(dumbbells)
        tap(no)
        assertTrue(shows(dumbbells and isSelected()) && shows(no and isSelected()))
        onNode(clear).assertIsEnabled()
        tap(clear)
        assertEquals(false, shows(dumbbells and isSelected()) || shows(no and isSelected()))
        onNode(clear).assertIsNotEnabled()
        searchAndPatternStand()
        tap(dumbbells)
        tap(Res.string.done)
        waitFor { !shows(clear) }
        assertTrue(shows(on) && !shows(off))
        searchAndPatternStand()
        tap(remove)
        see(off)
        assertEquals(false, shows(on) || shows(remove))
        searchAndPatternStand()
    }
}

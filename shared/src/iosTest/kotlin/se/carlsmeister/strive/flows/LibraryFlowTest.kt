package se.carlsmeister.strive.flows

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.draft
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.add_none
import strive.shared.generated.resources.alternatives
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.chip_mobility
import strive.shared.generated.resources.create_named
import strive.shared.generated.resources.created_by_you
import strive.shared.generated.resources.done
import strive.shared.generated.resources.equipment_dumbbells
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.filter
import strive.shared.generated.resources.filter_clear
import strive.shared.generated.resources.filter_on
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.mark_no
import strive.shared.generated.resources.match_count
import strive.shared.generated.resources.library
import strive.shared.generated.resources.muscle_chest
import strive.shared.generated.resources.muscle_core
import strive.shared.generated.resources.no_match
import strive.shared.generated.resources.no_match_hidden
import strive.shared.generated.resources.no_match_line
import strive.shared.generated.resources.pattern_horizontal_press
import strive.shared.generated.resources.primary_muscle
import strive.shared.generated.resources.remove_filter
import strive.shared.generated.resources.save
import strive.shared.generated.resources.sort
import strive.shared.generated.resources.sort_most
import strive.shared.generated.resources.sort_name
import strive.shared.generated.resources.superset_count
import strive.shared.generated.resources.superset_needs_two
import strive.shared.generated.resources.superset_none
import strive.shared.generated.resources.swap
import strive.shared.generated.resources.swap_line
import strive.shared.generated.resources.swap_line_pattern
import strive.shared.generated.resources.swap_named
import strive.shared.generated.resources.swap_none
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.unsaved_question
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Finding an exercise in the library, the picker and the Swap list (#60), through the real screens. */
@OptIn(ExperimentalTestApi::class)
class LibraryFlowTest {
    /** A chip and not a row, whose second line may hold the same word: only a chip says whether it is chosen. */
    private suspend fun chip(label: StringResource) = button(getString(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    /** The list, and not the chips in it, which scroll too. */
    private val exercises = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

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
        onNode(exercises).performScrollToIndex(10)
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

    /** An iPhone SE's screen with its keyboard up. */
    @Test
    fun theKeyboardDoesNotCoverCreate() = flow(Size(1125f, 2001f), keyboard = 780) {
        tap(Res.string.tab_plan)
        tap(Res.string.library)
        search("zzzz")
        val create = button(getString(Res.string.create_named, "zzzz"))
        see(create)
        onNode(exercises).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2001f) }
        waitForIdle()
        val bottom = onNode(create).fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(bottom <= 2001 - 780, "Create ends at $bottom px, the keyboard starts at ${2001 - 780}")
    }

    /** What was made in the picker is no hit unless the search finds it. */
    @Test
    fun aSearchThatMissesACreatedExerciseOffersCreate() = flow {
        startWorkout()
        tap(Res.string.add_exercises)
        val names = listOf("Copenhagen Plank", "zzzz")
        for (name in names) {
            // With spaces around it in the search field, so only the form's field is exactly the name.
            search(" $name ")
            see(hasText(getString(Res.string.no_match)))
            assertEquals(false, shows(button(names.first())))
            tap(button(getString(Res.string.create_named, name)))
            see(hasText(name) and hasSetTextAction())
            tap(Res.string.primary_muscle)
            pick(Res.string.muscle_core)
            tap(Res.string.save)
            see(button(name) and isOn())
        }
        val (heading, chest) = listOf(Res.string.created_by_you, Res.string.muscle_chest).map { top(hasText(getString(it))) }
        for (name in names) assertTrue(top(button(name) and isOn()) in heading..chest, "$name under Created by you")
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

    private suspend fun ComposeUiTest.startWorkout() {
        tapIcon(Res.string.tab_start)
        tapIcon(Res.string.bubble_empty_desc)
        see(hasText(getString(Res.string.finish)))
    }

    /** The Swap list for [name], the one exercise of a started workout. */
    private suspend fun ComposeUiTest.openSwapList(graph: AppGraph, name: String = Bench) {
        startWorkout()
        graph.sessions.add(graph.sessions.open().first()!!.id, listOf(graph.named(name).single().id))
        tapIcon(Res.string.exercise_options)
        tap(Res.string.swap)
        see(hasText(getString(Res.string.swap_named, name)))
        // The workout names the exercise too, until the list has risen over it.
        val finish = hasText(getString(Res.string.finish))
        waitFor { !shows(finish) }
    }

    @Test
    fun thePickersButtonsFollowTheTicks() = flow {
        startWorkout()
        tap(Res.string.add_exercises)
        see(button(Bench))
        val line = hasText(getString(Res.string.superset_needs_two))
        val superset = button(getString(Res.string.superset_none))
        val add = button(getString(Res.string.add_none))
        fun nothingTicked() {
            see(add)
            onNode(superset).assertIsNotEnabled()
            onNode(add).assertIsNotEnabled()
            assertEquals(false, shows(line))
        }
        nothingTicked()
        // On the disabled button and beside it: neither ticks the row behind the bar.
        onNode(add).performTouchInput { click() }
        onNode(add).performTouchInput { click(Offset(-12f, centerY)) }
        waitForIdle()
        nothingTicked()
        // Both rows then stand at the top, clear of the bar.
        search("Bench Press")
        tap(button(Bench))
        see(line)
        onNode(button(getString(Res.string.add_count, 1))).assertIsEnabled()
        onNode(button(getString(Res.string.superset_count, 1))).assertIsNotEnabled()
        tap(button("Bench Press DB"))
        val two = button(getString(Res.string.add_count, 2))
        see(two)
        onNode(two).assertIsEnabled()
        onNode(button(getString(Res.string.superset_count, 2))).assertIsEnabled()
        assertEquals(false, shows(line))
        tap(button(Bench))
        tap(button("Bench Press DB"))
        nothingTicked()
    }

    /** 3.1 is iOS's largest accessibility size, where the bar has Superset over Add. */
    @Test
    fun thePickersBarFitsAtTheLargestTextSize() = flow(fontScale = 3.1f) {
        startWorkout()
        tap(Res.string.add_exercises)
        // Through the row's own action, as the bar may lie over its middle.
        val row = button("Alternating Floor Press")
        see(row)
        onNode(row).performSemanticsAction(SemanticsActions.OnClick)
        val line = hasText(getString(Res.string.superset_needs_two))
        see(line)
        waitForIdle()
        fun bounds(what: SemanticsMatcher) = onNode(what).fetchSemanticsNode().boundsInRoot
        val labels = listOf(Res.string.superset_count, Res.string.add_count).map { getString(it, 1) }
        val (superset, add) = labels.map { bounds(button(it)) }
        assertTrue(superset.bottom <= add.top, "Superset $superset above Add $add")
        val screen = bounds(isRoot())
        for (label in labels) {
            val text = onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode()
            // Not clipped, as boundsInRoot is.
            val drawn = Rect(text.positionInRoot, text.size.toSize())
            assertTrue(drawn.left >= 0 && drawn.top >= 0 && drawn.right <= screen.right && drawn.bottom <= screen.bottom, "'$label' $drawn inside $screen")
            val layouts = mutableListOf<TextLayoutResult>()
            text.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            val lines = with(layouts.single().layoutInput) { drawn.height / with(density) { style.lineHeight.toPx() } }
            assertEquals(1, lines.roundToInt(), "lines of '$label', $drawn")
        }
        val seen = minOf(bounds(row).bottom, bounds(line).top) - maxOf(bounds(row).top, bounds(hasSetTextAction()).bottom)
        assertTrue(seen >= 44 * 3, "$seen px of the first row between the search and the bar, a touch is ${44 * 3}")
    }

    /** The list puts the exercises a logged set can follow first (#92). */
    @Test
    fun theFirstAlternativeKeepsALoggedSet() = flow { graph ->
        openSwapList(graph)
        fun exercise() = runBlocking { graph.sessions.open().first()!!.exercises.single() }
        // Logged under the open list: an exercise with every set logged folds, and has no ⋯ to open the list from.
        graph.sessions.saveSet(exercise().sets.single().copy(weight = 80.0, reps = 8, done = true))
        val heading = hasText(getString(Res.string.alternatives))
        val first = "Alternating Floor Press"
        see(heading)
        // Less than a row under the heading, so the first; under Chest it stands too, below the screen.
        val under = top(button(first)) - onNode(heading).fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(under >= 0 && under < 60 * 3, "$first starts $under px under the heading")
        tap(button(first))
        waitFor { exercise().name == first }
        assertEquals(Triple(80.0, 8, true), exercise().sets.single().let { Triple(it.weight, it.reps, it.done) })
    }

    @Test
    fun aSearchThatFindsOnlyTheAlternativeDoesNotSayNoMatch() = flow { graph ->
        val own = graph.exercises.create(ExerciseDraft("Zz Press", Muscle.Chest, mark = Mark.No), swedish = false)
        val bench = graph.named(Bench).single()
        assertTrue(graph.exercises.update(bench.id, bench.draft(false).copy(alternativeId = own), swedish = false))
        openSwapList(graph)
        val ownFirst = hasText(getString(Res.string.swap_line))
        search("zz")
        see(button("Zz Press"))
        see(hasText(getPluralString(Res.plurals.match_count, 1, 1)))
        assertTrue(shows(ownFirst))
        assertEquals(false, shows(hasText(getString(Res.string.no_match))))
        search("Bench Press DB")
        see(hasText(getString(Res.string.swap_line_pattern)))
        assertEquals(false, shows(ownFirst))
    }

    /** Without a pattern or an alternative of its own there is nothing to suggest (EX-04-none). */
    @Test
    fun theSwapListSaysHowToGiveAnExerciseAnAlternative() = flow { graph ->
        graph.exercises.create(ExerciseDraft("Zz Press", Muscle.Chest), swedish = false)
        openSwapList(graph, "Zz Press")
        val card = hasText(getString(Res.string.swap_none, "Zz Press"))
        see(card)
        search("zz")
        see(hasText("Zz Press"))
        assertEquals(false, shows(card))
    }

    @Test
    fun theSwapListLeavesOutAnArchivedExercise() = flow { graph ->
        graph.exercises.setArchived(graph.named("Bench Press DB").single().id, true)
        openSwapList(graph)
        search("Bench Press DB")
        see(button("Close-Grip Bench Press DB"))
        assertEquals(false, shows(button("Bench Press DB")))
    }

    @Test
    fun theExerciseBeingSwappedCannotBeChosen() = flow { graph ->
        openSwapList(graph)
        search(Bench)
        val row = hasText(Bench) and !hasSetTextAction()
        see(row)
        onNode(row).assertHasNoClickAction().assertIsNotEnabled()
    }
}

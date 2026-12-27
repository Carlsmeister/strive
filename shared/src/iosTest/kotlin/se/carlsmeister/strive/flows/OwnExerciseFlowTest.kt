package se.carlsmeister.strive.flows

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.App
import se.carlsmeister.strive.boards.clearLeftOverLanguage
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.data.stop
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.archive
import strive.shared.generated.resources.archived
import strive.shared.generated.resources.archived_hidden
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.created_by_you
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_exercise
import strive.shared.generated.resources.discard_changes
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.equipment_bodyweight
import strive.shared.generated.resources.exercise_name
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.instructions
import strive.shared.generated.resources.instructions_hint
import strive.shared.generated.resources.keep_editing
import strive.shared.generated.resources.library
import strive.shared.generated.resources.muscle_chest
import strive.shared.generated.resources.muscle_core
import strive.shared.generated.resources.muscle_glutes
import strive.shared.generated.resources.muscle_hamstrings
import strive.shared.generated.resources.name_taken
import strive.shared.generated.resources.new_exercise
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.no_match
import strive.shared.generated.resources.pattern
import strive.shared.generated.resources.pattern_core
import strive.shared.generated.resources.per_side
import strive.shared.generated.resources.per_side_short
import strive.shared.generated.resources.primary_muscle
import strive.shared.generated.resources.restore
import strive.shared.generated.resources.save
import strive.shared.generated.resources.secondary_muscles
import strive.shared.generated.resources.settings_type
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.type_time
import strive.shared.generated.resources.unit_lb
import strive.shared.generated.resources.unsaved_question
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

/** Creating, editing, archiving and deleting exercises from the library and the picker (#60), through the real screens. */
@OptIn(ExperimentalTestApi::class)
class OwnExerciseFlowTest {
    /** The app with an empty log, once the library is seeded, on a screen of [size]. */
    private fun flow(size: Size = Size(1284f, 2778f), block: suspend ComposeUiTest.(AppGraph) -> Unit) {
        check(wallClock === Clock.System) { "a test left the clock pinned" }
        clearLeftOverLanguage()
        val graph = AppGraph(memoryDriver())
        try {
            runSkikoComposeUiTest(size, Density(3f)) {
                setContent { App(graph) }
                waitFor { graph.library().isNotEmpty() }
                block(graph)
            }
        } finally {
            runBlocking { graph.stop() }
        }
    }

    private fun AppGraph.library(): List<Exercise> = runBlocking { exercises.library().first() }

    private fun AppGraph.named(name: String) = library().filter { it.name.equals(name, ignoreCase = true) }

    private fun ComposeUiTest.shows(what: SemanticsMatcher) = onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.waitFor(condition: () -> Boolean) = waitUntil(timeoutMillis = 10_000, condition = condition)

    private fun ComposeUiTest.see(what: SemanticsMatcher) = waitFor { shows(what) }

    /** Taps the last node that matches: what is drawn last lies on top. */
    private fun ComposeUiTest.tap(what: SemanticsMatcher) {
        see(what)
        onAllNodes(what).onLast().performClick()
        waitForIdle()
    }

    // Not a text field that holds the same words, such as the search field after a search.
    private fun button(text: String) = hasText(text) and hasClickAction() and !hasSetTextAction()

    private suspend fun ComposeUiTest.tap(text: StringResource) = tap(button(getString(text)))

    private suspend fun ComposeUiTest.tapIcon(label: StringResource) = tap(hasContentDescription(getString(label)))

    private suspend fun inMenu(option: StringResource) = button(getString(option)) and hasAnyAncestor(hasTestTag("glass-menu"))

    /** Opens the form's pull-down [row] and picks [option]. */
    private suspend fun ComposeUiTest.choose(row: StringResource, option: StringResource) {
        tap(row)
        tap(inMenu(option))
        waitFor { !shows(hasTestTag("glass-menu")) }
    }

    /** The form's name field: its placeholder while empty finds it. */
    private suspend fun ComposeUiTest.typeName(name: String) {
        val field = hasText(getString(Res.string.exercise_name)) and hasSetTextAction()
        see(field)
        onNode(field).performTextReplacement(name)
        waitForIdle()
    }

    private suspend fun ComposeUiTest.save() = tap(button(getString(Res.string.save)) and isEnabled())

    /** Types into the library's search field, the only field once no form is open. */
    private fun ComposeUiTest.search(query: String) {
        waitFor { onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        onNode(hasSetTextAction()).performTextReplacement(query)
        waitForIdle()
    }

    private suspend fun ComposeUiTest.openLibrary() {
        tap(Res.string.tab_plan)
        tap(Res.string.library)
        see(button(Bench))
    }

    /** From the exercise's page to its form. */
    private suspend fun ComposeUiTest.openEdit() {
        tapIcon(Res.string.exercise_options)
        tap(inMenu(Res.string.edit))
        see(hasText(getString(Res.string.save)))
    }

    /** Taps a row that may lie below the form's fold. */
    private suspend fun ComposeUiTest.tapBelow(text: StringResource) {
        val row = button(getString(text))
        see(row)
        onNode(row).performScrollTo()
        tap(row)
    }

    @Test
    fun anExerciseCreatedInThePickerIsTickedAndAdded() = flow { graph ->
        tapIcon(Res.string.tab_start)
        tapIcon(Res.string.bubble_empty_desc)
        tap(Res.string.add_exercises)
        tap(Res.string.new_short)
        typeName(Plank)
        choose(Res.string.primary_muscle, Res.string.muscle_core)
        choose(Res.string.pattern, Res.string.pattern_core)
        choose(Res.string.equipment, Res.string.equipment_bodyweight)
        choose(Res.string.settings_type, Res.string.type_time)
        tapIcon(Res.string.per_side)
        save()
        see(hasText(getString(Res.string.created_by_you)))
        val line = listOf(Res.string.pattern_core, Res.string.equipment_bodyweight, Res.string.per_side_short).map { getString(it) }.joinToString(" · ")
        see(button(Plank) and hasText(line) and hasText(getString(Res.string.new_short)))
        tap(button(getString(Res.string.add_count, 1)))
        fun added() = runBlocking { graph.sessions.open().first()!!.exercises }
        waitFor { added().isNotEmpty() }
        val plank = added().single()
        assertEquals(Triple(Plank, ExerciseType.Time, true), Triple(plank.name, plank.type, plank.perSide))
    }

    @Test
    fun anExerciseCreatedAfterASearchWithoutAMatchStandsAlone() = flow {
        tapIcon(Res.string.tab_start)
        tapIcon(Res.string.bubble_empty_desc)
        tap(Res.string.add_exercises)
        search("zzzz")
        val none = hasText(getString(Res.string.no_match))
        see(none)
        tap(Res.string.new_short)
        typeName(Plank)
        choose(Res.string.primary_muscle, Res.string.muscle_core)
        save()
        see(button(Plank) and hasText(getString(Res.string.new_short)))
        assertEquals(false, shows(none))
    }

    @Test
    fun saveStaysOffForATakenName() = flow { graph ->
        openLibrary()
        tapIcon(Res.string.new_exercise)
        typeName("bench press bb")
        choose(Res.string.primary_muscle, Res.string.muscle_chest)
        see(hasText(getString(Res.string.name_taken, Bench)))
        onNode(button(getString(Res.string.save))).assertIsNotEnabled()
        assertEquals(listOf(Bench), graph.named(Bench).map { it.name })
    }

    @Test
    fun aTapOutsideAFilledFormAsksFirst() = flow { graph ->
        openLibrary()
        tapIcon(Res.string.new_exercise)
        typeName(Plank)
        val question = hasText(getString(Res.string.unsaved_question))
        val name = hasText(Plank) and hasSetTextAction()
        // The sheet starts 60 dp down; the form's window is the last root.
        fun tapOutside() {
            onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(centerX, 60f)) }
            see(question)
        }
        tapOutside()
        tap(Res.string.keep_editing)
        waitFor { !shows(question) }
        assertTrue(shows(name))
        tapOutside()
        tap(Res.string.discard_changes)
        val save = hasText(getString(Res.string.save))
        waitFor { !shows(name) && !shows(save) }
        assertEquals(emptyList(), graph.named(Plank))
    }

    @Test
    fun aTapOutsideTheInstructionsLeavesThem() = flow {
        openLibrary()
        tapIcon(Res.string.new_exercise)
        val instructions = hasText(getString(Res.string.instructions_hint)) and hasSetTextAction()
        val title = hasText(getString(Res.string.instructions)) and !hasClickAction()
        val perSide = hasContentDescription(getString(Res.string.per_side))
        val lb = button(getString(Res.string.unit_lb))
        see(instructions)
        fun scrollAndTap(what: SemanticsMatcher) {
            onNode(what).performScrollTo()
            tap(what)
        }
        val stuck = listOf<Pair<String, suspend () -> Unit>>(
            "the group's title" to { onNode(title).performTouchInput { click() }; waitForIdle() },
            "a pull-down row" to { choose(Res.string.primary_muscle, Res.string.muscle_core) },
            "the Per side switch" to { scrollAndTap(perSide) },
            "a Unit segment" to { scrollAndTap(lb) },
        ).filter { (_, tapOutside) ->
            // Or the field takes this tap and the round before's for a double tap, which does not focus it.
            mainClock.advanceTimeBy(1_000)
            scrollAndTap(instructions)
            onNode(instructions and isFocused()).assertExists()
            tapOutside()
            shows(instructions and isFocused())
        }.map { it.first }
        assertEquals(emptyList(), stuck, "taps that left the instructions focused")
        assertTrue(shows(button(getString(Res.string.primary_muscle)) and hasText(getString(Res.string.muscle_core))))
        assertTrue(shows(perSide and isOn()) && shows(lb and isSelected()))
    }

    /** On the boards' 390 pt, in English, with the three muscles the built-in exercises combine most. */
    @Test
    fun threeSecondaryMusclesShowWhole() = inEnglish {
        flow(Size(1170f, 2532f)) {
            openLibrary()
            tapIcon(Res.string.new_exercise)
            tap(Res.string.secondary_muscles)
            for (m in listOf(Res.string.muscle_hamstrings, Res.string.muscle_glutes, Res.string.muscle_core)) tap(m)
            tap(Res.string.done)
            val value = hasText("Hamstrings, Glutes, Core")
            val (width, room) = drawnWidthAndRoom(onNode(value, useUnmergedTree = true).fetchSemanticsNode())
            assertTrue(width < room, "drawn $width px of $room px")
        }
    }

    @Test
    fun anArchivedExerciseIsFoundBySearchAndRestored() = flow { graph ->
        openLibrary()
        search(Bench)
        tap(button(Bench))
        openEdit()
        tapBelow(Res.string.archive)
        val card = hasText(getString(Res.string.archived_hidden))
        see(card)
        assertTrue(graph.named(Bench).single().archived)
        tap(hasTestTag("back"))
        search("")
        // The row that comes after it by name: the list is there, and lacks it.
        waitFor { shows(button("Bench Press DB")) && !shows(button(Bench)) }
        search(Bench)
        tap(button(Bench) and hasText(getString(Res.string.archived)))
        tap(Res.string.restore)
        waitFor { !shows(card) }
        assertEquals(false, graph.named(Bench).single().archived)
        tap(hasTestTag("back"))
        search("")
        see(button(Bench))
    }

    @Test
    fun aSearchInThePickerLeavesOutAnArchivedExercise() = flow { graph ->
        graph.exercises.setArchived(graph.named(Bench).single().id, true)
        tapIcon(Res.string.tab_start)
        tapIcon(Res.string.bubble_empty_desc)
        tap(Res.string.add_exercises)
        see(button("Bench Press DB"))
        search(Bench)
        // Its name holds the search's words, and it stands too far down to show before the search.
        see(button("Close Grip Bench Press BB"))
        assertEquals(false, shows(button(Bench)))
    }

    /** A second page would stay, empty, after the exercise is deleted from the first. */
    @Test
    fun twoTapsOnARowOpenOneExercise() = flow {
        openLibrary()
        waitForIdle()
        mainClock.autoAdvance = false
        onNode(button(Bench)).performTouchInput { click(); click() }
        mainClock.autoAdvance = true
        tap(hasTestTag("back") and hasText(getString(Res.string.library)))
        // The library's own back label: from a second page it would read "Library" again.
        see(hasTestTag("back") and hasText(getString(Res.string.tab_plan)))
    }

    @Test
    fun anUnusedExerciseIsDeletedAfterAsking() = flow { graph ->
        openLibrary()
        tapIcon(Res.string.new_exercise)
        typeName(Plank)
        choose(Res.string.primary_muscle, Res.string.muscle_core)
        save()
        waitFor { graph.named(Plank).isNotEmpty() }
        search(Plank)
        tap(button(Plank))
        openEdit()
        tapBelow(Res.string.delete_exercise)
        assertEquals(1, graph.named(Plank).size)
        tap(button(getString(Res.string.delete)) and hasAnyAncestor(hasTestTag("glass-alert")))
        see(hasTestTag("back") and hasText(getString(Res.string.tab_plan)))
        see(hasText(getString(Res.string.no_match)))
        assertEquals(emptyList(), graph.named(Plank))
    }
}

private const val Bench = "Bench Press BB"
private const val Plank = "Copenhagen Plank"

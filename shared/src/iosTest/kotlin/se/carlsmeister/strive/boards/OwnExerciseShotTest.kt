package se.carlsmeister.strive.boards

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.flows.clickLabel
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.back_to_workout
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.equipment_bodyweight
import strive.shared.generated.resources.exercise_library
import strive.shared.generated.resources.exercise_name
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.instructions_hint
import strive.shared.generated.resources.muscle_chest
import strive.shared.generated.resources.muscle_core
import strive.shared.generated.resources.muscle_glutes
import strive.shared.generated.resources.muscle_shoulders
import strive.shared.generated.resources.new_exercise
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.pattern
import strive.shared.generated.resources.pattern_core
import strive.shared.generated.resources.per_side
import strive.shared.generated.resources.primary_muscle
import strive.shared.generated.resources.save
import strive.shared.generated.resources.secondary_muscles
import strive.shared.generated.resources.settings_type
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.type_bodyweight_reps
import strive.shared.generated.resources.type_time
import kotlin.test.Test

/** The boards of own and edited exercises (#60, part 1), shot from Carl's sample data into [BOARD_SHOTS]. */
@OptIn(ExperimentalTestApi::class)
class OwnExerciseShotTest {
    /** The form as the library's + opens it. */
    @Test
    fun ex09EmptyInDarkAndDarkHc() = libraryBoard("EX-09-empty", waitFor = "Shown every time you do it") { tapIcon(Res.string.new_exercise) }

    /** Copenhagen Plank filled in. Shoulders and Glutes stand in for the board's Hip adductors and Obliques, which the app lacks. */
    @Test
    fun ex09FilledInDarkAndDarkHc() = libraryBoard("EX-09-filled", waitFor = "Shoulders, Glutes") {
        tapIcon(Res.string.new_exercise)
        fillInPlank()
    }

    /** The Secondary list with the same two ticked. */
    @Test
    fun ex09MusclesInDarkAndDarkHc() = libraryBoard("EX-09-muscles", waitFor = "Core is the primary muscle.") {
        tapIcon(Res.string.new_exercise)
        fillInMovement()
        tickSecondary()
    }

    /** Bodyweight × reps chosen, and Type's menu open again. */
    @Test
    fun ex09MenuInDarkAndDarkHc() = libraryBoard("EX-09-menu", waitFor = "Reps only") {
        tapIcon(Res.string.new_exercise)
        fillInMovement()
        choose(Res.string.settings_type, Res.string.type_bodyweight_reps)
        tap(Res.string.settings_type)
    }

    /** EX-09-filled over the picker, from its New. */
    @Test
    fun ex09PickerInDarkAndDarkHc() = pickerBoard("EX-09-picker", waitFor = "Shoulders, Glutes")

    /** Back in the picker after EX-09-picker's Save. */
    @Test
    fun ex03CreatedInDarkAndDarkHc() = pickerBoard("EX-03-created", waitFor = "Created by you") { tap(Res.string.save) }

    /** Bench Press BB with the 8 sets of the two finished Push A, the form scrolled to its locked Type, where the board has it. */
    @Test
    fun ex10UsedInDarkAndDarkHc() = libraryBoard("EX-10-used", waitFor = "Locked: 8 sets are logged with it.", fill = { SampleData.history(it) }) {
        openExercise("Bench Press BB")
        openEditAtType()
    }

    /** Copenhagen Plank, in no workout, the form scrolled as EX-10-used's: Type can be changed, and Delete exercise shows. */
    @Test
    fun ex10UnusedInDarkAndDarkHc() = libraryBoard(
        "EX-10-unused", waitFor = "Copenhagen Plank is in no workout, so it can be deleted.", fill = { it.exercises.create(Plank, swedish = false)!! },
    ) {
        openExercise(Plank.name)
        openEditAtType()
    }

    /** An own exercise called Bench Press, archived, so only a search finds it. */
    @Test
    fun ex10ArchivedInDarkAndDarkHc() = libraryBoard(
        "EX-10-archived", waitFor = "No illustration yet.",
        fill = {
            val bench = ExerciseDraft("Bench Press", Muscle.Chest, listOf(Muscle.Triceps, Muscle.Shoulders), "Horisontell press", "Skivstång", bar = 20.0)
            it.exercises.setArchived(it.exercises.create(bench, swedish = false)!!, true)
        },
    ) { openExercise("Bench Press") }
}

/** The boards' Copenhagen Plank, but for its secondary muscles. */
private val Plank = ExerciseDraft(
    "Copenhagen Plank", Muscle.Core, listOf(Muscle.Shoulders, Muscle.Glutes), "Bål", "Kroppsvikt", ExerciseType.Time, perSide = true,
    steps = "Lie on your side, top leg on a bench, bottom leg free.\nLift your hips until your body is straight.\nHold, then switch sides.",
)

/** The library from Plan after [fill], with today's workout discarded, or ended as [end] does. Then [arrange]. */
@OptIn(ExperimentalTestApi::class)
internal fun libraryBoard(
    id: String, waitFor: String, fill: suspend (AppGraph) -> Unit = {}, end: suspend (AppGraph) -> Unit = { it.sessions.discard(today(it).id) },
    arrange: suspend ComposeUiTest.() -> Unit,
) = boardShots(id, DarkModes, waitFor, arrange = { graph ->
    fill(graph)
    endToday(graph, end)
    tap(Res.string.tab_plan)
    tap(Res.string.exercise_library)
    val chest = hasText(getString(Res.string.muscle_chest))
    waitUntil("the library's list", 10_000) { onAllNodes(chest).fetchSemanticsNodes().isNotEmpty() }
    arrange()
}) { ShellBoard() }

/** Ends today's workout and waits for its bar to go: no board of the library has one, and a new workout is opened from its own. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.endToday(graph: AppGraph, end: suspend (AppGraph) -> Unit) {
    end(graph)
    val bar = clickLabel(getString(Res.string.back_to_workout))
    waitUntil("the workout's bar to go", 10_000) { onAllNodes(bar).fetchSemanticsNodes().isEmpty() }
}

/** Copenhagen Plank filled in over the picker of the open Push A, then [arrange]. */
@OptIn(ExperimentalTestApi::class)
private fun pickerBoard(id: String, waitFor: String, arrange: suspend ComposeUiTest.() -> Unit = {}) =
    boardShots(id, DarkModes, waitFor, arrange = { graph ->
        openTheWorkout()
        graph.toasts.dismiss()
        openPicker()
        tap(Res.string.new_short)
        fillInPlank()
        arrange()
    }) { ShellBoard() }

/** From the open workout to its picker, until the list is there and the workout, which has a list too, is gone from under it. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openPicker() {
    onNode(hasScrollToIndexAction()).performScrollToKey("end")
    waitForIdle()
    tap(Res.string.add_exercises)
    val chest = hasText(getString(Res.string.muscle_chest))
    val finish = hasText(getString(Res.string.finish))
    waitUntil("the picker's list", 10_000) { onAllNodes(chest).fetchSemanticsNodes().isNotEmpty() && onAllNodes(finish).fetchSemanticsNodes().isEmpty() }
}

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.fillInPlank() {
    fillInMovement()
    tickSecondary()
    tap(Res.string.done)
    choose(Res.string.settings_type, Res.string.type_time)
    tapIcon(Res.string.per_side)
    write(hasText(getString(Res.string.instructions_hint)) and hasSetTextAction(), Plank.steps)
}

/** Copenhagen Plank's name, primary muscle, pattern and equipment. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.fillInMovement() {
    write(hasText(getString(Res.string.exercise_name)) and hasSetTextAction(), Plank.name)
    choose(Res.string.primary_muscle, Res.string.muscle_core)
    choose(Res.string.pattern, Res.string.pattern_core)
    choose(Res.string.equipment, Res.string.equipment_bodyweight)
}

/** Opens the Secondary list and ticks Shoulders and Glutes. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.tickSecondary() {
    tap(Res.string.secondary_muscles)
    tap(Res.string.muscle_shoulders)
    tap(Res.string.muscle_glutes)
}

/** Opens the form's pull-down [row] and picks [option]. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.choose(row: StringResource, option: StringResource) {
    tap(row)
    val menu = hasTestTag("glass-menu")
    onNode(hasText(getString(option)) and hasAnyAncestor(menu)).performClick()
    waitUntil("the menu to close", 10_000) { onAllNodes(menu).fetchSemanticsNodes().isEmpty() }
}

/** Sets the [field]'s text through its own action, which does not focus it: no board draws a focused field. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.write(field: SemanticsMatcher, text: String) {
    waitUntil("the field", 10_000) { onAllNodes(field).fetchSemanticsNodes().isNotEmpty() }
    onNode(field).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tapIcon(label: StringResource) {
    val icon = hasContentDescription(getString(label))
    waitUntil("the icon to tap", 10_000) { onAllNodes(icon).fetchSemanticsNodes().isNotEmpty() }
    onNode(icon).performClick()
    waitForIdle()
}

/** Searches the library for [name] and opens its page. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openExercise(name: String) {
    write(hasSetTextAction(), name)
    val row = hasText(name) and hasClickAction() and !hasSetTextAction()
    waitUntil("$name's row", 10_000) { onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
    onNode(row).performClick()
    val options = hasContentDescription(getString(Res.string.exercise_options))
    waitUntil("$name's page", 10_000) { onAllNodes(options).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
}

/**
 * From an exercise's page to its form, scrolled until the Type row starts 253 pt down the screen, as on both EX-10 boards. First the last
 * group has to be there, which waits for a read: without it the form may be too short to scroll that far.
 */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openEditAtType() {
    tapIcon(Res.string.exercise_options)
    tap(Res.string.edit)
    val footnote = hasText("in no workout", substring = true)
    waitUntil("the form's last group", 10_000) { onAllNodes(footnote).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
    // The form and not its instructions, which scroll too.
    val form = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(footnote)
    // The row's text, 12 pt into the row: a locked row is no node of its own. The page behind the form says Type too.
    val type = onNode(hasText(getString(Res.string.settings_type)) and hasAnyAncestor(form), useUnmergedTree = true)
    val by = type.fetchSemanticsNode().positionInRoot.y - (253 + 12) * 3
    onNode(form).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
    waitForIdle()
}

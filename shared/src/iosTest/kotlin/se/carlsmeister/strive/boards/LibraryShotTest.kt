package se.carlsmeister.strive.boards

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.draft
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.flows.search
import se.carlsmeister.strive.workout.now
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.chip_mobility
import strive.shared.generated.resources.done
import strive.shared.generated.resources.equipment_dumbbells
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.filter
import strive.shared.generated.resources.mark_no
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.pattern_vertical_pull
import strive.shared.generated.resources.save
import strive.shared.generated.resources.sort
import strive.shared.generated.resources.swap
import strive.shared.generated.resources.workout
import kotlin.test.Test

/**
 * The boards of the library, its filter, the picker and the Swap list (#60, part 2), shot from Carl's sample data into [BOARD_SHOTS] with
 * today's Push A finished, as their last performances have it. EX-03-created is in [OwnExerciseShotTest].
 */
@OptIn(ExperimentalTestApi::class)
class LibraryShotTest {
    @Test
    fun ex01InDarkAndDarkHc() = finishedBoard("EX-01", waitFor = "82.5 × 8")

    @Test
    fun ex01SortInDarkAndDarkHc() = finishedBoard("EX-01-sort", waitFor = "Sort by") { tapIcon(Res.string.sort) }

    @Test
    fun ex01SearchInDarkAndDarkHc() = finishedBoard("EX-01-search", waitFor = "exercises match, names and aliases") { search("row") }

    /** The seed's Zercher Squat deleted first: the search would find it, archived or not. */
    @Test
    fun ex01NomatchInDarkAndDarkHc() = finishedBoard(
        "EX-01-nomatch", waitFor = "Create “zercher”", fill = { check(it.exercises.delete(exerciseId(it, "Zercher Squat"))) },
    ) { search("zercher") }

    @Test
    fun ex01ChipInDarkAndDarkHc() = finishedBoard("EX-01-chip", waitFor = "Pullover DB") { tapChip(Res.string.pattern_vertical_pull, scrolled = 300) }

    @Test
    fun ex01MobilityInDarkAndDarkHc() =
        finishedBoard("EX-01-mobility", waitFor = "Behind Head Chest Stretch") { tapChip(Res.string.chip_mobility, scrolled = 1240) }

    /** Dumbbells ticked in the sheet, and the sheet closed. */
    @Test
    fun ex01FilterInDarkAndDarkHc() = finishedBoard("EX-01-filter", waitFor = "Decline Bench Press DB") {
        tapIcon(Res.string.filter)
        tap(Res.string.equipment_dumbbells)
        tap(Res.string.done)
    }

    @Test
    fun ex02NoneInDarkAndDarkHc() = finishedBoard("EX-02-none", waitFor = "No is hidden until you tick it.") { tapIcon(Res.string.filter) }

    @Test
    fun ex02DbInDarkAndDarkHc() = finishedBoard("EX-02-db", waitFor = "Decline Bench Press DB") {
        tapIcon(Res.string.filter)
        tap(Res.string.equipment_dumbbells)
    }

    /** No ticked. Behind the sheet the end of Back stands over Shoulders, whose first row is where the board has its first. */
    @Test
    fun ex02NoInDarkAndDarkHc() = finishedBoard("EX-02-no", waitFor = "Alternating Shoulder Press") {
        tapIcon(Res.string.filter)
        tap(Res.string.mark_no)
        onNode(ExerciseList).performScrollToKey("shoulders")
        placeRow("Alternating Press", 279)
    }

    @Test
    fun ex03NoneInDarkAndDarkHc() = addBoard("EX-03-none", waitFor = "82.5 × 8")

    /** Incline Press DB ticked, the list back at its top. */
    @Test
    fun ex03OneInDarkAndDarkHc() = addBoard("EX-03-one", waitFor = "A superset needs two exercises") {
        tick("Incline Press DB")
        onNode(ExerciseList).performScrollToIndex(0)
    }

    /** Lateral Raise DB ticked too, under Shoulders, its row where the board has it. */
    @Test
    fun ex03TwoInDarkAndDarkHc() = addBoard("EX-03-two", waitFor = "Superset (2)") {
        tick("Incline Press DB")
        tick("Lateral Raise DB")
        placeRow("Lateral Raise DB", 510)
    }

    /** Copenhagen Plank made from New, which ticks it, then searched for by "plank". */
    @Test
    fun ex03SearchInDarkAndDarkHc() = addBoard("EX-03-search", waitFor = "Side Plank") {
        tap(Res.string.new_short)
        fillInPlank()
        tap(Res.string.save)
        search("plank")
    }

    /** Chest Press Machine set as Bench Press BB's alternative. */
    @Test
    fun ex04InDarkAndDarkHc() = swapBoard("EX-04", waitFor = "Alternatives", "Bench Press BB", "Lateral Raise DB") { graph ->
        val machine = exerciseId(graph, "Chest Press Machine")
        graph.edit("Bench Press BB") { copy(alternativeId = machine) }
    }

    /** Lateral Raise DB without its pattern: with one it always has alternatives. Alone in the workout, as only the exercise in focus has a ⋯. */
    @Test
    fun ex04NoneInDarkAndDarkHc() = swapBoard("EX-04-none", waitFor = "No alternatives to show.", "Lateral Raise DB") { graph ->
        graph.edit("Lateral Raise DB") { copy(pattern = "", alternativeId = null) }
    }
}

/** The exercises, and not the chips over them, which scroll too. */
internal val ExerciseList = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

private fun rowOf(name: String) = hasText(name) and hasClickAction()

/** The library over weeks 45 and 44 and today's Push A, finished, after [fill]. Then [arrange]. */
@OptIn(ExperimentalTestApi::class)
private fun finishedBoard(id: String, waitFor: String, fill: suspend (AppGraph) -> Unit = {}, arrange: suspend ComposeUiTest.() -> Unit = {}) =
    libraryBoard(id, waitFor, fill = { SampleData.history(it); fill(it) }, end = { SampleData.finishToday(it, today(it).id) }, arrange = arrange)

/** The log of [finishedBoard] after [fill], and a new workout of [names] open, none of its sets logged. Then [arrange]. */
@OptIn(ExperimentalTestApi::class)
private fun newWorkoutBoard(
    id: String, waitFor: String, names: List<String>, fill: suspend (AppGraph) -> Unit = {}, arrange: suspend ComposeUiTest.() -> Unit,
) = boardShots(id, DarkModes, waitFor, arrange = { graph ->
    SampleData.history(graph)
    fill(graph)
    endToday(graph) { SampleData.finishToday(it, today(it).id) }
    graph.sessions.add(graph.sessions.start(getString(Res.string.workout), now()), names.map { exerciseId(graph, it) })
    openTheWorkout()
    arrange()
}) { ShellBoard() }

/** The picker of a [newWorkoutBoard]. */
@OptIn(ExperimentalTestApi::class)
private fun addBoard(id: String, waitFor: String, arrange: suspend ComposeUiTest.() -> Unit = {}) =
    newWorkoutBoard(id, waitFor, listOf("Bench Press BB", "Lateral Raise DB")) {
        openPicker()
        arrange()
    }

/** The Swap list for the first of [names], from its ⋯ in a [newWorkoutBoard]. */
@OptIn(ExperimentalTestApi::class)
private fun swapBoard(id: String, waitFor: String, vararg names: String, fill: suspend (AppGraph) -> Unit) =
    newWorkoutBoard(id, waitFor, names.toList(), fill) {
        tapIcon(Res.string.exercise_options)
        tap(Res.string.swap)
    }

/** Saves the exercise [name] as [change] leaves its form. */
private suspend fun AppGraph.edit(name: String, change: ExerciseDraft.() -> ExerciseDraft) {
    val exercise = exercises.byId(exerciseId(this, name)).first()!!
    check(exercises.update(exercise.id, exercise.draft(swedish = false).change(), swedish = false))
}

/** Taps [chip] with the row of chips [scrolled] pt, as far as its board has it, or to the row's end. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.tapChip(chip: StringResource, scrolled: Int) {
    val chips = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
    onNode(chips).performSemanticsAction(SemanticsActions.ScrollBy) { it(scrolled * 3f, 0f) }
    waitForIdle()
    tap(chip)
}

/** Scrolls the list until [name]'s row, already in it, starts [y] pt down the screen. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.placeRow(name: String, y: Int) {
    val by = onNode(rowOf(name)).fetchSemanticsNode().positionInRoot.y - y * 3
    onNode(ExerciseList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
}

/** Ticks [name]'s row in the picker through the row's own action, as its bar or a heading may lie over it. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.tick(name: String) {
    onNode(ExerciseList).performScrollToNode(rowOf(name))
    onNode(rowOf(name)).performSemanticsAction(SemanticsActions.OnClick)
    waitForIdle()
}

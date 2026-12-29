package se.carlsmeister.strive.boards

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.LocalFiles
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.TemplateChange
import se.carlsmeister.strive.data.TemplateUpdate
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.flows.pick
import se.carlsmeister.strive.flows.shows
import se.carlsmeister.strive.flows.tap
import se.carlsmeister.strive.flows.waitFor
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.archive
import strive.shared.generated.resources.bubble_from_template
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.done
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.show_archived
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.templates_options
import kotlin.test.Test

/** The boards of templates, part 2 (#44), shot from Carl's sample data into [BOARD_SHOTS]. PL-03-share is the system's sheet. */
@OptIn(ExperimentalTestApi::class)
class TemplateActionShotTest {
    /** Without the board's Edit (#61). */
    @Test
    fun pl03MenuInDarkAndDarkHc() = templateBoard("PL-03-menu", waitFor = "Duplicate") {
        tap(Res.string.tab_plan)
        openOptions("Push A")
    }

    @Test
    fun pl03DeleteInDarkAndDarkHc() = templateBoard("PL-03-delete", waitFor = "Delete Push A?") {
        tap(Res.string.tab_plan)
        openOptions("Push A")
        pick(Res.string.delete)
    }

    /** Once the card has left the row, as its toast can come first. */
    @Test
    fun pl03ArchivedInDarkAndDarkHc() = templateBoard("PL-03-archived", waitFor = "Push A archived") {
        tap(Res.string.tab_plan)
        openOptions("Push A")
        pick(Res.string.archive)
        val card = options("Push A")
        waitFor { !shows(card) }
    }

    @Test
    fun pl07ListInDarkAndDarkHc() = templateBoard("PL-07-list", waitFor = "Restore", fill = { SampleData.helkropp(it) }) {
        openArchived()
        openOptions("Helkropp")
    }

    @Test
    fun pl07EmptyInDarkAndDarkHc() = templateBoard("PL-07-empty", waitFor = "No archived templates") { openArchived() }

    /** Without Armar, the sample's fifth template. */
    @Test
    fun sh04FourInDarkAndDarkHc() = templateBoard("SH-04-four", waitFor = "Mon 2 Nov", fill = { archive(it, "Armar") }) { openGrid() }

    /** The sample's five and the board's other five, done on the board's dates; for its two "Aug", 20 and 13 August. */
    @Test
    fun sh04ManyInDarkAndDarkHc() = templateBoard("SH-04-many", waitFor = "Thu 13 Aug",
        fill = { graph ->
            val plan = listOf(PlannedExercise(exerciseId(graph, "Bench Press BB"), listOf(PlannedSet(reps = 8..8, weight = 60.0))))
            for ((name, done) in listOf(
                "Pull B" to at(10, 14, 18), "Ben B" to at(10, 8, 18), "Rörlighet" to at(9, 14, 18), "Core" to at(8, 20, 18), "Push C" to at(8, 13, 18),
            )) {
                val workout = graph.templates.start(graph.templates.create(name, "", plan), done)!!
                graph.sessions.finish(workout, Finish.LogAsTheyStand, done)
            }
        },
    ) { openGrid() }

    /** Every template archived: Start's two bubbles, where the board has a grid with Create template (#61). */
    @Test
    fun sh04NoneInDarkAndDarkHc() = templateBoard("SH-04-none", waitFor = "Empty",
        fill = { graph -> archive(graph, *graph.templates.all().first().map { it.name }.toTypedArray()) }) { tapIcon(Res.string.tab_start) }

    @Test
    fun wo22OneInDarkAndDarkHc() = updateBoard("WO-22-one", TemplateChange.Rest("Incline Press DB", 90, 120))

    @Test
    fun wo22SeveralInDarkAndDarkHc() = updateBoard("WO-22-several",
        TemplateChange.Added("Tricep Dips"), TemplateChange.Removed("Tricep Pushdown"), TemplateChange.Rest("Incline Press DB", 90, 120))
}

/** The app over the history of weeks 45 and 44 and what [fill] adds, with no workout open and the phone's share sheet at hand, then [arrange]. */
@OptIn(ExperimentalTestApi::class)
private fun templateBoard(id: String, waitFor: String, fill: suspend (AppGraph) -> Unit = {}, arrange: suspend ComposeUiTest.(AppGraph) -> Unit) =
    boardShots(id, DarkModes, waitFor,
        load = { graph ->
            graph.sessions.discard(SampleData.load(graph))
            SampleData.history(graph)
            fill(graph)
        },
        arrange = arrange,
    ) { CompositionLocalProvider(LocalFiles provides NoFiles) { ShellBoard() } }

/** Done on today's finished Push A, which asks about [changes]: the board's own, as the sample's Push A already has Tricep Dips. */
@OptIn(ExperimentalTestApi::class)
private fun updateBoard(id: String, vararg changes: TemplateChange) = summaryBoard(id, waitFor = "Weights are not changed.",
    update = TemplateUpdate(0, "Push A", changes.toList(), exercises = emptyList())) { tap(Res.string.done) }

private suspend fun archive(graph: AppGraph, vararg names: String) =
    graph.templates.all().first().filter { it.name in names }.forEach { graph.templates.setArchived(it.id, true) }

private suspend fun options(template: String) = hasContentDescription(getString(Res.string.options_for, template))

@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openOptions(template: String) = tap(options(template))

/** Plan's archived templates, from the heading's ⋯. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openArchived() {
    tap(Res.string.tab_plan)
    tapIcon(Res.string.templates_options)
    pick(Res.string.show_archived)
}

/** Start's templates. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.openGrid() {
    tapIcon(Res.string.tab_start)
    tapIcon(Res.string.bubble_from_template)
}

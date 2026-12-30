package se.carlsmeister.strive.flows

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.navigationevent.DirectNavigationEventInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.boards.openTheWorkout
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.PlannedExercise
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.plan.draft
import se.carlsmeister.strive.workout.now
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.aim_cell
import strive.shared.generated.resources.back_to_workout
import strive.shared.generated.resources.bubble_from_template
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.col_reps
import strive.shared.generated.resources.create_template
import strive.shared.generated.resources.cue
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_template
import strive.shared.generated.resources.discard_changes
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.field_metres
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.keep_editing
import strive.shared.generated.resources.kind_drop
import strive.shared.generated.resources.minimise
import strive.shared.generated.resources.move_up
import strive.shared.generated.resources.new_template
import strive.shared.generated.resources.next
import strive.shared.generated.resources.off_script
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.remove_exercise
import strive.shared.generated.resources.rename
import strive.shared.generated.resources.reorder_named
import strive.shared.generated.resources.rest_change
import strive.shared.generated.resources.same_for_rest
import strive.shared.generated.resources.save
import strive.shared.generated.resources.save_as_template
import strive.shared.generated.resources.save_as_template_body
import strive.shared.generated.resources.set_type
import strive.shared.generated.resources.start_run
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.template_created
import strive.shared.generated.resources.template_empty
import strive.shared.generated.resources.template_name_options
import strive.shared.generated.resources.template_saved
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private const val Overhead = "Overhead Press BB"

/** The template editor (#61, PL-05 and PL-06): the ways in and out, and what it leaves in the log, through the real screens. */
@OptIn(ExperimentalTestApi::class)
class TemplateEditorFlowTest {
    private val aim = PlannedSet(reps = 6..8, rir = 2..3)

    /** The template [name] of [sets] of each of [exercises]. */
    private suspend fun AppGraph.template(name: String, vararg exercises: String, sets: List<PlannedSet> = listOf(aim)) =
        templates.create(name, "", exercises.map { PlannedExercise(named(it).single().id, sets) })

    private fun AppGraph.templates(): List<Template> = runBlocking { templates.all().first() }

    /** The template [name]'s card on Plan, and not the bar of a workout of the same name. */
    private fun card(name: String) = hasText(name) and hasText("exercise", substring = true) and hasClickAction()

    /** Opens the editor on the template [name] from its card, and waits until the template is read. */
    private suspend fun ComposeUiTest.edit(name: String) {
        tap(Res.string.tab_plan)
        openOptions(name)
        pick(Res.string.edit)
        see(button(getString(Res.string.delete_template)))
    }

    /** Renames the template in the editor, a change that is not saved. */
    private suspend fun ComposeUiTest.renameTo(name: String) {
        tapIcon(Res.string.template_name_options)
        pick(Res.string.rename)
        search(name)
        tap(Res.string.save)
        waitFor { !shows(hasSetTextAction()) }
        see(hasText(name))
    }

    /** From the editor on a new template: names it and adds [exercises] from the picker. */
    private suspend fun ComposeUiTest.build(name: String, vararg exercises: String) {
        search(name)
        tap(Res.string.add_exercises)
        // The name's field first leaves with the editor.
        waitFor { !shows(hasSetTextAction() and hasText(name)) }
        for (exercise in exercises) {
            search(exercise)
            tap(button(exercise))
        }
        tap(button(getString(Res.string.add_count, exercises.size)))
        see(hasContentDescription(getString(Res.string.options_for, exercises.last())))
    }

    /** Taps what [label] describes in the editor, scrolled into view. */
    private fun ComposeUiTest.tapIn(label: String) {
        val what = hasContentDescription(label)
        see(what)
        onNode(what).performScrollTo()
        tap(what)
    }

    /** Opens the keypad on [exercise]'s first set. */
    private suspend fun ComposeUiTest.openCell(column: StringResource, exercise: String) =
        tapIn(getString(Res.string.aim_cell, getString(column), exercise, "1"))

    private fun ComposeUiTest.keys(keys: String) = keys.forEach { tap(hasTestTag("key-$it")) }

    /** Logs every set of the open workout, which is on screen in English, and finishes it. */
    private suspend fun ComposeUiTest.logAllAndFinish(graph: AppGraph) {
        val sets = graph.sessions.open().first()!!.exercises.flatMap { it.sets }
        for (set in sets) graph.sessions.saveSet(set.copy(weight = 80.0, reps = 8, rir = 2, done = true))
        see(hasText("${sets.size} of ${sets.size} sets", substring = true))
        tap(Res.string.finish)
    }

    @Test
    fun aTemplateIsBuiltFromNothing() = on9November { graph ->
        graph.toastHoldMillis = Long.MAX_VALUE // so a slow machine cannot miss the toast
        tap(Res.string.tab_plan)
        tapIcon(Res.string.new_template)
        build("Axlar", Overhead, "Lateral Raise DB")
        openCell(Res.string.col_reps, Overhead)
        keys("8–10")
        tap(Res.string.next)
        keys("2")
        tap(Res.string.same_for_rest)
        tap(Res.string.done)
        see(hasText("Axlar") and hasText("2 exercises · 6 sets") and hasText("Never done") and hasClickAction())
        see(hasText(getString(Res.string.template_created, "Axlar")))
        val made = graph.templates().single()
        assertEquals(listOf(Overhead, "Lateral Raise DB"), made.exercises.map { it.name })
        assertEquals(List(3) { PlannedSet(reps = 8..10, rir = 2..2) }, made.exercises.first().plan.sets)
    }

    /** Goes in by [way], sees the editor by [mark], and cancels out. */
    private suspend fun ComposeUiTest.opens(mark: StringResource, way: suspend () -> Unit) {
        val editor = hasText(getString(mark))
        way()
        see(editor)
        tap(Res.string.cancel)
        waitFor { !shows(editor) }
    }

    /** Deleted from the editor over its preview, the template takes both along, and the last way in is from Plan again. */
    @Test
    fun everyWayInOpensTheEditor() {
        val new = Res.string.template_empty
        val old = Res.string.delete_template
        on9November {
            tap(Res.string.tab_plan)
            opens(new) { tapIcon(Res.string.new_template) }
            opens(new) { tap(Res.string.create_template) }
            opens(new) {
                tapIcon(Res.string.tab_start)
                tapIcon(Res.string.create_template)
            }
            opens(new) {
                tapIcon(Res.string.tab_start)
                tapIcon(Res.string.bubble_from_template)
                val run = getString(Res.string.start_run)
                waitFor { !shows(hasContentDescription(run)) } // Start's own Create goes with it
                tapIcon(Res.string.create_template)
            }
        }
        // So low that Plan scrolls its title away.
        flow(size = Size(1284f, 1200f)) {
            tap(Res.string.tab_plan)
            val plus = hasContentDescription(getString(Res.string.new_template))
            see(plus)
            opens(new) {
                onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                    .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
                waitFor { onAllNodes(plus).fetchSemanticsNodes().size == 2 }
                tap(plus)
            }
        }
        sample { graph, _ ->
            tap(Res.string.tab_plan)
            opens(old) {
                openOptions("Push A")
                pick(Res.string.edit)
            }
            openPreview()
            opens(old) {
                openOptions("Push A")
                pick(Res.string.edit)
            }
            opens(old) { tap(Res.string.edit) }
            tap(Res.string.edit)
            tapBelow(old)
            tap(Res.string.delete)
            val start = button(getString(Res.string.start_template))
            val row = hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
            waitFor { !shows(start) && shows(row) && !shows(PushACard) && graph.templates().none { it.name == "Push A" } }
            opens(new) {
                onNode(row).performScrollToIndex(graph.templates().count { !it.archived })
                tap(Res.string.new_template)
            }
        }
    }

    @Test
    fun cancelAsksOnlyWithChanges() {
        val back = DirectNavigationEventInput()
        inEnglish {
            flow(back = back) { graph ->
                graph.template("Push A", Bench)
                val before = graph.templates()
                val editor = button(getString(Res.string.delete_template))
                val keep = button(getString(Res.string.keep_editing))
                val ways = listOf<suspend () -> Unit>({ tap(Res.string.cancel) }, { runOnIdle { back.backCompleted() } })
                for (leave in ways) {
                    edit("Push A")
                    leave()
                    waitFor { !shows(editor) }
                    assertEquals(false, shows(keep))

                    edit("Push A")
                    renameTo("Push B")
                    leave()
                    tap(keep)
                    waitFor { !shows(keep) }
                    assertEquals(true, shows(editor) && shows(hasText("Push B")))
                    leave()
                    tap(Res.string.discard_changes)
                    waitFor { !shows(editor) }
                    see(card("Push A"))
                    assertEquals(before, graph.templates())
                }
            }
        }
    }

    @Test
    fun aSledPushGetsItsMetresAndTime() = on9November { graph ->
        graph.template("Sled day", "Sled Push", sets = List(2) { PlannedSet() })
        edit("Sled day")
        openCell(Res.string.field_metres, "Sled Push")
        keys("40")
        tap(Res.string.next)
        keys("130")
        tap(Res.string.same_for_rest)
        tap(Res.string.done)
        waitFor { graph.templates().single().exercises.single().plan.sets == List(2) { PlannedSet(metres = 40.0, seconds = 90) } }
        tap(card("Sled day"))
        tap(Res.string.start_template)
        see(hasText(getString(Res.string.finish)))
        assertEquals(List(2) { 40.0 to 90 }, graph.sessions.open().first()!!.exercises.single().sets.map { it.metres to it.seconds })
    }

    /** The added set alone would ask, had the edit not come between. */
    @Test
    fun aWorkoutWhoseTemplateWasEditedAsksNothing() = on9November { graph ->
        fun goals(w: Workout) = w.exercises.map { e -> e.name to e.sets.map { it.repGoal to it.rirGoal } }
        graph.template("Push A", Bench, Overhead)
        tap(Res.string.tab_plan)
        tap(card("Push A"))
        tap(Res.string.start_template)
        see(hasText(getString(Res.string.finish)))
        val id = graph.sessions.open().first()!!.id
        tapIcon(Res.string.minimise)
        edit("Push A")
        tapIn(getString(Res.string.options_for, Overhead))
        pick(Res.string.remove_exercise)
        tap(Res.string.done)
        waitFor { graph.templates().single().exercises.size == 1 }
        val edited = graph.templates().single().exercises

        openTheWorkout()
        assertEquals(listOf(Bench, Overhead).map { it to listOf(aim.reps to aim.rir) }, goals(graph.sessions.open().first()!!))
        graph.sessions.addSet(graph.sessions.open().first()!!.exercises.first().id)
        logAllAndFinish(graph)
        tap(Res.string.done)
        see(hasContentDescription(getString(Res.string.tab_start)))
        assertEquals(edited, graph.templates().single().exercises)
        val finished = graph.sessions.workout(id).first()!!
        assertEquals(true, finished.endedAt != null)
        assertEquals(listOf(Bench to List(2) { aim.reps to aim.rir }, Overhead to listOf(aim.reps to aim.rir)), goals(finished))
    }

    /** The rest's notification opens the workout over the editor. */
    @Test
    fun aWorkoutOverTheEditorLeavesTheDraft() {
        val opening = mutableStateOf(false)
        inEnglish {
            flow(opening = opening) { graph ->
                graph.toastHoldMillis = Long.MAX_VALUE // so a slow machine cannot miss the toast
                graph.template("Push A", Bench)
                graph.sessions.add(graph.sessions.start("Extra", now()), listOf(graph.named(Bench).single().id))
                see(clickLabel(getString(Res.string.back_to_workout)))
                edit("Push A")
                renameTo("Push B")
                val finish = hasText(getString(Res.string.finish))
                opening.value = true
                see(finish)
                tapIcon(Res.string.minimise)
                waitFor { !shows(finish) }
                see(button(getString(Res.string.delete_template)))
                assertEquals(true, shows(hasText("Push B")))
                opening.value = true
                see(finish)
                logAllAndFinish(graph)
                val headline = hasText(getString(Res.string.off_script))
                see(headline)
                tapBelow(Res.string.save_as_template)
                see(hasText(getString(Res.string.save_as_template_body)))
                tap(Res.string.save)
                see(hasText(getString(Res.string.template_saved)))
                waitFor { !shows(headline) }
                see(button(getString(Res.string.delete_template)))
                assertEquals(true, shows(hasText("Push B")))
                assertEquals(setOf("Push A", "Extra"), graph.templates().map { it.name }.toSet())
            }
            flow(opening = opening) { graph ->
                graph.templates.start(graph.template("Push A", Bench), now())
                see(clickLabel(getString(Res.string.back_to_workout)))
                edit("Push A")
                opening.value = true
                see(hasText(getString(Res.string.finish)))
                graph.sessions.addSet(graph.sessions.open().first()!!.exercises.single().id)
                logAllAndFinish(graph)
                tap(Res.string.done)
                // The question would hold the summary.
                see(button(getString(Res.string.delete_template)))
            }
        }
    }

    @Test
    fun aDoubleTapOnDoneMakesOneTemplate() = on9November { graph ->
        tap(Res.string.tab_plan)
        tapIcon(Res.string.new_template)
        build("Axlar", Overhead)
        onNode(button(getString(Res.string.done))).performTouchInput { click(); click() }
        see(card("Axlar"))
        // Long enough for a second one to have been written.
        val made = TimeSource.Monotonic.markNow()
        waitFor { made.elapsedNow() > 200.milliseconds }
        assertEquals(listOf("Axlar"), graph.templates().map { it.name })
    }

    /** Plan's + lies under Done, and shows as the editor slides down. */
    @Test
    fun aSecondTapWhereDoneWasOpensNoEditor() = on9November { graph ->
        tap(Res.string.tab_plan)
        val new = hasContentDescription(getString(Res.string.new_template))
        see(new)
        val plus = onNode(new).fetchSemanticsNode().boundsInRoot
        tapIcon(Res.string.new_template)
        build("Axlar", Overhead)
        val done = onNode(button(getString(Res.string.done)))
        val spot = done.fetchSemanticsNode().boundsInRoot.center
        assertEquals(true, plus.contains(spot))
        mainClock.autoAdvance = false
        done.performClick()
        mainClock.advanceTimeBy(200)
        onAllNodes(isRoot())[0].performTouchInput { click(spot) }
        mainClock.autoAdvance = true
        waitForIdle()
        see(card("Axlar"))
        assertEquals(false, shows(hasText(getString(Res.string.template_empty))))
        assertEquals(listOf("Axlar"), graph.templates().map { it.name })
        // Once the editor is gone, + opens a new one.
        opens(Res.string.template_empty) { tapIcon(Res.string.new_template) }
    }

    @Test
    fun aSetTypeARestAndACueAreKept() = on9November { graph ->
        graph.template("Push A", Bench, sets = List(3) { aim })
        val before = graph.templates().single().exercises.single().plan
        edit("Push A")
        tapIn(getString(Res.string.set_type, "3"))
        pick(Res.string.kind_drop)
        tapIn(getString(Res.string.rest_change, "1"))
        keys("130")
        // The keypad's Done lies over the editor's, which is the only one left once the keypad is gone.
        val done = button(getString(Res.string.done))
        tap(done)
        waitFor { onAllNodes(done).fetchSemanticsNodes().size == 1 }
        tapIn(getString(Res.string.options_for, Bench))
        pick(Res.string.cue)
        search("Skulderbladen ihop.")
        tap(Res.string.save)
        see(hasText("Skulderbladen ihop.") and !hasSetTextAction())
        tap(done)
        val after = before.copy(cue = "Skulderbladen ihop.", sets = listOf(aim.copy(rest = 90), aim, aim.copy(kind = SetKind.Drop)))
        waitFor { graph.templates().single().exercises.single().plan != before }
        assertEquals(after, graph.templates().single().exercises.single().plan)
    }

    @Test
    fun aDraggedExerciseKeepsItsPlaceAfterDone() = sample { graph, _ ->
        fun blocks() = graph.templates().single { it.name == "Push A" }.draft().blocks.map { block -> block.map { it.exercise.name } }
        val bench = listOf(Bench)
        val superset = listOf("Incline Press DB", "Lateral Raise DB")
        val rest = listOf(listOf("Tricep Dips"), listOf("Tricep Pushdown"))
        val before = listOf(bench, superset) + rest
        assertEquals(before, blocks())
        val editor = button(getString(Res.string.delete_template))
        suspend fun grip(name: String) = onNode(hasContentDescription(getString(Res.string.reorder_named, name)))

        edit("Push A")
        // Unlike its bounds, a node's position is not cut to what shows of the page.
        suspend fun top(name: String) = grip(name).fetchSemanticsNode().positionInRoot.y
        // Three quarters of the superset: past its middle with the touch slop taken off, and clear of the edge that scrolls the page.
        val by = (top("Tricep Dips") - top(superset.first())) * .75f
        grip(Bench).performTouchInput { swipe(center, center + Offset(0f, by), durationMillis = 500) }
        tap(Res.string.done)
        waitFor { !shows(editor) && blocks() != before }
        assertEquals(listOf(superset, bench) + rest, blocks())

        edit("Push A")
        tapIn(getString(Res.string.options_for, Bench))
        tap(button(getString(Res.string.move_up, Bench)))
        waitFor { !shows(hasTestTag("glass-menu")) }
        tap(Res.string.done)
        waitFor { !shows(editor) && blocks() == before }
    }
}

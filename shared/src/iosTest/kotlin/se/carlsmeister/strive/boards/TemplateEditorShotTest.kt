package se.carlsmeister.strive.boards

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.flows.Bench
import se.carlsmeister.strive.flows.buildTemplate
import se.carlsmeister.strive.flows.button
import se.carlsmeister.strive.flows.openOptions
import se.carlsmeister.strive.flows.pick
import se.carlsmeister.strive.flows.see
import se.carlsmeister.strive.flows.shows
import se.carlsmeister.strive.flows.tap
import se.carlsmeister.strive.flows.waitFor
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.aim_cell
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.col_reps
import strive.shared.generated.resources.delete_template
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.new_template
import strive.shared.generated.resources.next
import strive.shared.generated.resources.progression
import strive.shared.generated.resources.same_for_rest
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.target_weight
import strive.shared.generated.resources.template_empty
import kotlin.test.Test

/**
 * The boards of the template editor (#61), its keypad and the ways into it, shot from Carl's sample data into [BOARD_SHOTS]. SH-04-none is in
 * [TemplateActionShotTest].
 */
@OptIn(ExperimentalTestApi::class)
class TemplateEditorShotTest {
    private val incline = "Incline Press DB"
    private val lateral = "Lateral Raise DB"

    private suspend fun ComposeUiTest.openNew() {
        tap(Res.string.tab_plan)
        tapIcon(Res.string.new_template)
    }

    /** The editor on Push A, with last time's sets under Previous. */
    private suspend fun ComposeUiTest.openPushA() {
        tap(Res.string.tab_plan)
        openOptions("Push A")
        pick(Res.string.edit)
        see(button(getString(Res.string.delete_template)))
        see(hasText("77.5 × 8 @3"))
        waitForIdle()
    }

    /** Bench Press BB's Target weight row. It opens no keypad: that waits for Choose a weight. */
    private suspend fun ComposeUiTest.showTargetWeight() {
        openPushA()
        openOptions(Bench)
        pick(Res.string.target_weight)
    }

    private suspend fun ComposeUiTest.addToAxlar() {
        openNew()
        buildTemplate("Axlar", incline, lateral)
        see(hasText("26 × 9 @2")) // last time's sets, which can come after the page
    }

    private suspend fun ComposeUiTest.typeReps() {
        addToAxlar()
        tap(hasContentDescription(getString(Res.string.aim_cell, getString(Res.string.col_reps), incline, "1")))
        "8–10".forEach { tap(hasTestTag("key-$it")) }
    }

    private suspend fun ComposeUiTest.typeRir() {
        typeReps()
        tap(Res.string.next)
        tap(hasTestTag("key-2"))
    }

    @Test
    fun pl05NewInDarkAndDarkHc() = templateBoard("PL-05-new", waitFor = "Add the exercises you train") { openNew() }

    @Test
    fun pl05EditInDarkAndDarkHc() = templateBoard("PL-05-edit", waitFor = "From the log") { showTargetWeight() }

    /** Tricep Pushdown's Progression switched, the change that makes Cancel ask, through its own action: the page stays at its top. */
    @Test
    fun pl05DiscardInDarkAndDarkHc() = templateBoard("PL-05-discard", waitFor = "Your changes to Push A are not saved.") {
        showTargetWeight()
        onAllNodes(button(getString(Res.string.progression))).onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        tap(Res.string.cancel)
    }

    /** From the page's end, as the board has it. */
    @Test
    fun pl05DeleteInDarkAndDarkHc() = templateBoard("PL-05-delete", waitFor = "Delete Push A?") {
        openPushA()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        waitForIdle()
        tap(Res.string.delete_template)
    }

    @Test
    fun pl05AddedInDarkAndDarkHc() = templateBoard("PL-05-added", waitFor = "26 × 9 @2") { addToAxlar() }

    @Test
    fun pl06RepsInDarkAndDarkHc() = templateBoard("PL-06-reps", waitFor = "$incline · set 1 · reps") { typeReps() }

    @Test
    fun pl06RirInDarkAndDarkHc() = templateBoard("PL-06-rir", waitFor = "$incline · set 1 · RIR") { typeRir() }

    @Test
    fun pl06SameInDarkAndDarkHc() = templateBoard("PL-06-same", waitFor = "2 sets: 8–10 @ 2") {
        typeRir()
        tap(Res.string.same_for_rest)
    }

    /** The rows where EX-03-two has them. */
    @Test
    fun ex03TmplInDarkAndDarkHc() = templateBoard("EX-03-tmpl", waitFor = "Superset (2)") {
        openNew()
        tap(Res.string.add_exercises)
        see(ExerciseList)
        val editor = hasText(getString(Res.string.template_empty))
        waitFor { !shows(editor) }
        tick(incline)
        tick(lateral)
        placeRow(lateral, 510)
    }

    /** Once the card is in the row, as its toast can come first. The editor's foot holds the same count, so the card is told by its click. */
    @Test
    fun pl01AxlarInDarkAndDarkHc() = templateBoard("PL-01-axlar", waitFor = "Axlar created") {
        addToAxlar()
        tap(Res.string.done)
        see(hasText("Axlar") and hasText("2 exercises · 6 sets") and hasClickAction())
    }

    /** Every template archived, so Start offers to create one. The label breaks its line. */
    @Test
    fun sh03FirstInDarkAndDarkHc() = templateBoard("SH-03-first", waitFor = "Create\ntemplate", fill = ::archiveAll) { tapIcon(Res.string.tab_start) }
}

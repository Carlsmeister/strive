package se.carlsmeister.strive.flows

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.fixture.SampleData
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.all_archived
import strive.shared.generated.resources.archive
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_named
import strive.shared.generated.resources.duplicate
import strive.shared.generated.resources.no_archived
import strive.shared.generated.resources.no_templates
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.restore
import strive.shared.generated.resources.share
import strive.shared.generated.resources.show_archived
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_you
import strive.shared.generated.resources.template_archived
import strive.shared.generated.resources.templates_options
import strive.shared.generated.resources.undo
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a template's ⋯ does (#44, PL-03), and the archived list (PL-07), through the real screens. */
@OptIn(ExperimentalTestApi::class)
class TemplateActionFlowTest {
    private suspend fun ComposeUiTest.openOptions(template: String) = tap(hasContentDescription(getString(Res.string.options_for, template)))

    /** Archives Push A from the ⋯ on screen, back on Plan by then, and takes it back. */
    private suspend fun ComposeUiTest.archiveAndUndo(graph: AppGraph) {
        graph.toastHoldMillis = Long.MAX_VALUE // so a slow machine cannot miss the toast
        suspend fun archived() = graph.templates.all().first().single { it.name == "Push A" }.archived
        openOptions("Push A")
        pick(Res.string.archive)
        val toast = hasText(getString(Res.string.template_archived, "Push A"))
        val start = button(getString(Res.string.start_template))
        see(toast)
        waitFor { !shows(PushACard) && !shows(start) }
        assertEquals(true, archived())
        tap(Res.string.undo)
        see(PushACard)
        waitFor { !shows(toast) }
        assertEquals(false, archived())
    }

    @Test
    fun anArchivedTemplateLeavesPlanAndUndoBringsItBack() {
        sample { graph, _ ->
            tap(Res.string.tab_plan)
            archiveAndUndo(graph)
        }
        sample { graph, _ ->
            openPreview()
            archiveAndUndo(graph)
        }
    }

    @Test
    fun theArchivedListRestoresATemplate() = sample { graph, _ ->
        SampleData.helkropp(graph)
        tap(Res.string.tab_plan)
        see(PushACard)
        assertEquals(false, shows(hasText("Helkropp")))
        tapIcon(Res.string.templates_options)
        see(inMenu(Res.string.show_archived) and hasText("1"))
        pick(Res.string.show_archived)
        see(hasText("Helkropp") and hasText("Squat BB, Bench Press BB, Seated Row Cable · last done Mon 14 Sep"))
        openOptions("Helkropp")
        pick(Res.string.restore)
        see(hasText(getString(Res.string.no_archived)))
        assertEquals(false, shows(hasText("Helkropp")))
        tap(hasTestTag("back"))
        see(hasText("Helkropp") and hasText("Last done Mon 14 Sep") and hasClickAction())
    }

    @Test
    fun planSaysWhenEveryTemplateIsArchived() = sample { graph, _ ->
        tap(Res.string.tab_plan)
        see(PushACard)
        for (t in graph.templates.all().first()) graph.templates.setArchived(t.id, true)
        see(hasText(getString(Res.string.all_archived)))
        assertEquals(false, shows(hasText(getString(Res.string.no_templates))))
    }

    @Test
    fun duplicateAddsACopyFirstInTheRow() = sample { _, _ ->
        tap(Res.string.tab_plan)
        openOptions("Push A")
        pick(Res.string.duplicate)
        val copy = hasText("Push A (copy)") and hasText("Never done") and hasClickAction()
        see(copy)
        // At the row's margin, as the row holds the old first card there until it scrolls back to its start.
        val margin = with(density) { 16.dp.toPx() }
        waitFor {
            val bounds = onNode(copy).fetchSemanticsNode().boundsInRoot
            bounds.left == margin && bounds.right <= onNode(PushACard).fetchSemanticsNode().boundsInRoot.left
        }
    }

    @Test
    fun deleteAsksFirst() = sample { graph, _ ->
        tap(Res.string.tab_plan)
        val question = hasText(getString(Res.string.delete_named, "Push A"))
        openOptions("Push A")
        pick(Res.string.delete)
        see(question)
        tap(Res.string.cancel)
        waitFor { !shows(question) }
        assertEquals(true, shows(PushACard))
        openOptions("Push A")
        pick(Res.string.delete)
        see(question)
        tap(Res.string.delete)
        waitFor { !shows(question) && !shows(PushACard) }
        assertEquals(false, graph.templates.all().first().any { it.name == "Push A" })
        // 2 November's workout, which was started from it.
        tap(Res.string.tab_you)
        tap(Res.string.all_activities)
        tap(hasText("58 min", substring = true) and hasClickAction())
        tap(button(Bench))
        see(hasText("77.5 × 8 @3"))
    }

    @Test
    fun shareHandsOverTheTemplateAsText() {
        val texts = mutableListOf<String>()
        val files = object : FileExchange {
            override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = error("no file is shared here")
            override fun shareText(text: String) {
                texts += text
            }
            override fun pick() = error("nothing is picked here")
        }
        sample(files) { _, _ ->
            tap(Res.string.tab_plan)
            openOptions("Push A")
            pick(Res.string.share)
        }
        val text = """
            Push A — chest, shoulders, triceps
            Bench Press BB: 1 warm-up + 3 × 6–8 @ 2–3, rest_2:00
            Superset, rest 1:30 after the round:
            A Incline Press DB: 3 × 8–10 @ 2
            B Lateral Raise DB: 3 × 12–15 @ 1–2
            Tricep Dips: +10 kg, 2 × 8–12 @ 2, set 2 to failure, rest_1:30
            Tricep Pushdown: 2 × 10–12 @ 2, then a drop set, rest_1:30
            Kontrollerad nedfirning, två sekunder.
        """.trimIndent().replace('_', '\u00A0')
        assertEquals(listOf(text), texts)
    }
}

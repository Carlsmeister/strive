package se.carlsmeister.strive.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.LocalFiles
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.library.muscleNames
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.ui.Alert
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MorePill
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.clock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.archive
import strive.shared.generated.resources.copy_of
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_named
import strive.shared.generated.resources.delete_template_body
import strive.shared.generated.resources.duplicate
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.share
import strive.shared.generated.resources.share_superset

/**
 * A template's ⋯ and its menu (PL-03), on its card and its preview; [onEdit] opens the editor. [rest] and [unit] are the defaults in Settings,
 * for the text Share hands over. The writes run in [saves], which outlives the card and the preview; [onActed] comes after each of them.
 */
@Composable
internal fun TemplateOptions(t: Template, rest: Int, unit: WeightUnit, saves: CoroutineScope, onEdit: () -> Unit, onActed: () -> Unit = {}) {
    val graph = LocalAppGraph.current
    val files = LocalFiles.current
    var open by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box {
        MorePill(stringResource(Res.string.options_for, t.name), { open = true })
        GlassMenu(open, { open = false }, Modifier.width(230.dp)) {
            MenuRow(stringResource(Res.string.edit), { open = false; onEdit() }, lead = StriveIcons.Pencil)
            MenuRow(stringResource(Res.string.duplicate), {
                open = false
                saves.launch {
                    val taken = graph.templates.all().first().map { it.name }.toSet()
                    graph.templates.duplicate(t.id, copyName(t.name, taken) { getString(Res.string.copy_of, it) })
                }
                onActed()
            }, lead = StriveIcons.Copy)
            if (files != null) {
                val text = t.shareText(muscleNames(t.muscles), { stringResource(Res.string.share_superset, clock(it.toLong())) }, rest) { e, rests ->
                    targets(e, unit, rests, separator = ", ").text
                }
                MenuRow(stringResource(Res.string.share), { open = false; files.shareText(text) }, lead = StriveIcons.Share)
            }
            MenuRow(stringResource(Res.string.archive), {
                open = false
                saves.launch {
                    graph.templates.setArchived(t.id, true)
                    graph.toasts.show(WorkoutToast.Archived(t.name, t.id))
                }
                onActed()
            }, lead = StriveIcons.Archive)
            MenuRow(stringResource(Res.string.delete), { open = false; deleting = true }, danger = true, lead = StriveIcons.Trash)
        }
    }
    if (deleting) DeleteTemplate(t, saves, onClose = { deleting = false }, onActed)
}

/** Asks before [t] is deleted for good (PL-03-delete). [onClose] closes the alert; [onActed] comes only when it is deleted. */
@Composable
internal fun DeleteTemplate(t: Template, saves: CoroutineScope, onClose: () -> Unit, onActed: () -> Unit = {}) {
    val templates = LocalAppGraph.current.templates
    Alert(
        stringResource(Res.string.delete_named, t.name), stringResource(Res.string.delete_template_body), stringResource(Res.string.delete),
        onConfirm = {
            onClose()
            onActed()
            saves.launch { templates.delete(t.id) }
        },
        onDismiss = onClose,
    )
}

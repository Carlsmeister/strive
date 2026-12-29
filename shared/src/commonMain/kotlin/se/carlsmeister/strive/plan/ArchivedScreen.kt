package se.carlsmeister.strive.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.EmptyState
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MorePill
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.listRow
import se.carlsmeister.strive.workout.local
import se.carlsmeister.strive.workout.shortDay
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.archived_templates
import strive.shared.generated.resources.archived_templates_note
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.last_done
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.never_done
import strive.shared.generated.resources.no_archived
import strive.shared.generated.resources.no_archived_line
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.restore

/** The archived templates (PL-07), newest first, each with Restore and Delete behind its ⋯. The writes run in [saves]. */
@Composable
internal fun ArchivedScreen(padding: PaddingValues, parent: String, saves: CoroutineScope, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val archived by remember { graph.templates.all().map { all -> all.filter { it.archived } } }.collectAsState(null)
    val scroll = rememberScrollState()
    val space = StriveTheme.spacing
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        NavBar(stringResource(Res.string.archived_templates), back = parent, onBack = onBack, glassed = scroll.canScrollBackward)
        // Null until the first read, so the empty state does not flash.
        val templates = archived ?: return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(start = space.s16, top = space.s8, end = space.s16, bottom = padding.calculateBottomPadding() + space.s24),
        ) {
            if (templates.isEmpty()) EmptyState(StriveIcons.Archive, stringResource(Res.string.no_archived), stringResource(Res.string.no_archived_line))
            else ListGroup(null, footnote = stringResource(Res.string.archived_templates_note)) {
                ListBlock(templates.map { t -> { ArchivedRow(t, saves) } })
            }
        }
    }
}

/** `.row`: the name over what the template holds and when it was last done, read as one by a screen reader, and ⋯. */
@Composable
private fun ArchivedRow(t: Template, saves: CoroutineScope) {
    val templates = LocalAppGraph.current.templates
    val type = MaterialTheme.typography
    var open by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val done = t.lastDone?.let { stringResource(Res.string.last_done, shortDay(local(it))) } ?: stringResource(Res.string.never_done)
    Row(Modifier.listRow(onClick = null), Arrangement.spacedBy(StriveTheme.spacing.s12), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(t.name, style = type.bodyLarge.css())
            Text(stringResource(Res.string.name_time, t.exercises.joinToString(", ") { it.name }, done.replaceFirstChar { it.lowercase() }),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodySmall.css())
        }
        Box {
            MorePill(stringResource(Res.string.options_for, t.name), { open = true })
            GlassMenu(open, { open = false }) {
                MenuRow(stringResource(Res.string.restore), { open = false; saves.launch { templates.setArchived(t.id, false) } }, icon = StriveIcons.Archive)
                MenuRow(stringResource(Res.string.delete), { open = false; deleting = true }, icon = StriveIcons.Trash, danger = true)
            }
        }
    }
    if (deleting) DeleteTemplate(t, saves, onClose = { deleting = false })
}

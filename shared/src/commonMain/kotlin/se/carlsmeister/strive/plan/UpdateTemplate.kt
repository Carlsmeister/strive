package se.carlsmeister.strive.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.TemplateChange
import se.carlsmeister.strive.data.TemplateUpdate
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.AlertActions
import se.carlsmeister.strive.ui.AlertBox
import se.carlsmeister.strive.ui.AlertText
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.workout.clock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.change_added
import strive.shared.generated.resources.change_kinds
import strive.shared.generated.resources.change_order
import strive.shared.generated.resources.change_removed
import strive.shared.generated.resources.change_rest
import strive.shared.generated.resources.change_sets
import strive.shared.generated.resources.change_supersets
import strive.shared.generated.resources.keep_as_is
import strive.shared.generated.resources.number_words
import strive.shared.generated.resources.update
import strive.shared.generated.resources.update_template_question
import strive.shared.generated.resources.weights_unchanged
import strive.shared.generated.resources.workout_changed

/**
 * Asks whether the template gets what the workout changed in it (WO-22), and lists the changes. A tap beside it, or back, is [onDismiss],
 * which answers nothing.
 */
@Composable
internal fun UpdateTemplatePrompt(update: TemplateUpdate, onUpdate: () -> Unit, onKeep: () -> Unit, onDismiss: () -> Unit) = AlertBox(onDismiss) {
    val space = StriveTheme.spacing
    val colors = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyMedium
    // The words scroll when the changes outgrow the window, so both actions stay in it.
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(space.s8)) {
        AlertText(stringResource(Res.string.update_template_question, update.name), MaterialTheme.typography.titleMedium)
        val count = update.changes.size
        AlertText(pluralStringResource(Res.plurals.workout_changed, count, stringArrayResource(Res.array.number_words).getOrNull(count - 2) ?: "$count"), body)
        Column(Modifier.fillMaxWidth().padding(vertical = space.s4), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (change in update.changes) {
                val (icon, text) = when (change) {
                    is TemplateChange.Added -> StriveIcons.Plus to stringResource(Res.string.change_added, change.name)
                    is TemplateChange.Removed -> StriveIcons.Minus to stringResource(Res.string.change_removed, change.name)
                    is TemplateChange.Sets -> StriveIcons.List to stringResource(Res.string.change_sets, change.from, change.to, change.name)
                    is TemplateChange.Kinds -> StriveIcons.List to stringResource(Res.string.change_kinds, change.name)
                    is TemplateChange.Rest ->
                        StriveIcons.Timer to stringResource(Res.string.change_rest, clock(change.from.toLong()), clock(change.to.toLong()), change.name)
                    TemplateChange.Order -> StriveIcons.Reorder to stringResource(Res.string.change_order)
                    TemplateChange.Supersets -> StriveIcons.Link to stringResource(Res.string.change_supersets)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    Text(text, style = body.css())
                }
            }
        }
        Text(stringResource(Res.string.weights_unchanged), Modifier.fillMaxWidth(), color = colors.onSurfaceVariant, style = body.css(), textAlign = TextAlign.Center)
    }
    AlertActions(stringResource(Res.string.update), colors.onPrimary, onUpdate, onKeep, filled = true, cancel = stringResource(Res.string.keep_as_is))
}

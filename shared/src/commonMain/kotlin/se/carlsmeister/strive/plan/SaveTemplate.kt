package se.carlsmeister.strive.plan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.map
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.ui.TextPrompt
import se.carlsmeister.strive.workout.local
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.copy_of
import strive.shared.generated.resources.months_short
import strive.shared.generated.resources.save
import strive.shared.generated.resources.save_as_template
import strive.shared.generated.resources.save_as_template_body
import strive.shared.generated.resources.workout

/**
 * Asks what the template made from [w] is called (WO-23), with [templateName]'s suggestion filled in; an emptied name saves the suggestion.
 * [onSave] comes once, however fast the taps come, and closes the prompt before it writes.
 */
@Composable
internal fun SaveTemplatePrompt(w: Workout, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val templates = LocalAppGraph.current.templates
    // Null until read, and waited for: the field keeps the text it opens with.
    val read by remember { templates.all().map { all -> all.map { it.name }.toSet() } }.collectAsState(null)
    // Left here and not among templateName's arguments: a return from there skips the end of the group Compose opens for its lambda, and crashes.
    val taken = read ?: return
    val started = local(w.startedAt)
    val day = "${started.day} ${stringArrayResource(Res.array.months_short)[started.month.number - 1]}"
    val suggestion = templateName(w.name, stringResource(Res.string.workout), day, taken) { stringResource(Res.string.copy_of, it) }
    var saved by remember { mutableStateOf(false) }
    TextPrompt(
        stringResource(Res.string.save_as_template), suggestion,
        onSave = { name ->
            if (!saved) {
                saved = true
                onSave(name.ifEmpty { suggestion })
            }
        },
        onDismiss, body = stringResource(Res.string.save_as_template_body), ghost = false, clearable = true, confirm = stringResource(Res.string.save),
    )
}

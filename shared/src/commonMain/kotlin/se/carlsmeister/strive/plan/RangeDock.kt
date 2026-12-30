package se.carlsmeister.strive.plan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.TemplateExercise
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.theme.TextSizeUpTo
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.ButtonRow
import se.carlsmeister.strive.workout.DockPanel
import se.carlsmeister.strive.workout.Field
import se.carlsmeister.strive.workout.KeyWords
import se.carlsmeister.strive.workout.Keypad
import se.carlsmeister.strive.workout.badges
import se.carlsmeister.strive.workout.label
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.aim_metres
import strive.shared.generated.resources.aim_reps
import strive.shared.generated.resources.aim_rest
import strive.shared.generated.resources.aim_time
import strive.shared.generated.resources.aim_title
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.done
import strive.shared.generated.resources.field_weight
import strive.shared.generated.resources.hide_keypad
import strive.shared.generated.resources.lower_ends
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.next
import strive.shared.generated.resources.raise_ends
import strive.shared.generated.resources.range_key
import strive.shared.generated.resources.rir
import strive.shared.generated.resources.same_for_rest

/**
 * What the keypad types into: the [aim] of the set at [set] of the exercise [key], and its [field] as typed so far. [unsetRest] is the default
 * rest when the set had none of its own as the keypad opened, else null.
 */
internal data class Typing(val key: Long, val set: Int, val aim: Aim, val field: Field, val unsetRest: Int?)

/** The sets' types as a workout's sets, for the badges and Previous, which read nothing else of them. */
internal fun TemplateExercise.kinds(): List<WorkoutSet> = plan.sets.map { WorkoutSet(0, kind = it.kind) }

/**
 * The keypad's panel (PL-06) on [e]'s set and value in [typing]. [onType] gets each key as a change to the field, [onFill] is Same for the
 * rest, and [onOpen] moves the keypad to the set and value Next goes to. Its text grows to twice its size at most, as the workout's dock's.
 */
@Composable
internal fun RangeDock(
    e: TemplateExercise, typing: Typing, defaultUnit: WeightUnit, haze: HazeState, onType: (Aim.(Field) -> Field) -> Unit, onFill: () -> Unit,
    onOpen: (Int, Aim) -> Unit, onClose: () -> Unit,
) = TextSizeUpTo(2f) {
    val (_, set, aim) = typing
    val sets = e.plan.sets
    val word = when (aim) {
        Aim.Reps -> Res.string.aim_reps
        Aim.Rir -> Res.string.rir
        Aim.Metres -> Res.string.aim_metres
        Aim.Seconds -> Res.string.aim_time
        Aim.Rest -> Res.string.aim_rest
        Aim.Weight -> null
    }
    val title = if (word == null) stringResource(Res.string.name_time, e.name, stringResource(Res.string.field_weight, stringResource((e.unit ?: defaultUnit).label)))
        else stringResource(Res.string.aim_title, e.name, badges(e.kinds())[set], stringResource(word))
    val decimal = if (Locale.current.language == "sv") ',' else '.'
    val range = aim.limits != null
    DockPanel(title, close = stringResource(Res.string.hide_keypad), haze, onClose) {
        Keypad(
            aim.separator(decimal), onKey = { k -> onType { key(it, k, decimal) } }, onStep = { by -> onType { step(it, by, decimal) } }, onHide = onClose,
            words = KeyWords(
                separator = if (range) stringResource(Res.string.range_key) else null, delete = stringResource(Res.string.delete),
                lower = if (range) stringResource(Res.string.lower_ends) else null, raise = if (range) stringResource(Res.string.raise_ends) else null,
            ),
        )
        ButtonRow(Modifier.fillMaxWidth()) {
            if (aim in aims(e.type) && set < sets.lastIndex) ActionButton(stringResource(Res.string.same_for_rest), onFill)
            val next = nextAim(e.type, sets.size, set, aim)
            ActionButton(
                stringResource(if (next == null) Res.string.done else Res.string.next), { if (next == null) onClose() else onOpen(next.first, next.second) },
                kind = ActionKind.Filled,
            )
        }
    }
}

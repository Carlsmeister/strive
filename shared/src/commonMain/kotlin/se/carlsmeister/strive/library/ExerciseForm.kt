package se.carlsmeister.strive.library

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.Usage
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.data.draft
import se.carlsmeister.strive.data.turnedBar
import se.carlsmeister.strive.data.weighs
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.ActionSheet
import se.carlsmeister.strive.ui.Alert
import se.carlsmeister.strive.ui.BlockRow
import se.carlsmeister.strive.ui.HeaderSheet
import se.carlsmeister.strive.ui.InputField
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.ListRow
import se.carlsmeister.strive.ui.PullDownRow
import se.carlsmeister.strive.ui.RowTone
import se.carlsmeister.strive.ui.Segments
import se.carlsmeister.strive.ui.SheetAction
import se.carlsmeister.strive.ui.Toggle
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.listRow
import se.carlsmeister.strive.workout.Steps
import se.carlsmeister.strive.workout.barOptions
import se.carlsmeister.strive.workout.barText
import se.carlsmeister.strive.workout.label
import strive.shared.generated.resources.*

/** A list that takes the form's place inside its sheet. */
private enum class Inner { Secondary, Alternative }

/** The types in the order EX-09-menu lists them. */
private val Types = listOf(ExerciseType.WeightReps, ExerciseType.BodyweightReps, ExerciseType.Reps, ExerciseType.Time, ExerciseType.Distance)

/** A full sheet's foot, inside its scroll and past the home indicator. */
private val Foot = 48.dp

private val Sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

/**
 * The form as a full-height sheet: a new exercise when [exercise] is null (EX-09), called [name] from the start, else that one's edit
 * (EX-10), which can also archive it and, when no workout has it, delete it. Nothing of the draft is stored before Save. It closes once a
 * write has answered, by [onSaved] with the exercise's id, [onDeleted], or [onDismiss] after Archive; a write that was refused leaves it open.
 */
@Composable
internal fun ExerciseForm(exercise: Exercise?, onDismiss: () -> Unit, onSaved: (Long) -> Unit, onDeleted: () -> Unit = {}, name: String = "") {
    val graph = LocalAppGraph.current
    val exercises = graph.exercises
    val scope = rememberCoroutineScope()
    val swedish = Locale.current.language == "sv"
    val opened = remember { exercise?.draft(swedish) ?: ExerciseDraft(name) }
    var draft by remember { mutableStateOf(opened) }
    fun edit(change: ExerciseDraft.() -> ExerciseDraft) { draft = draft.change() }
    var inner by remember { mutableStateOf<Inner?>(null) }
    // What runs once the changes are discarded.
    var asking by remember { mutableStateOf<(() -> Unit)?>(null) }
    var deleting by remember { mutableStateOf(false) }
    // From a write's start until it is refused; one that succeeds closes the form.
    var writing by remember { mutableStateOf(false) }

    val library by remember { exercises.library() }.collectAsState(emptyList())
    // An edit's is null until read.
    val usage by remember { exercise?.let { exercises.usage(it.id) } ?: flowOf(Usage()) }.collectAsState(if (exercise == null) Usage() else null)
    val unitSetting by remember { graph.settings.defaultUnit() }.collectAsState(null)
    // Waited for: an exercise without a unit of its own would flash kg to a user with lb.
    val defaultUnit = unitSetting ?: return

    // Not while writing: a created exercise reaches the library before the form closes, and would be taken for another with its name.
    val taken = if (writing) null else library.firstOrNull { it.id != exercise?.id && it.name.trim().equals(draft.name.trim(), ignoreCase = true) }

    fun write(close: suspend () -> Boolean) {
        if (writing) return
        writing = true
        // Finished even if the caller drops the form the moment the exercise is gone, or it would never hear that it was deleted.
        scope.launch { withContext(NonCancellable) { if (!close()) writing = false } }
    }
    fun save() = write {
        val id = if (exercise == null) exercises.create(draft, swedish) else exercise.id.takeIf { exercises.update(it, draft, swedish) }
        id?.let(onSaved) != null
    }
    fun leave(then: () -> Unit) {
        if (writing) return
        if (draft != opened) asking = then else then()
    }

    val title = exercise?.name ?: stringResource(Res.string.new_exercise)
    val scroll = rememberScrollState()
    val list = remember(inner) { LazyListState() }
    HeaderSheet(
        when (inner) {
            null -> title
            Inner.Secondary -> stringResource(Res.string.secondary)
            Inner.Alternative -> stringResource(Res.string.alternative)
        },
        onDismiss = { if (inner != null) inner = null else leave(onDismiss) },
        cancel = stringResource(Res.string.cancel), back = title.takeIf { inner != null },
        done = when (inner) {
            null -> stringResource(Res.string.save)
            Inner.Secondary -> stringResource(Res.string.done)
            Inner.Alternative -> null
        },
        onDone = { if (inner != null) inner = null else save() },
        doneDim = inner == null && !(draft.ready && taken == null && (exercise == null || draft != opened)),
        full = true, opaque = true, line = if (inner == null) scroll.canScrollBackward else list.canScrollBackward,
    ) {
        // Read in here: the sheet is a window with a focus of its own.
        val focus = LocalFocusManager.current
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (inner) {
                // Return adds a line to the instructions, so a tap outside them closes the keyboard.
                // A switch, a segment or a tappable row consumes its tap, so each clears the focus itself.
                // Archive and Delete do not: what they ask opens above the keyboard.
                null -> Column(
                    Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }.verticalScroll(scroll).padding(bottom = Foot),
                    Arrangement.spacedBy(StriveTheme.spacing.s16),
                ) {
                    Name(draft.name, taken) { edit { copy(name = it) } }
                    Muscles(draft, ::edit) { focus.clearFocus(); inner = Inner.Secondary }
                    Movement(draft, draft.unit ?: defaultUnit, ::edit)
                    Logging(exercise, draft, usage, defaultUnit) { focus.clearFocus(); edit(it) }
                    ListGroup(stringResource(Res.string.instructions)) {
                        InputField(draft.steps, { edit { copy(steps = it) } }, Modifier.fillMaxWidth(), stringResource(Res.string.instructions_hint),
                            keyboardOptions = Sentences, singleLine = false)
                    }
                    Programmes(draft, library.firstOrNull { it.id == draft.alternativeId }, ::edit) { focus.clearFocus(); inner = Inner.Alternative }
                    ListGroup(stringResource(Res.string.sticky_note)) {
                        // One line, as WO-09-sticky: a saved newline shows as a space.
                        InputField(draft.note.replace('\n', ' '), { edit { copy(note = it) } }, Modifier.fillMaxWidth(),
                            stringResource(Res.string.sticky_hint), keyboardOptions = Sentences)
                    }
                    if (exercise != null) Ending(
                        exercise, usage,
                        onArchive = { leave { write { exercises.setArchived(exercise.id, true); onDismiss(); true } } },
                        onDelete = { leave { deleting = true } },
                    )
                }
                Inner.Secondary -> Choices(
                    (Muscle.entries - setOfNotNull(draft.primary)).map { m ->
                        Choice(stringResource(m.label), m in draft.secondary) { edit { withSecondary(m, opened.secondary) } }
                    },
                    list, line = draft.primary?.let { stringResource(Res.string.secondary_line, stringResource(it.label)) },
                )
                Inner.Alternative -> Alternatives(exercise?.id, draft, list) { inner = null; edit { copy(alternativeId = it) } }
            }
            // In the sheet, whose glass source they then blur.
            asking?.let { then ->
                ActionSheet(
                    stringResource(Res.string.unsaved_question),
                    listOf(SheetAction(stringResource(Res.string.discard_changes), destructive = true) { asking = null; draft = opened; then() }),
                    stringResource(Res.string.keep_editing), onDismiss = { asking = null },
                )
            }
            if (deleting && exercise != null) Alert(
                stringResource(Res.string.delete_named, exercise.name), stringResource(Res.string.cannot_be_undone), stringResource(Res.string.delete),
                onConfirm = { deleting = false; write { exercises.delete(exercise.id).also { if (it) onDeleted() } } }, onDismiss = { deleting = false },
            )
        }
    }
}

/** The name, and under it that [taken] has it already. */
@Composable
private fun Name(name: String, taken: Exercise?, onChange: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
    InputField(name, onChange, Modifier.fillMaxWidth(), stringResource(Res.string.exercise_name), keyboardOptions = Sentences)
    if (taken != null) Text(
        stringResource(if (taken.archived) Res.string.name_taken_archived else Res.string.name_taken, taken.name),
        Modifier.padding(horizontal = StriveTheme.spacing.s16).semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall.css(),
    )
}

@Composable
private fun Muscles(draft: ExerciseDraft, edit: (ExerciseDraft.() -> ExerciseDraft) -> Unit, onSecondary: () -> Unit) =
    ListGroup(stringResource(Res.string.muscles)) {
        ListBlock(listOf(
            {
                PullDownRow<Muscle?>(stringResource(Res.string.primary_muscle), Muscle.entries, draft.primary,
                    { stringResource(it?.label ?: Res.string.choose) }, quiet = true) { edit { copy(primary = it, secondary = secondary - setOfNotNull(it)) } }
            },
            {
                val names = draft.secondary.map { stringResource(it.label) }.joinToString(", ")
                ListRow(stringResource(Res.string.secondary_muscles), value = names.ifEmpty { stringResource(Res.string.secondary_none) },
                    chevron = true, elastic = true, onClick = onSecondary)
            },
        ))
    }

/** The pattern and the equipment, which fills in the step and the bar as it weighs in [shown]. */
@Composable
private fun Movement(draft: ExerciseDraft, shown: WeightUnit, edit: (ExerciseDraft.() -> ExerciseDraft) -> Unit) =
    ListGroup(stringResource(Res.string.movement), footnote = stringResource(Res.string.equipment_line)) {
        val choose = stringResource(Res.string.choose)
        ListBlock(listOf(
            {
                PullDownRow(stringResource(Res.string.pattern), Patterns.keys.toList(), draft.pattern,
                    { key -> Patterns[key]?.let { stringResource(it) } ?: key.ifEmpty { choose } }, quiet = true) { edit { copy(pattern = it) } }
            },
            {
                PullDownRow(stringResource(Res.string.equipment), Equipment.keys.toList(), draft.equipment,
                    { key -> Equipment[key]?.let { stringResource(it) } ?: key.ifEmpty { choose } }, quiet = true) {
                    // The one already chosen changes nothing, or it would take back a step or a bar picked since.
                    if (it != draft.equipment) edit { withEquipment(it, shown) }
                }
            },
        ))
    }

/**
 * What a set of it records. The type, and per side for a time exercise, are locked once a workout has sets with it, and until [usage] is
 * read. Step and unit show for a type that weighs, the bar for weight × reps alone; the three work as in WO-12.
 */
@Composable
private fun Logging(exercise: Exercise?, draft: ExerciseDraft, usage: Usage?, default: WeightUnit, edit: (ExerciseDraft.() -> ExerciseDraft) -> Unit) {
    val swedish = Locale.current.language == "sv"
    val shown = draft.unit ?: default
    val savedUnit = exercise?.unit ?: default
    val bars = barOptions(exercise?.bar, savedUnit, shown)
    val oddStep = exercise?.step?.takeIf { it !in Steps }
    val unitText = stringResource(shown.label)
    fun amount(v: Double) = "${kilos(v, swedish)} $unitText"

    val locked = usage == null || usage.sets > 0
    val logged = usage?.logged ?: 0
    val footnote = listOfNotNull(
        if (logged > 0) pluralStringResource(Res.plurals.locked_logged, logged, logged)
        else if (usage != null && locked) stringResource(Res.string.locked_in_workout) else null,
        if (logged > 0 && shown != savedUnit) stringResource(Res.string.unit_keeps) else null,
    ).joinToString(" ").ifEmpty { null }
    ListGroup(stringResource(Res.string.logging), footnote = footnote) {
        val type = stringResource(Res.string.settings_type)
        val perSide = stringResource(Res.string.per_side)
        // `.row`'s 12 dp less the 2 by which a switch or segments a touch tall outgrow the board's, so the row keeps its 64.
        val control = PaddingValues(horizontal = StriveTheme.spacing.s16, vertical = 10.dp)
        val rows = listOfNotNull<@Composable () -> Unit>(
            {
                if (locked) ListRow(type, value = stringResource(draft.type.label), tone = RowTone.Locked, glyph = StriveIcons.Lock)
                else PullDownRow(type, Types, draft.type, { stringResource(it.label) }, quiet = true) { edit { copy(type = it) } }
            },
            {
                if (locked && draft.type == ExerciseType.Time) {
                    ListRow(perSide, value = stringResource(if (draft.perSide) Res.string.yes else Res.string.no), tone = RowTone.Locked, glyph = StriveIcons.Lock)
                } else Row(Modifier.listRow(null, padding = control), Arrangement.spacedBy(StriveTheme.spacing.s12), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(perSide, style = MaterialTheme.typography.bodyLarge.css())
                        Text(stringResource(Res.string.per_side_line), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.css())
                    }
                    Toggle(draft.perSide, { edit { copy(perSide = it) } }, perSide)
                }
            },
            if (draft.type.weighs) ({
                PullDownRow(stringResource(Res.string.weight_step), listOfNotNull(oddStep) + Steps, draft.step, { it?.let(::amount).orEmpty() },
                    quiet = true) { edit { copy(step = it) } }
            }) else null,
            if (draft.type == ExerciseType.WeightReps) ({
                PullDownRow(stringResource(Res.string.bar_weight), bars, draft.bar, { barText(it, shown) }, quiet = true,
                    value = draft.bar?.let(::amount) ?: stringResource(Res.string.none)) { edit { copy(bar = it) } }
            }) else null,
            if (draft.type.weighs) ({
                Row(Modifier.listRow(null, padding = control), Arrangement.spacedBy(StriveTheme.spacing.s12), Alignment.CenterVertically) {
                    Text(stringResource(Res.string.unit), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.css())
                    Segments(WeightUnit.entries.map { stringResource(it.label) }, WeightUnit.entries.indexOf(shown), { i ->
                        i?.let {
                            val to = WeightUnit.entries[it]
                            // Back on the unit it opened with, one that followed the app's default does so again.
                            edit { copy(unit = if (to == savedUnit) exercise?.unit else to, bar = turnedBar(bar, shown, to)) }
                        }
                    }, Modifier.width(120.dp), clearable = false)
                }
            }) else null,
        )
        ListBlock(rows)
    }
}

/** The mark, and with Swap chosen the [alternative]. */
@Composable
private fun Programmes(draft: ExerciseDraft, alternative: Exercise?, edit: (ExerciseDraft.() -> ExerciseDraft) -> Unit, onAlternative: () -> Unit) {
    val swap = draft.mark == Mark.Sub
    val footnote = if (swap && alternative != null && !alternative.archived) stringResource(Res.string.alternative_first, alternative.name)
        else stringResource(draft.mark.line)
    ListGroup(stringResource(Res.string.in_my_programmes), footnote = footnote) {
        ListBlock(listOfNotNull<@Composable () -> Unit>(
            {
                PullDownRow(stringResource(Res.string.mark), listOf(Mark.Yes, Mark.Sub, Mark.Test, Mark.No, null), draft.mark,
                    { stringResource(it.label) }, quiet = true) { edit { copy(mark = it) } }
            },
            if (swap) ({
                ListRow(stringResource(Res.string.alternative), value = alternative?.name ?: stringResource(Res.string.choose), chevron = true,
                    elastic = true, onClick = onAlternative)
            }) else null,
        ))
    }
}

/** Archive and Delete, with why one is missing. Nothing until [usage] is read, nor for an archived exercise a workout has. */
@Composable
private fun Ending(exercise: Exercise, usage: Usage?, onArchive: () -> Unit, onDelete: () -> Unit) {
    if (usage == null || (exercise.archived && usage.used)) return
    ListGroup(null, footnote = stringResource(if (usage.used) Res.string.archive_line else Res.string.delete_exercise_line, exercise.name)) {
        ListBlock(listOfNotNull<@Composable () -> Unit>(
            if (exercise.archived) null else ({ ListRow(stringResource(Res.string.archive), tone = RowTone.Action, onClick = onArchive) }),
            if (usage.used) null else ({ ListRow(stringResource(Res.string.delete_exercise), tone = RowTone.Danger, onClick = onDelete) }),
        ))
    }
}

/** Every exercise but [id] to pick the alternative from, None first. */
@Composable
private fun Alternatives(id: Long?, draft: ExerciseDraft, list: LazyListState, onPick: (Long?) -> Unit) {
    val exercises = LocalAppGraph.current.exercises
    val all by remember { exercises.all() }.collectAsState(emptyList())
    var query by remember { mutableStateOf("") }
    // The top again for a new search.
    fun search(text: String) { query = text; list.requestScrollToItem(0) }
    val found = remember(all, query) { alternativeChoices(id, draft.pattern, all, query) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(StriveTheme.spacing.s12)) {
        InputField(query, ::search, Modifier.fillMaxWidth(), stringResource(Res.string.search), StriveIcons.Search, onClear = { search("") })
        Choices(
            listOf(Choice(stringResource(Res.string.none), draft.alternativeId == null) { onPick(null) }) +
                found.map { e -> Choice(e.name, e.id == draft.alternativeId) { onPick(e.id) } },
            list,
        )
    }
}

private class Choice(val label: String, val checked: Boolean, val onClick: () -> Unit)

/** A block of rows with `.check` on the chosen ones, under a [line] (EX-09-muscles). */
@Composable
private fun Choices(choices: List<Choice>, list: LazyListState, line: String? = null) = LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Foot)) {
    if (line != null) item {
        Text(line, Modifier.padding(start = StriveTheme.spacing.s4, end = StriveTheme.spacing.s4, bottom = StriveTheme.spacing.s16),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css())
    }
    itemsIndexed(choices) { i, choice ->
        BlockRow(first = i == 0, last = i == choices.lastIndex) {
            Row(Modifier.listRow(choice.onClick).semantics { selected = choice.checked }, Arrangement.spacedBy(StriveTheme.spacing.s12),
                Alignment.CenterVertically) {
                Text(choice.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.css())
                if (choice.checked) Icon(StriveIcons.Check, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

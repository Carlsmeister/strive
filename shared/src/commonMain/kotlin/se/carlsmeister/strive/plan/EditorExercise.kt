package se.carlsmeister.strive.plan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.weighs
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MenuSeparator
import se.carlsmeister.strive.ui.MorePill
import se.carlsmeister.strive.ui.PullDownRow
import se.carlsmeister.strive.ui.TextPrompt
import se.carlsmeister.strive.ui.ToggleRow
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.workout.AddButton
import se.carlsmeister.strive.workout.ExerciseNote
import se.carlsmeister.strive.workout.RestLine
import se.carlsmeister.strive.workout.RestRows
import se.carlsmeister.strive.workout.RowShape
import se.carlsmeister.strive.workout.SetBadge
import se.carlsmeister.strive.workout.SupersetDialog
import se.carlsmeister.strive.workout.SwipeToDelete
import se.carlsmeister.strive.workout.Tag
import se.carlsmeister.strive.workout.badges
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.numberAsWorking
import se.carlsmeister.strive.workout.previousOf
import se.carlsmeister.strive.workout.setText
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_set
import strive.shared.generated.resources.add_set_rest
import strive.shared.generated.resources.aim_cell
import strive.shared.generated.resources.choose_weight
import strive.shared.generated.resources.col_metres
import strive.shared.generated.resources.col_previous
import strive.shared.generated.resources.col_reps
import strive.shared.generated.resources.col_seconds
import strive.shared.generated.resources.col_set
import strive.shared.generated.resources.cue
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.field_metres
import strive.shared.generated.resources.from_the_log
import strive.shared.generated.resources.move_down
import strive.shared.generated.resources.move_up
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.progression
import strive.shared.generated.resources.remove_exercise
import strive.shared.generated.resources.reorder_named
import strive.shared.generated.resources.rest_all
import strive.shared.generated.resources.rest_change
import strive.shared.generated.resources.rir
import strive.shared.generated.resources.superset_create
import strive.shared.generated.resources.superset_leave
import strive.shared.generated.resources.target_weight

private val SetColumn = 36.dp
private val AimColumn = 66.dp

/** Same for the rest just filled the sets below [from] of the exercise [key]; each time is one of its own. */
internal class Filled(val key: Long, val from: Int)

/**
 * One exercise of [draft] as the editor shows it (PL-05): its header, a row for each set, and Add set; the last of its block ends in the
 * Progression switch of them all. [last] is last time's sets, [foot] the open keypad's height. [onOpen] opens the keypad on a set's value,
 * [onEdit] changes the draft, and [reorder] drags the block by the grip.
 */
@Composable
internal fun EditorExercise(
    e: DraftExercise, draft: TemplateDraft, defaultRest: Int, defaultUnit: WeightUnit, last: List<WorkoutSet>?, typing: Typing?, foot: Dp, filled: Filled?,
    reorder: Reorder, onOpen: (Int, Aim) -> Unit, onEdit: (TemplateDraft.() -> TemplateDraft) -> Unit,
) {
    val exercise = e.exercise
    val sets = exercise.plan.sets
    val block = draft.blocks.first { e in it }
    val plans = block.map { it.exercise.plan }
    val place = block.indexOf(e)
    val ends = place == block.lastIndex
    val swedish = Locale.current.language == "sv"
    val own = typing?.takeIf { it.key == e.key }
    val fill = filled?.takeIf { it.key == e.key }
    val space = StriveTheme.spacing
    val focus = LocalFocusManager.current
    // Only working and failure sets take a target weight, so without one there is nothing to choose for.
    val weighed = sets.indexOfFirst { it.kind.numbered }.takeIf { exercise.type.weighs }?.takeIf { it >= 0 }
    val weightRow = weighed != null && (e.weighing || sets.any { it.weight != null })

    Header(e, draft, defaultRest, if (weighed != null && !weightRow) ({ onEdit { change(e.key) { it.copy(weighing = true) } } }) else null, reorder, onEdit)
    AimLabels(aims(exercise.type))
    val kinds = exercise.kinds()
    val badges = badges(kinds)
    sets.forEachIndexed { i, set ->
        // A set has no id. A new count gives every row a new state, or the row under a deleted one would take over its swipe.
        key(sets.size, i) {
            val remove = { onEdit { sets(e.key) { it.filterIndexed { j, _ -> j != i } } } }
            val removeWord = stringResource(Res.string.name_time, stringResource(Res.string.delete), "${stringResource(Res.string.col_set)} ${badges[i]}")
            val row: @Composable ((() -> Unit) -> Unit) -> Unit = { guard ->
                val flash = flash(fill, i)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 38.dp).background(MaterialTheme.colorScheme.background)
                        // A screen reader cannot swipe. Merged, or the row is no element of its own and never offers the action.
                        .then(if (sets.size == 1) Modifier else Modifier.semantics(mergeDescendants = true) {
                            customActions = listOf(CustomAccessibilityAction(removeWord) { remove(); true })
                        }),
                    Arrangement.spacedBy(space.s8), Alignment.CenterVertically,
                ) {
                    SetBadge(badges[i], set.kind, numberAsWorking(kinds, i), { kind -> onEdit { sets(e.key) { it.withKind(i, kind) } } },
                        guard = { open -> guard { focus.clearFocus(); open() } })
                    Text(previousOf(kinds, i, last)?.let { setText(it, exercise.type, swedish) } ?: "–", Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.css(), maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    for (aim in aims(exercise.type)) {
                        val open = own?.takeIf { it.set == i && it.aim == aim }
                        val value = set.field(aim, defaultRest, swedish).text
                        val spoken = stringResource(if (aim == Aim.Metres) Res.string.field_metres else aim.column)
                        AimCell(
                            stringResource(Res.string.aim_cell, spoken, exercise.name, badges[i]),
                            // What is typed so far, as "8–" is not a value yet; every other cell reads the draft.
                            open?.field?.text ?: value.ifEmpty { if (aim == Aim.Rir && set.kind == SetKind.Warmup) "–" else "" },
                            focused = open != null, caret = open?.field?.fresh == false, flash, foot,
                        ) { guard { onOpen(i, aim) } }
                    }
                }
            }
            if (sets.size == 1) row { it() }
            else SwipeToDelete(RowShape, remove) { row { tap(it) } }
        }
        if (plans.restsAfter(place, i)) {
            val open = own?.set == i && own.aim == Aim.Rest
            val letter = if (block.size > 1) "${'A' + place}" else ""
            Box(Modifier.clearOf(open, foot)) {
                RestLine(set.rest ?: defaultRest, now = open, stringResource(Res.string.rest_change, letter + badges[i]), tight = true) { onOpen(i, Aim.Rest) }
            }
        }
    }
    AddButton(
        if (ends) stringResource(Res.string.add_set_rest, clock((sets.lastOrNull()?.rest ?: defaultRest).toLong())) else stringResource(Res.string.add_set),
        40.dp, MaterialTheme.shapes.medium, Modifier.padding(top = 6.dp),
    ) { onEdit { sets(e.key) { it.addCopy() } } }
    val rows = listOfNotNull<@Composable () -> Unit>(
        if (weightRow) ({
            val weight = targetWeight(exercise, defaultUnit)
            val open = own?.takeIf { it.aim == Aim.Weight }
            Box(Modifier.clearOf(open != null, foot)) {
                PullDownRow(
                    stringResource(Res.string.target_weight), listOf(false, true), weight != null,
                    { stringResource(if (it) Res.string.choose_weight else Res.string.from_the_log) }, quiet = open == null,
                    value = (if (open == null) weight else open.field.text.ifEmpty { null }) ?: stringResource(Res.string.from_the_log),
                ) { choose ->
                    // The row stays while the weight is emptied, on the way to another one too.
                    onEdit { change(e.key) { it.copy(weighing = true) }.sets(e.key) { if (choose) it else it.weigh(null) } }
                    if (choose) onOpen(weighed, Aim.Weight)
                }
            }
        }) else null,
        if (ends) ({
            ToggleRow(stringResource(Res.string.progression), block.all { it.exercise.plan.progression }, { on -> onEdit { progress(e.key, on) } },
                Modifier.padding(horizontal = space.s16, vertical = space.s12))
        }) else null,
    )
    if (rows.isNotEmpty()) ListBlock(rows, Modifier.padding(top = space.s8))
}

/** `.exh`: the name, ⋯ and the grip, with the cue under them. [onWeigh] shows the Target weight row; null where it stands already or cannot. */
@Composable
private fun Header(e: DraftExercise, draft: TemplateDraft, defaultRest: Int, onWeigh: (() -> Unit)?, reorder: Reorder,
                   onEdit: (TemplateDraft.() -> TemplateDraft) -> Unit) {
    val exercise = e.exercise
    val blocks = draft.blocks
    val at = blocks.indexOfFirst { e in it }
    val block = blocks[at]
    val place = block.indexOf(e)
    val rests = place == block.lastIndex || block.map { it.exercise.plan }.let { plans -> exercise.plan.sets.indices.any { plans.restsAfter(place, it) } }
    val others = draft.exercises.filter { it.key != e.key }
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var menu by remember { mutableStateOf(false) }
    var restMenu by remember { mutableStateOf(false) }
    var cueing by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    fun close() { menu = false; restMenu = false }
    // The ways the block can go, in words and in places.
    val moves = listOfNotNull(
        if (at > 0) stringResource(Res.string.move_up, exercise.name) to -1 else null,
        if (at < blocks.lastIndex) stringResource(Res.string.move_down, exercise.name) to 1 else null,
    )
    Column(Modifier.padding(top = StriveTheme.spacing.s16), Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8), verticalAlignment = Alignment.CenterVertically) {
            if (block.size > 1) Tag("${'A' + place}")
            Text(exercise.name, Modifier.weight(1f).padding(vertical = 6.dp).semantics { heading() }, color = colors.primary,
                style = MaterialTheme.typography.titleMedium.css())
            Box {
                MorePill(stringResource(Res.string.options_for, exercise.name), { focus.clearFocus(); menu = true })
                GlassMenu(menu, ::close) {
                    if (restMenu) RestRows(exercise.plan.sets.map { it.rest ?: defaultRest }, onBack = { restMenu = false }) { rest ->
                        close()
                        onEdit { sets(e.key) { sets -> sets.map { it.copy(rest = rest) } } }
                    } else {
                        MenuRow(stringResource(Res.string.cue), { close(); cueing = true }, icon = StriveIcons.Note)
                        if (rests) MenuRow(stringResource(Res.string.rest_all), { restMenu = true }, icon = StriveIcons.ChevR)
                        if (onWeigh != null) MenuRow(stringResource(Res.string.target_weight), { close(); onWeigh() }, icon = StriveIcons.Lift)
                        for ((word, by) in moves) MenuRow(word, { close(); onEdit { step(e.key, by) } },
                            icon = if (by < 0) StriveIcons.ArrowUp else StriveIcons.ArrowDown)
                        if (block.size > 1) MenuRow(stringResource(Res.string.superset_leave), { close(); onEdit { leave(e.key) } }, icon = StriveIcons.Link)
                        else if (others.isNotEmpty()) MenuRow(stringResource(Res.string.superset_create), { close(); pairing = true }, icon = StriveIcons.Link)
                        MenuSeparator()
                        MenuRow(stringResource(Res.string.remove_exercise), { close(); onEdit { remove(e.key) } }, icon = StriveIcons.Trash, danger = true)
                    }
                }
            }
            if (moves.isNotEmpty()) {
                val label = stringResource(Res.string.reorder_named, exercise.name)
                val touch = StriveTheme.sizes.touch
                // 32 dp on the page, as drawn, and 44 to the touch.
                Box(
                    Modifier.layout { m, _ ->
                        val box = m.measure(Constraints.fixed(touch.roundToPx(), touch.roundToPx()))
                        val drawn = 32.dp.roundToPx()
                        layout(drawn, drawn) { box.place((drawn - box.width) / 2, (drawn - box.height) / 2) }
                    }.lifts(reorder, e.key).semantics {
                        contentDescription = label
                        // A screen reader cannot drag.
                        customActions = moves.map { (word, by) -> CustomAccessibilityAction(word) { onEdit { step(e.key, by) }; true } }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(StriveIcons.Grip, contentDescription = null, Modifier.size(20.dp), tint = colors.onSurface)
                }
            }
        }
        if (exercise.plan.cue.isNotBlank()) ExerciseNote(stringResource(Res.string.cue), exercise.plan.cue)
    }
    if (cueing) TextPrompt(stringResource(Res.string.cue), exercise.plan.cue, onSave = { cue ->
        cueing = false
        onEdit { change(e.key) { d -> d.plan { it.copy(cue = cue) } } }
    }, onDismiss = { cueing = false }, singleLine = false)
    if (pairing) SupersetDialog(exercise.name, others.map { it.key to it.exercise.name }, { other -> onEdit { join(e.key, other) } }) { pairing = false }
}

/** Finds the block in the draft it changes, not the one on screen: a drop that was still settling may just have moved it. */
private fun TemplateDraft.step(key: Long, by: Int): TemplateDraft = blockOf(key).let { move(it, it + by) }

private val Aim.column get() = when (this) {
    Aim.Reps -> Res.string.col_reps
    Aim.Metres -> Res.string.col_metres
    Aim.Seconds -> Res.string.col_seconds
    else -> Res.string.rir
}

/** `.egrid.h`: Set, Previous and the [aims]. */
@Composable
private fun AimLabels(aims: List<Aim>) {
    val style = MaterialTheme.typography.bodySmall.css().copy(fontWeight = FontWeight.SemiBold)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        Text(stringResource(Res.string.col_set), Modifier.width(SetColumn), color = grey, style = style, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.col_previous), Modifier.weight(1f), color = grey, style = style)
        for (aim in aims) Text(stringResource(aim.column), Modifier.width(AimColumn), color = grey, style = style, textAlign = TextAlign.Center)
    }
}

/** `.egrid .cell`: a value, which a tap opens the keypad on. [flash] washes it in primary as the open one is. */
@Composable
private fun AimCell(label: String, text: String, focused: Boolean, caret: Boolean, flash: State<Float>, foot: Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val ring = StriveTheme.borders.focus
    val wash = colors.primary.copy(alpha = .28f)
    Row(
        Modifier.clearOf(focused, foot).width(AimColumn).height(34.dp).clip(shape)
            .drawBehind { drawRect(if (focused) wash else lerp(colors.surfaceContainerHigh, wash, flash.value)) }
            .then(if (focused) Modifier.border(ring, colors.primary, shape) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label; selected = focused; if (text.isNotEmpty()) stateDescription = text }
            .padding(horizontal = ring),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.bodyLarge.css().copy(lineHeight = TextUnit.Unspecified)
        // A range too wide for its cell shrinks instead of losing a digit.
        Text(text, Modifier.weight(1f, fill = false), color = colors.onSurface, maxLines = 1, style = style,
            autoSize = TextAutoSize.StepBased(with(LocalDensity.current) { 10.dp.toSp() }, style.fontSize))
        if (caret) Box(Modifier.padding(start = 1.dp).size(ring, 16.dp).background(colors.primary))
    }
}

/** 1 as Same for the rest fills the set at [i], then down to 0: each row 40 ms after the one above, or all at once under Reduce Motion. */
@Composable
private fun flash(filled: Filled?, i: Int): State<Float> {
    val reduceMotion = StriveTheme.reduceMotion
    val flash = remember { Animatable(0f) }
    LaunchedEffect(filled) {
        flash.snapTo(0f)
        if (filled == null || i <= filled.from) return@LaunchedEffect
        if (!reduceMotion) delay((i - filled.from - 1L) * Motion.staggerMillis)
        flash.snapTo(1f)
        flash.animateTo(0f, tween(400, easing = EaseOut))
    }
    return flash.asState()
}

/** Scrolls what it is on clear of the keypad, [foot] tall, when that opens on it. */
@Composable
private fun Modifier.clearOf(focused: Boolean, foot: Dp): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val under = with(LocalDensity.current) { foot.toPx() }
    LaunchedEffect(focused, under) { if (focused && under > 0f) requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + under)) }
    return bringIntoViewRequester(requester).onSizeChanged { size = it }
}

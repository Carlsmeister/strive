package se.carlsmeister.strive.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.Load
import se.carlsmeister.strive.data.hundredths
import se.carlsmeister.strive.data.load
import se.carlsmeister.strive.data.weightOf
import se.carlsmeister.strive.data.loggable
import se.carlsmeister.strive.data.plateKeys
import se.carlsmeister.strive.library.kilos
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.Segments
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.close
import strive.shared.generated.resources.col_seconds
import strive.shared.generated.resources.field_added_step
import strive.shared.generated.resources.field_metres
import strive.shared.generated.resources.field_reps
import strive.shared.generated.resources.field_weight
import strive.shared.generated.resources.field_weight_step
import strive.shared.generated.resources.log
import strive.shared.generated.resources.log_next
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.next
import strive.shared.generated.resources.rir
import strive.shared.generated.resources.rest
import strive.shared.generated.resources.save
import strive.shared.generated.resources.save_change
import strive.shared.generated.resources.dock_drop
import strive.shared.generated.resources.dock_rest_after
import strive.shared.generated.resources.dock_set
import strive.shared.generated.resources.dock_warmup
import se.carlsmeister.strive.theme.TextSizeUpTo

/** The values a set can record. Weight's label depends on the exercise (#58). */
internal enum class Value(val label: StringResource?, val decimals: Boolean) {
    Weight(null, true), Reps(Res.string.field_reps, false),
    Seconds(Res.string.col_seconds, false), Metres(Res.string.field_metres, true),
    /** The rest after the set, last in Nästa's order (Q16, Q17). */
    Rest(Res.string.rest, false),
}

/** The values a set of each type records, in the order Nästa walks them (Q16). */
internal fun values(type: ExerciseType): List<Value> = when (type) {
    ExerciseType.WeightReps, ExerciseType.BodyweightReps -> listOf(Value.Weight, Value.Reps)
    ExerciseType.Reps -> listOf(Value.Reps)
    ExerciseType.Time -> listOf(Value.Seconds)
    ExerciseType.Distance -> listOf(Value.Weight, Value.Metres, Value.Seconds)
} + Value.Rest

/** The rest field's place in the dock, last after the values (Q16, Q17). */
internal fun restField(type: ExerciseType) = values(type).lastIndex

/**
 * The fields the dock draws in its rows, by their place in [values]. With the [keypad] open rest is the last of them, where Nästa goes;
 * closed, it shares a row with RIR (#17, addition to choice 2), or sits among the fields on a type without RIR. A [past] set has none.
 */
internal fun dockFieldsShown(type: ExerciseType, keypad: Boolean, past: Boolean): List<Int> =
    values(type).indices.filter { it != restField(type) || !past && (keypad || !type.hasRir()) }

internal fun ExerciseType.hasRir() = this == ExerciseType.WeightReps || this == ExerciseType.BodyweightReps || this == ExerciseType.Reps

private fun WorkoutSet.read(v: Value) = when (v) {
    Value.Weight -> weight
    Value.Reps -> reps?.toDouble()
    Value.Seconds -> seconds?.toDouble()
    Value.Metres -> metres
    Value.Rest -> rest?.toDouble()
}

private fun WorkoutSet.write(v: Value, d: Double?) = when (v) {
    Value.Weight -> copy(weight = d)
    Value.Reps -> copy(reps = d?.toInt())
    Value.Seconds -> copy(seconds = d?.toInt())
    Value.Metres -> copy(metres = d)
    Value.Rest -> copy(rest = d?.toInt())
}

private fun Value.parse(f: Field) = if (this == Value.Seconds || this == Value.Rest) restSeconds(f.text)?.toDouble() else f.value

/** Whether a set can be logged without this value. */
internal fun Value.optional(type: ExerciseType): Boolean = when (this) {
    Value.Rest -> true
    Value.Weight -> type == ExerciseType.BodyweightReps || type == ExerciseType.Distance
    Value.Seconds -> type == ExerciseType.Distance
    Value.Reps, Value.Metres -> false
}

/** The field after the key [k]. */
internal fun Value.typed(f: Field, k: Char, separator: Char): Field = when (this) {
    Value.Rest -> restKey(f, k)
    Value.Seconds -> restKey(f, k, digits = 5)
    else -> f.key(k, decimals, separator)
}

/** The dock's fields as they open on the set, in [values]' order; one with no value is empty, and a rest not set shows the default. */
internal fun WorkoutSet.dockFields(type: ExerciseType, defaultRest: Int, swedish: Boolean): List<Field> = values(type).map { v ->
    Field(when (v) {
        Value.Rest -> minutes(restOf(this, defaultRest))
        Value.Seconds -> seconds?.let(::minutes)
        else -> read(v)?.let { kilos(it, swedish) }
    } ?: "")
}

/** The set with what the dock's fields say. An optional value of 0 is none, except the rest: a rest of 0 is one. */
internal fun WorkoutSet.entered(type: ExerciseType, texts: List<Field>): WorkoutSet = values(type).foldIndexed(this) { i, s, v ->
    s.write(v, v.parse(texts[i]).takeUnless { it == 0.0 && v != Value.Rest && v.optional(type) })
}

/** The first field that must have a value before the set can be logged and has none; null when none is missing. */
internal fun missing(type: ExerciseType, texts: List<Field>): Int? =
    values(type).withIndex().firstOrNull { (i, v) -> !v.optional(type) && v.parse(texts[i]) == null }?.index

/**
 * The logging dock (#17 S3, D3, K3): closed until a set is tapped, closed again by its grabber, a tap outside or Back. The fields show
 * − and + until one is tapped; then the keypad takes over and Nästa walks the fields, becoming Logga › on the last (Q16). A type without
 * RIR has Rest among its fields (#93). Opened from a rest line it changes without logging: [logs] false, and its button says Spara.
 * Otherwise, on a set already logged, it says Spara ändring, on the keypad's last field too. A past workout's set says the same
 * (WO-25-dock); there [day] ends the title and there is no Rest. With a bar, the bar line loads the weight field from the gym's [plates]
 * and its menu changes the bar through [onBar] (#48, WO-04-new). Its text grows to twice its size at most, so that four fields, the
 * keypad and Log fit a portrait iPhone from 812 pt tall; an iPhone SE is too short (#93).
 */
@Composable
internal fun Dock(exercise: SessionExercise, unit: WeightUnit, set: WorkoutSet, defaultRest: Int, haze: HazeState, onSave: (WorkoutSet) -> Unit, onClose: () -> Unit,
                  plates: List<Double>, onBar: (Double?) -> Unit, field: Int? = null, logs: Boolean = true, day: String? = null) = TextSizeUpTo(2f) {
    val space = StriveTheme.spacing
    val swedish = Locale.current.language == "sv"
    val separator = if (swedish) ',' else '.'
    val fields = values(exercise.type)
    val opened = set.dockFields(exercise.type, defaultRest, swedish)
    val restShown = opened.last()
    var texts by remember(set.id) { mutableStateOf(opened) }
    var focus by remember(set.id) { mutableStateOf(field) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var more by remember(set.id) { mutableStateOf((set.rir ?: 0) >= 4) }
    // Ruling 8 (#48): the plates keyed per side in plate mode, innermost first; null outside it. Another field or another bar leaves plate mode.
    var keyed by remember(set.id, focus, exercise.bar) { mutableStateOf<List<Double>?>(null) }

    fun stepOf(v: Value) = when (v) {
        Value.Weight -> exercise.step ?: 2.5
        Value.Reps -> 1.0
        Value.Seconds -> 5.0
        Value.Metres -> 50.0
        Value.Rest -> 15.0
    }

    // Ruling 2 (#58): the weight always names its unit, and names the step too when no bar line shows it. A bodyweight exercise's says it
    // is added, so nobody types their body weight there (#93).
    val unitText = stringResource(unit.label)
    val stepText = kilos(stepOf(Value.Weight), swedish)
    val weight = when {
        exercise.type == ExerciseType.BodyweightReps -> stringResource(Res.string.field_added_step, unitText, stepText)
        exercise.bar == null -> stringResource(Res.string.field_weight_step, unitText, stepText)
        else -> stringResource(Res.string.field_weight, unitText)
    }

    fun edit(i: Int, f: Field) {
        texts = texts.toMutableList().also { it[i] = f }
    }

    fun step(i: Int, by: Int) {
        val v = fields[i]
        val change = by * stepOf(v)
        edit(i, if (v == Value.Seconds || v == Value.Rest) restStep(texts[i], change.toInt()) else texts[i].step(change, separator))
    }

    fun log() {
        val filled = set.entered(exercise.type, texts)
            // An untouched rest stays the default, so a new default in Settings still reaches it.
            .let { if (texts.last().text == restShown.text) it.copy(rest = set.rest) else it }
            .copy(rir = rir, done = true)
        // Something missing: go to the first empty field the set needs instead of logging half a set.
        if (!logs) onSave(filled.copy(done = set.done)) else if (filled.loggable(exercise.type)) onSave(filled) else focus = missing(exercise.type, texts)
    }

    @Composable
    fun field(i: Int, modifier: Modifier, steppers: Boolean) = Column(modifier, verticalArrangement = Arrangement.spacedBy(space.s4)) {
        val v = fields[i]
        val label = v.label?.let { stringResource(it) } ?: weight
        Text(label, style = MaterialTheme.typography.labelMedium.board(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        NumberField(
            label, texts[i].text, focused = focus == i, fresh = texts[i].fresh, steppers = steppers, plain = keyed != null,
            onTap = { focus = i; edit(i, texts[i].copy(fresh = true)) },
            onStep = { by -> step(i, by) },
        )
    }

    // P7. A warm-up or drop set has no number, so the dock names its kind, also from the rest line after it.
    val n = numberAsWorking(exercise.sets, exercise.sets.indexOfFirst { it.id == set.id })
    val title = when {
        set.kind == SetKind.Warmup -> stringResource(Res.string.dock_warmup, exercise.name)
        set.kind == SetKind.Drop -> stringResource(Res.string.dock_drop, exercise.name)
        !logs -> stringResource(Res.string.dock_rest_after, exercise.name, n)
        else -> stringResource(Res.string.dock_set, exercise.name, n)
    }

    DockPanel(if (day != null) stringResource(Res.string.name_time, title, day) else title, close = stringResource(Res.string.close), haze, onClose) {
        val f = focus
        val shown = dockFieldsShown(exercise.type, keypad = f != null, past = day != null)
        // Four fields stand two by two.
        for (row in shown.chunked(if (shown.size == 4) 2 else shown.size)) {
            // From the bottom, so a label that wraps does not push its field below its neighbour's.
            Row(horizontalArrangement = Arrangement.spacedBy(space.s12), verticalAlignment = Alignment.Bottom) {
                for (i in row) field(i, Modifier.weight(1f), steppers = f == null)
            }
        }

        val bar = exercise.bar
        if (bar != null && exercise.type == ExerciseType.WeightReps) {
            // An empty or unparsable weight loads as the bar alone; a partly typed one loads as the number it reads so far.
            val weight = texts[fields.indexOf(Value.Weight)].value ?: bar
            val fewest = remember(weight, bar, plates) { load(weight, bar, plates) }
            // In plate mode the sleeve draws the plates as keyed, the last one keyed `primary`, while they make the field's weight; the
            // empty seed of a weight the plates cannot make (ruling 8) draws the fewest load, which says so.
            val drawn = keyed?.takeIf { weightOf(bar, it).hundredths() == weight.hundredths() }
            BarLine(drawn?.let { Load.Plates(it) } ?: fewest, unit.plateKeys, bar, unit, newest = drawn?.lastIndex, onBar = onBar)
        }

        if (f == null) {
            if (exercise.type.hasRir()) Row(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.s4)) {
                    Text(stringResource(Res.string.rir), style = MaterialTheme.typography.labelMedium.board(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // The board's inline `height: 52px`, level with the rest field beside it; a past set's row, without one, has it too.
                    RirSegments(rir, more, onRir = { rir = it }, onMore = { more = it }, Modifier.height(52.dp))
                }
                if (day == null) field(fields.lastIndex, Modifier.weight(1f), steppers = true)
            }
            // The 4 to 10 row stays open on the value picked (WO-04-rir4); 4+ closes it.
            if (more) RirMore(rir, onRir = { rir = it }, onMore = {})
            Button(::log, Modifier.fillMaxWidth().heightIn(min = ButtonHeight), shape = MaterialTheme.shapes.large) {
                Text(stringResource(if (!logs) Res.string.save else if (set.done || day != null) Res.string.save_change else Res.string.log))
            }
        } else {
            val v = fields[f]
            // Plates are keyed on the weight of an exercise with a bar.
            val plateBar = exercise.bar?.takeIf { v == Value.Weight && exercise.type == ExerciseType.WeightReps }
            fun seed(bar: Double) = (load(texts[f].value ?: bar, bar, plates) as? Load.Plates)?.perSide ?: emptyList()
            fun keyPlates(list: List<Double>) {
                val bar = plateBar ?: return
                keyed = list
                edit(f, Field(kilos(weightOf(bar, list), swedish), fresh = false))
            }
            Keypad(
                separator = separator.takeIf { v.decimals },
                plateKeys = unit.plateKeys.takeIf { plateBar != null },
                gym = plates,
                unit = unitText,
                plateMode = keyed != null,
                onPlateMode = { on -> keyed = if (on && plateBar != null) seed(plateBar) else null },
                onPlate = { p -> keyPlates(keyed.orEmpty() + p) },
                onPlateBack = { keyPlates(keyed.orEmpty().dropLast(1)) },
                onEmpty = { keyPlates(emptyList()) },
                onKey = { k -> edit(f, v.typed(texts[f], k, separator)) },
                // A step in plate mode reloads the stepped weight with the fewest plates, so the sleeve keeps drawing the field.
                onStep = { by -> step(f, by); if (keyed != null && plateBar != null) keyed = seed(plateBar) },
                onHide = { focus = null },
            )
            val last = f == shown.last()
            Button(
                { if (last) log() else focus = f + 1 }, Modifier.fillMaxWidth().heightIn(min = ButtonHeight),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(when {
                    !last -> Res.string.next
                    !logs -> Res.string.save
                    set.done || day != null -> Res.string.save_change
                    else -> Res.string.log_next
                }))
            }
        }
    }
}

/**
 * `.nf`: a field 52 tall on surface-container-highest, ringed in primary while focused (#16 I3); − and + beside the number while the
 * keypad is closed. Focused and fresh, the number sits on a primary wash, as the first key replaces it (`.v.fresh`); focused and typed
 * into, a caret follows it. [plain] shows neither: the plate keys write the number whole (WO-05-plates).
 */
@Composable
private fun NumberField(
    label: String, text: String, focused: Boolean, fresh: Boolean, steppers: Boolean, onTap: () -> Unit, onStep: (Int) -> Unit, plain: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val space = StriveTheme.spacing
    Row(
        Modifier.fillMaxWidth().heightIn(min = StriveTheme.sizes.touch + 8.dp)
            .background(colors.surfaceContainerHighest, MaterialTheme.shapes.medium)
            .border(StriveTheme.borders.focus, if (focused) colors.primary else Color.Transparent, MaterialTheme.shapes.medium)
            // The whole 52 tall field takes the tap and carries the label; − and + inside it keep their own targets.
            .clickable(onClick = onTap).semantics { contentDescription = label }
            // CSS's 2 border sits outside the 4 padding, transparent while not focused.
            .padding(space.s4 + StriveTheme.borders.focus),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (steppers) StepKey("−", "$label −") { onStep(-1) }
        Row(
            Modifier.weight(1f)
                .then(if (focused && fresh && !plain) Modifier.padding(horizontal = 6.dp).background(colors.primary.copy(alpha = .28f), RoundedCornerShape(6.dp)) else Modifier)
                .padding(vertical = space.s4),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            // A number too wide for its field shrinks instead of losing a digit, to 12 dp at least: in sp the smallest size would grow
            // with the text size, past what fits. Weighted, it leaves the caret its room.
            val style = MaterialTheme.typography.titleLarge.board()
            Text(
                text.ifEmpty { "–" }, Modifier.weight(1f, fill = false).alignByBaseline(), style = style, maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = with(LocalDensity.current) { 12.dp.toSp() }, maxFontSize = style.fontSize),
                color = if (text.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
            )
            // `.caret`: 2 × 20 in primary, 1 after the number, its foot 4 under the baseline (`vertical-align: -4px`).
            // Drawn still: the screen keeps one clock (#42).
            val foot = with(LocalDensity.current) { 4.dp.roundToPx() }
            if (focused && !fresh && !plain) Box(
                Modifier.alignBy { it.measuredHeight - foot }.padding(start = 1.dp).size(2.dp, 20.dp).background(colors.primary),
            )
        }
        if (steppers) StepKey("+", "$label +") { onStep(1) }
    }
}

/** `.stepk`: drawn 36 round, tapped across 44 around it without moving anything drawn. */
@Composable
private fun StepKey(label: String, description: String, onClick: () -> Unit) {
    val touch = StriveTheme.sizes.touch
    Box(
        Modifier.layout { m, _ ->
            val tap = m.measure(Constraints.fixed(touch.roundToPx(), touch.roundToPx()))
            val drawn = 36.dp.roundToPx()
            layout(drawn, drawn) { tap.place((drawn - tap.width) / 2, (drawn - tap.height) / 2) }
        }.clickable(onClick = onClick).semantics { contentDescription = description }
            .padding((touch - 36.dp) / 2).background(MaterialTheme.colorScheme.surface, ShapeFull),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
}

/** RIR 0 · 1 · 2 · 3 · 4+; 4+ opens 4 to 10, and then shows the value picked (#17, change to Q13.3). */
@Composable
internal fun RirRow(rir: Int?, more: Boolean, onRir: (Int?) -> Unit, onMore: (Boolean) -> Unit, label: Boolean = true, compact: Boolean = false) {
    val space = StriveTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(space.s4)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.s8)) {
            if (label) Text(stringResource(Res.string.rir), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RirSegments(rir, more, onRir, onMore, Modifier.weight(1f), compact)
        }
        if (more) RirMore(rir, onRir, onMore, compact)
    }
}

@Composable
internal fun RirSegments(rir: Int?, more: Boolean, onRir: (Int?) -> Unit, onMore: (Boolean) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val high = rir != null && rir >= 4
    Segments(
        listOf("0", "1", "2", "3", if (high) "$rir" else "4+"), selected = if (high) 4 else rir,
        onSelect = { i ->
            when {
                i == 4 -> onMore(!more)
                i == null && high -> { onRir(null); onMore(false) }
                else -> { onRir(i); onMore(false) }
            }
        },
        modifier = modifier, compact = compact,
    )
}

@Composable
internal fun RirMore(rir: Int?, onRir: (Int?) -> Unit, onMore: (Boolean) -> Unit, compact: Boolean = false) =
    Segments((4..10).map { "$it" }, selected = rir?.minus(4)?.takeIf { it >= 0 }, onSelect = { i -> onRir(i?.plus(4)); onMore(false) },
        modifier = Modifier.fillMaxWidth(), compact = compact)

/**
 * The dock's 28 dp top corners. `.dock` keeps only `.glass`'s top border, so the outline runs 1 dp past the sides and the foot:
 * glass draws its hairline inside the outline, and there it falls off screen everywhere but the top.
 */
internal val DockShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { 28.dp.toPx() }
        val e = with(density) { 1.dp.toPx() }
        return Outline.Generic(Path().apply {
            moveTo(-e, size.height + e)
            lineTo(-e, r)
            arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            arcTo(Rect(size.width - 2 * r, 0f, size.width, 2 * r), 270f, 90f, false)
            lineTo(size.width + e, r)
            lineTo(size.width + e, size.height + e)
            close()
        })
    }
}

/** `.btn`'s min-height. */
private val ButtonHeight = 50.dp
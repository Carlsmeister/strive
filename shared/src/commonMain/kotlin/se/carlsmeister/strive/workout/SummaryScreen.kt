package se.carlsmeister.strive.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.SetKind
import se.carlsmeister.strive.data.TemplateUpdate
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.data.unitIn
import se.carlsmeister.strive.plan.SaveTemplatePrompt
import se.carlsmeister.strive.plan.UpdateTemplatePrompt
import se.carlsmeister.strive.plan.rirGoal
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.TextSizeUpTo
import se.carlsmeister.strive.theme.calm
import se.carlsmeister.strive.theme.win
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.BarButton
import se.carlsmeister.strive.ui.InputField
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.ListRow
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.Segments
import se.carlsmeister.strive.ui.Stat
import se.carlsmeister.strive.ui.StatTiles
import se.carlsmeister.strive.ui.listRow
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.best_set
import strive.shared.generated.resources.change_end
import strive.shared.generated.resources.change_start
import strive.shared.generated.resources.collapse
import strive.shared.generated.resources.delta_reps
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.ended
import strive.shared.generated.resources.exercises_title
import strive.shared.generated.resources.expand
import strive.shared.generated.resources.min_unit
import strive.shared.generated.resources.months
import strive.shared.generated.resources.nailed_it
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.note
import strive.shared.generated.resources.off_script
import strive.shared.generated.resources.rir_goal
import strive.shared.generated.resources.rir_of
import strive.shared.generated.resources.rpe_question
import strive.shared.generated.resources.same_as_last
import strive.shared.generated.resources.save_as_template
import strive.shared.generated.resources.session_note
import strive.shared.generated.resources.set_failure
import strive.shared.generated.resources.started
import strive.shared.generated.resources.tile_records
import strive.shared.generated.resources.tile_rir
import strive.shared.generated.resources.tile_sets
import strive.shared.generated.resources.tile_time
import strive.shared.generated.resources.vs_last
import strive.shared.generated.resources.week
import strive.shared.generated.resources.week_row
import strive.shared.generated.resources.weekdays
import kotlin.math.abs
import kotlin.time.Instant

internal fun local(ms: Long): LocalDateTime = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault())

internal fun hhmm(t: LocalDateTime) = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"

/** "Lördag 24 oktober". */
@Composable
internal fun dayHeading(t: LocalDateTime) =
    "${stringArrayResource(Res.array.weekdays)[t.dayOfWeek.isoDayNumber - 1]} ${t.day} ${stringArrayResource(Res.array.months)[t.month.number - 1]}"

/**
 * The summary after a workout (WO-21) and the session detail from History (WO-24), one screen: a headline, four tiles, RPE and the note,
 * the exercises folded to their best set against last time's, then the times. [after] a workout it ends in Done and the times can be
 * corrected, and one without a template can be saved as one, which [onSaved] follows; from History, back names [parent] and [onEdit] opens
 * the edit. The save runs in [saves], which outlives the screen: cut off by Done, it could be lost. While [update] names what the workout
 * changed in its template, Done and the system's back ask about that first (WO-22), and either answer closes; Update writes in [saves] too.
 */
@Composable
internal fun SummaryScreen(id: Long, padding: PaddingValues, after: Boolean, parent: String?, saves: CoroutineScope, onClose: () -> Unit,
                           onEdit: () -> Unit = {}, onSaved: () -> Unit = {}, update: TemplateUpdate? = null) {
    val graph = LocalAppGraph.current
    val sessions = graph.sessions
    val workout by remember(id) { sessions.workout(id) }.collectAsState(null)
    // Null until read, and nothing under the bar is drawn before they are: a comparison that came in late would move the rows, and an
    // exercise without a unit of its own would flash kg to a user with lb.
    val previous by remember(id) { sessions.previous(id) }.collectAsState(null)
    val defaultUnit by remember { graph.settings.defaultUnit() }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val space = StriveTheme.spacing
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    // The time being corrected, by its prompt's title.
    var correcting by remember { mutableStateOf<StringResource?>(null) }
    var naming by remember { mutableStateOf(false) }
    // After a workout there is no shell whose glass source this screen is in, so it is its own, for the prompts' glass.
    val haze = rememberHazeState()
    val source = if (after) Modifier.hazeSource(haze).background(MaterialTheme.colorScheme.background) else Modifier
    val focus = LocalFocusManager.current
    var asking by remember { mutableStateOf(false) }
    // The screen is still there while it slides away after an answer, and then Done and back must not ask again.
    var answered by remember { mutableStateOf(false) }
    val question = update.takeUnless { answered }
    fun ask() { focus.clearFocus(); asking = true }
    // Added after the navigation's own handler, so it is asked first.
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = question != null, onBackCompleted = ::ask)
    // Return adds a line to the note, so a tap outside it closes the keyboard.
    // A segment, a tappable row or a button consumes its tap, so each clears the focus itself.
    Column(Modifier.fillMaxSize().then(source).pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }.padding(top = padding.calculateTopPadding())) {
        NavBar(if (after || scrolled) workout?.name.orEmpty() else "", back = parent, onBack = onClose, glassed = scrolled) {
            if (after) BarButton(stringResource(Res.string.done), if (question != null) ::ask else onClose, filled = true) else NavText(stringResource(Res.string.edit), onEdit)
        }
        val w = workout ?: return@Column
        val last = previous ?: return@Column
        val unit = defaultUnit ?: return@Column
        Column(
            Modifier.verticalScroll(scroll).padding(horizontal = space.s16).padding(top = space.s8, bottom = padding.calculateBottomPadding() + space.s24),
            verticalArrangement = Arrangement.spacedBy(space.s16),
        ) {
            Summary(w, last, unit, after, onCorrect = { focus.clearFocus(); correcting = it })
            // Without a set outside its skipped exercises the template would be empty.
            if (after && w.templateId == null && w.sets > 0)
                ActionButton(stringResource(Res.string.save_as_template), { focus.clearFocus(); naming = true }, Modifier.fillMaxWidth(), icon = StriveIcons.Copy)
        }
    }
    val w = workout ?: return
    CompositionLocalProvider(LocalGlassSource provides haze) {
        correcting?.let { CorrectTime(w, it, scope) { correcting = null } }
        if (naming) SaveTemplatePrompt(w, onSave = { name -> naming = false; saves.launch { graph.templates.save(w, name); onSaved() } },
            onDismiss = { naming = false })
        if (asking && question != null) UpdateTemplatePrompt(
            question,
            onUpdate = { answered = true; saves.launch { graph.templates.update(question) }; onClose() },
            onKeep = { answered = true; onClose() },
            onDismiss = { asking = false },
        )
    }
}

/**
 * The sheet that corrects the start or the end of [w], a finished workout or its edit's copy, by its [title]: `change_start` or
 * `change_end`. It names the day it will save, and the time too when `startAt` or `endAt` moved it off the one on the wheels. The write
 * runs in the screen's [scope]: the sheet's own ends as it closes, before the write.
 */
@Composable
internal fun CorrectTime(w: Workout, title: StringResource, scope: CoroutineScope, onClose: () -> Unit) {
    val sessions = LocalAppGraph.current.sessions
    val end = w.endedAt ?: return
    val start = title == Res.string.change_start
    val at = if (start) w.startedAt else end
    val zone = TimeZone.currentSystemDefault()
    fun picked(h: Int, m: Int) = if (start) startAt(at, end, h, m, zone) else endAt(w.startedAt, h, m, zone, now())
    TimePrompt(stringResource(title), caption = { h, m ->
        val saved = local(picked(h, m))
        if (saved.hour == h && saved.minute == m) dayHeading(saved) else stringResource(Res.string.name_time, dayHeading(saved), hhmm(saved))
    }, at, onSave = { h, m ->
        scope.launch { if (start) sessions.setStart(w.id, picked(h, m)) else sessions.setEnd(w.id, picked(h, m)) }
        onClose()
    }, onDismiss = onClose)
}

@Composable
private fun Summary(w: Workout, last: Map<Long, List<WorkoutSet>>, unit: WeightUnit, after: Boolean, onCorrect: (StringResource) -> Unit) {
    val sessions = LocalAppGraph.current.sessions
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val space = StriveTheme.spacing
    val swedish = Locale.current.language == "sv"
    val start = local(w.startedAt)
    val s = summary(w, now())
    val moves = rememberEntrance(after)

    Column(
        Modifier.padding(top = space.s4).graphicsLayer { alpha = moves[0].value; translationY = (1f - moves[0].value) * 8.dp.toPx() },
        verticalArrangement = Arrangement.spacedBy(space.s4),
    ) {
        val headline = if (!after) dayHeading(start) else stringResource(if (w.templateId != null) Res.string.nailed_it else Res.string.off_script)
        // `.whead .name`: 700 28/34.
        Text(headline, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium.board(), fontWeight = FontWeight.Bold)
        DateLine(w, dateFirst = after)
    }

    // Snitt-RIR replaces volume (decision 32); with RIR on only some sets it says how many (#17 choice 7).
    val rirLines = if (s.rir == null) emptyList() else listOfNotNull(
        rirGoal(w)?.let { stringResource(Res.string.rir_goal, rirText(it, swedish)) },
        if (s.rirSets < s.sets) stringResource(Res.string.rir_of, s.rirSets, s.sets) else null,
    )
    StatTiles(
        listOf(
            Stat(stringResource(Res.string.tile_time), "${s.minutes}", unit = stringResource(Res.string.min_unit)),
            Stat(stringResource(Res.string.tile_rir), s.rir?.let { rirText(it, swedish) },
                sub = rirLines.joinToString("\n").ifEmpty { null }),
            Stat(stringResource(Res.string.tile_sets), "${s.sets}"),
            Stat(stringResource(Res.string.tile_records), null), // records arrive with #46
        ),
        weights = listOf(1f, 1.3f, .8f, 1f),
        // `m-pop` starts at .6 and unseen.
        tile = { i -> Modifier.graphicsLayer { val p = moves[i + 1].value; alpha = p.coerceIn(0f, 1f); scaleX = .6f + .4f * p; scaleY = scaleX } },
    )

    ListGroup(stringResource(Res.string.rpe_question)) {
        // Ten segments leave "10" room for half again its size.
        TextSizeUpTo(1.5f) {
            Segments((1..10).map { "$it" }, w.rpe?.minus(1), onSelect = { i -> focus.clearFocus(); scope.launch { sessions.setRpe(w.id, i?.plus(1)) } })
        }
        var note by remember(w.id) { mutableStateOf(w.note) }
        InputField(
            note, { note = it; scope.launch { sessions.setNote(w.id, it) } }, Modifier.fillMaxWidth(), stringResource(Res.string.session_note),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), singleLine = false, areaHeight = 64.dp,
        )
    }

    ListGroup(stringResource(Res.string.exercises_title)) {
        val tags = tags(w.exercises.filterNot { it.skipped })
        ListBlock(w.exercises.map { e -> { ExerciseRow(e, tags[e.id], bestLine(e, last[e.exerciseId], e.unitIn(unit), swedish), swedish) } })
    }

    ListGroup(stringResource(Res.string.tile_time)) {
        ListBlock(listOfNotNull(
            { TimeRow(stringResource(Res.string.started), w.startedAt, if (after) ({ onCorrect(Res.string.change_start) }) else null) },
            w.endedAt?.let { end -> { TimeRow(stringResource(Res.string.ended), end, if (after) ({ onCorrect(Res.string.change_end) }) else null) } },
            { ListRow(stringResource(Res.string.week_row), Modifier.semantics(mergeDescendants = true) {}, value = "${isoWeek(start.date).second}") },
        ))
    }
}

/**
 * MO-finish: how far in the headline (first) and the four tiles are, 0 to 1, and the success haptic as the first tile comes. It plays once,
 * [after] a workout; otherwise, and under Reduce Motion, all is in place at once. Reduce Motion keeps the haptic.
 */
@Composable
private fun rememberEntrance(after: Boolean): List<Animatable<Float, AnimationVector1D>> {
    var played by rememberSaveable { mutableStateOf(!after) }
    val reduceMotion = StriveTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val moves = remember { List(5) { Animatable(if (played || reduceMotion) 1f else 0f) } }
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        played = true
        launch { delay(100); moves[0].animateTo(1f, Motion.fade()) }
        for (i in 1..4) launch { delay(250L + 50 * i); moves[i].animateTo(1f, Motion.win()) }
        delay(300)
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    return moves
}

/**
 * `.whead .meta`: when the workout was. With [dateFirst] the day, then the clock times; else, under a headline that is the day, the times,
 * then the ISO week.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DateLine(w: Workout, dateFirst: Boolean) {
    val start = local(w.startedAt)
    val times = "${hhmm(start)}–${w.endedAt?.let { hhmm(local(it)) } ?: ""}"
    val day = if (dateFirst) dayHeading(start) else stringResource(Res.string.week, isoWeek(start.date).second)
    val parts = listOf(Glyph.Calendar to day, Glyph.Clock to times)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        for ((glyph, text) in if (dateFirst) parts else parts.reversed()) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(glyph, 16.dp, color = grey, stroke = 1.8f)
                Text(text, style = MaterialTheme.typography.bodyMedium.board(), color = grey)
            }
        }
    }
}

/** A start or end time: with an [onClick] a chip that opens its prompt, else plain text. A screen reader reads the row as one. */
@Composable
internal fun TimeRow(label: String, time: Long, onClick: (() -> Unit)?) =
    ListRow(label, Modifier.semantics(mergeDescendants = true) {}, value = hhmm(local(time)), chip = onClick != null, onClick = onClick)

/** "Best 82.5 × 8 · ↑ +2.5 kg vs last", without its RIR; the best set alone when there is no last time, null without a best set. */
@Composable
private fun bestLine(e: SessionExercise, last: List<WorkoutSet>?, unit: WeightUnit, swedish: Boolean): String? {
    val set = bestSet(e.sets, e.type) ?: return null
    val best = stringResource(Res.string.best_set, setText(set.copy(rir = null), e.type, swedish))
    val versus = versusLast(e.sets, last, e.type) ?: return best
    val change = versus.change(swedish)
    val by = when (versus.measure) {
        null -> return "$best · ${stringResource(Res.string.same_as_last)}"
        Measure.Weight -> "$change ${stringResource(unit.label)}"
        Measure.Reps -> pluralStringResource(Res.plurals.delta_reps, abs(versus.by).toInt(), change)
        Measure.Metres -> "$change m"
        Measure.Seconds -> change
    }
    return "$best · ${stringResource(Res.string.vs_last, by)}"
}

/** One row per exercise with its [best] line and its superset's [letter], folded; a tap shows every set as logged and the day's note. */
@Composable
private fun ExerciseRow(e: SessionExercise, letter: String?, best: String?, swedish: Boolean) {
    var open by rememberSaveable(e.id) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.animateContentSize(if (StriveTheme.reduceMotion) snap() else Motion.calm(IntSize.VisibilityThreshold))) {
        Row(
            Modifier.listRow({ focus.clearFocus(); open = !open }, label = stringResource(if (open) Res.string.collapse else Res.string.expand, e.name)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.s12),
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    letter?.let { Tag(it, Modifier.padding(end = 6.dp)) }
                    Text(e.name, style = type.bodyLarge.board())
                }
                best?.let { Text(it, style = type.bodySmall.board(), color = grey) }
            }
            Icon(if (open) StriveIcons.Down else StriveIcons.ChevR, contentDescription = null, Modifier.size(16.dp), tint = grey)
        }
        if (open) Column(Modifier.padding(start = space.s32, end = space.s16, bottom = space.s12), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val badges = badges(e.sets)
            e.sets.forEachIndexed { i, set -> SetLine(set, badges[i], setText(set.copy(rir = null), e.type, swedish)) }
            if (e.note.isNotEmpty()) ExerciseNote(stringResource(Res.string.note), e.note, Modifier.padding(start = 38.dp, top = space.s4))
        }
    }
}

/** `.hset`: a set as logged, its [badge] in its kind's colour, its [values], and its RIR in grey. */
@Composable
private fun SetLine(set: WorkoutSet, badge: String, values: String) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val rir = set.rir?.let { " @$it" }.orEmpty()
    // A badge's letter and colour say nothing to a screen reader, so the line names the kind.
    val spoken = when (set.kind) {
        SetKind.Normal -> null
        SetKind.Failure -> stringResource(Res.string.set_failure, badge)
        else -> stringResource(set.kind.label)
    }?.let { "$it, $values$rir" }
    Row(
        Modifier.heightIn(min = 26.dp).semantics(mergeDescendants = true) { spoken?.let { contentDescription = it } },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8),
    ) {
        Box(Modifier.widthIn(min = 30.dp)) {
            Box(
                Modifier.sizeIn(minWidth = 26.dp, minHeight = 22.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) { Text(badge, style = type.bodySmall.board(), fontWeight = FontWeight.SemiBold, color = set.kind.tint) }
        }
        Text(buildAnnotatedString {
            append(values)
            withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append(rir) }
        }, style = type.bodyMedium.board())
    }
}

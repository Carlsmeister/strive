package se.carlsmeister.strive.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.TemplateExercise
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.countsReps
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.data.weighs
import se.carlsmeister.strive.library.ExerciseMenu
import se.carlsmeister.strive.library.ExerciseScreen
import se.carlsmeister.strive.library.kilos
import se.carlsmeister.strive.library.muscleNames
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.glass
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.Alert
import se.carlsmeister.strive.ui.HeaderSheet
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.ui.Stat
import se.carlsmeister.strive.ui.StatTiles
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.panel
import se.carlsmeister.strive.workout.REST_KEY
import se.carlsmeister.strive.workout.SupersetLabel
import se.carlsmeister.strive.workout.Tag
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.defaultRest
import se.carlsmeister.strive.workout.edge
import se.carlsmeister.strive.workout.groups
import se.carlsmeister.strive.workout.label
import se.carlsmeister.strive.workout.local
import se.carlsmeister.strive.workout.shortDay
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_named
import strive.shared.generated.resources.already_open
import strive.shared.generated.resources.already_open_body
import strive.shared.generated.resources.close
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.exercises_title
import strive.shared.generated.resources.keep_going
import strive.shared.generated.resources.last_done
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.never_done
import strive.shared.generated.resources.rest_after_round
import strive.shared.generated.resources.set_count
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.superset_none
import strive.shared.generated.resources.target_drop
import strive.shared.generated.resources.target_drops
import strive.shared.generated.resources.target_failure
import strive.shared.generated.resources.target_rest
import strive.shared.generated.resources.target_to_failure
import strive.shared.generated.resources.target_warmups
import strive.shared.generated.resources.tile_minutes
import strive.shared.generated.resources.tile_sets

/**
 * The template [id] before a workout from it (PL-04): what it trains, its note, and what each exercise aims at. [onStart] starts the workout
 * and leaves the preview, or gives the workout already open, which [onOpenWorkout] goes to. It runs in [saves], which outlives the screen:
 * cut off by X after its write, it would leave a workout open that never showed. What ⋯ writes runs there too. [onEdit] opens the editor.
 */
@Composable
internal fun TemplateScreen(id: Long, padding: PaddingValues, saves: CoroutineScope, onClose: () -> Unit, onEdit: () -> Unit,
                            onStart: suspend () -> Workout?, onOpenWorkout: () -> Unit) {
    val graph = LocalAppGraph.current
    // Deleted from ⋯, the template stays on screen as it was while the preview slides away.
    val template by remember(id) { graph.templates.byId(id).filterNotNull() }.collectAsState(null)
    val rest by remember { graph.settings.get(REST_KEY).map(::defaultRest) }.collectAsState(null)
    val unit by remember { graph.settings.defaultUnit() }.collectAsState(null)
    val space = StriveTheme.spacing
    val density = LocalDensity.current
    val background = MaterialTheme.colorScheme.background
    val scroll = rememberScrollState()
    val top = with(density) { space.s8.toPx() }
    var titleHeight by remember { mutableIntStateOf(0) }
    val titleGone by remember(top) { derivedStateOf { scroll.value > titleHeight + top } }
    var footHeight by remember { mutableStateOf(0.dp) }
    // The id of the exercise whose About is open, and the name of the workout that kept this one from starting.
    var about by remember { mutableStateOf<Long?>(null) }
    var alreadyOpen by remember { mutableStateOf<String?>(null) }
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalGlassSource provides haze) {
        // Its own background inside the source, as on the open workout, or the foot's glass would show the page sharp.
        Column(Modifier.fillMaxSize().hazeSource(haze).background(background).padding(top = padding.calculateTopPadding())) {
            // The page waits for all it draws, so nothing flashes.
            val t = template
            val defaultRest = rest
            val defaultUnit = unit
            val ready = t != null && defaultRest != null && defaultUnit != null
            NavBar(if (titleGone) t?.name.orEmpty() else "", close = stringResource(Res.string.close), onBack = onClose, glassed = scroll.canScrollBackward) {
                if (!ready) return@NavBar
                NavText(stringResource(Res.string.edit), onEdit)
                TemplateOptions(t, defaultRest, defaultUnit, saves, onEdit, onClose)
            }
            if (!ready) return@Column
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = space.s16, top = space.s8, end = space.s16, bottom = footHeight + space.s24),
                Arrangement.spacedBy(space.s16),
            ) { Page(t, defaultRest, defaultUnit, Modifier.onSizeChanged { titleHeight = it.height }) { about = it } }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { footHeight = with(density) { it.height.toDp() } }.panel()
                .glass(haze, StriveTheme.glass, thick = true),
        ) {
            Box(Modifier.fillMaxWidth().height(StriveTheme.borders.hairline).background(StriveTheme.glass.edge))
            ActionButton(
                stringResource(Res.string.start_template), { saves.launch { onStart()?.let { alreadyOpen = it.name } } },
                Modifier.fillMaxWidth().padding(start = space.s16, top = space.s12, end = space.s16, bottom = maxOf(padding.calculateBottomPadding(), space.s12)),
                ActionKind.Filled,
            )
        }
        // As the workout's Exercise details: nothing is pushed, and the form behind ⋯ cannot delete the exercise, since a template has it.
        template?.exercises?.firstOrNull { it.plan.exerciseId == about }?.let { e ->
            HeaderSheet(e.name, { about = null }, done = stringResource(Res.string.done), full = true, start = { ExerciseMenu(e.plan.exerciseId) }) {
                ExerciseScreen(e.plan.exerciseId, PaddingValues(bottom = 48.dp), parent = null, onBack = { about = null })
            }
        }
        alreadyOpen?.let { name ->
            Alert(
                stringResource(Res.string.already_open), stringResource(Res.string.already_open_body, name), stringResource(Res.string.keep_going),
                onConfirm = { alreadyOpen = null; onOpenWorkout() }, onDismiss = { alreadyOpen = null }, destructive = false,
            )
        }
    } }
}

/** What scrolls: the name, measured by [title], the tiles, the note and the exercises. */
@Composable
private fun Page(t: Template, defaultRest: Int, defaultUnit: WeightUnit, title: Modifier, onAbout: (Long) -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val grey = colors.onSurfaceVariant
    val plans = t.exercises.map { it.plan }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(t.name, title.semantics { heading() }, style = type.headlineLarge.css())
        Text(muscleNames(t.muscles, " · "), color = grey, style = type.bodyMedium.css())
    }
    StatTiles(
        listOf(
            Stat(stringResource(Res.string.exercises_title), "${plans.size}"), Stat(stringResource(Res.string.tile_sets), "${plans.sumOf { it.sets.size }}"),
            Stat(stringResource(Res.string.tile_minutes), "${estimatedMinutes(plans, defaultRest)}"),
        ),
        three = true,
    )
    if (t.note.isNotBlank()) Row(
        Modifier.fillMaxWidth().background(colors.surface, MaterialTheme.shapes.large).padding(horizontal = space.s16, vertical = space.s12),
        Arrangement.spacedBy(10.dp),
    ) {
        Icon(StriveIcons.Note, contentDescription = null, Modifier.padding(top = 1.dp).size(18.dp), tint = grey)
        Text(t.note, style = type.bodyMedium.css())
    }
    Column(verticalArrangement = Arrangement.spacedBy(space.s8)) {
        Row(Modifier.padding(horizontal = space.s4), Arrangement.spacedBy(space.s8)) {
            val style = type.titleSmall.css()
            Text(stringResource(Res.string.exercises_title), Modifier.alignByBaseline().semantics { heading() }, color = grey, style = style)
            Text(t.lastDone?.let { stringResource(Res.string.last_done, shortDay(local(it))) } ?: stringResource(Res.string.never_done),
                Modifier.weight(1f).alignByBaseline(), color = grey, style = style, fontWeight = FontWeight.Normal, textAlign = TextAlign.End)
        }
        groups(t.exercises) { it.plan.superset }.forEachIndexed { i, block ->
            if (block.size == 1) ExerciseRow(block[0], defaultUnit, rests = true, onAbout) {
                Text("${i + 1}", color = grey, style = type.titleMedium.css())
            } else {
                val round = roundRest(block, defaultRest)
                SupersetLabel(
                    stringResource(Res.string.name_time, stringResource(Res.string.superset_none), stringResource(Res.string.rest_after_round, clock(round.toLong()))),
                    Modifier.padding(start = space.s4, top = space.s4, end = space.s4),
                )
                Column(Modifier.edge(), Arrangement.spacedBy(space.s8)) {
                    block.forEachIndexed { n, e -> ExerciseRow(e, defaultUnit, rests = false, onAbout) { Tag("${'A' + n}") } }
                }
            }
        }
    }
}

/** `.pvrow`: the exercise's number or letter ([order]), its name over its targets, and ⓘ. A screen reader reads all but ⓘ as one. */
@Composable
private fun ExerciseRow(e: TemplateExercise, defaultUnit: WeightUnit, rests: Boolean, onAbout: (Long) -> Unit, order: @Composable () -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val gap = Arrangement.spacedBy(space.s8)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
            .padding(start = space.s12, top = space.s8, end = space.s8, bottom = space.s8),
        gap, Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, gap, Alignment.CenterVertically) {
            Box(Modifier.widthIn(min = 32.dp), contentAlignment = Alignment.Center) { order() }
            Column {
                Text(e.name, style = type.titleSmall.css())
                Text(targets(e, defaultUnit, rests), color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodySmall.css())
            }
        }
        RoundButton(StriveIcons.Info, stringResource(Res.string.about_named, e.name), { onAbout(e.plan.exerciseId) }, kind = RoundKind.Teal, iconSize = 20.dp)
    }
}

private fun range(from: String, to: String) = if (from == to) from else "$from–$to"
private fun range(r: ClosedRange<Double>, swedish: Boolean) = range(kilos(r.start, swedish), kilos(r.endInclusive, swedish))

/** What each working set aims at: "8–12", "1:30" or "40 m · 1:30"; null without any. */
internal fun TargetLine.aimText(type: ExerciseType, swedish: Boolean): String? {
    val time = seconds?.let { range(clock(it.first.toLong()), clock(it.last.toLong())) }
    return when (type) {
        ExerciseType.Time -> time
        ExerciseType.Distance -> listOfNotNull(metres?.let { "${range(it, swedish)} m" }, time).joinToString(" · ").ifEmpty { null }
        else -> reps?.text()
    }
}

/** The weight the working sets aim at, "80–82.5 kg" or "+10 kg"; null without one, or for a type that does not weigh. */
@Composable
internal fun targetWeight(e: TemplateExercise, defaultUnit: WeightUnit): String? =
    targetLine(e.plan.sets).weight?.takeIf { e.type.weighs }?.let {
        (if (e.type == ExerciseType.BodyweightReps) "+" else "") + range(it, Locale.current.language == "sv") + " " + stringResource((e.unit ?: defaultUnit).label)
    }

/**
 * [targetLine] in words: "+10 kg · 2 × 8–12 @ 2 · set 2 to failure · rest 1:30". What the exercise's type does not record is left out, as it is
 * when the workout starts, since the type can change after the template was made. The rest only when it [rests] by itself, so not in a superset.
 * [separator] stands between the parts.
 */
@Composable
internal fun targets(e: TemplateExercise, defaultUnit: WeightUnit, rests: Boolean, separator: String = " · "): AnnotatedString {
    val line = targetLine(e.plan.sets)
    val weight = targetWeight(e, defaultUnit)
    val aim = line.aimText(e.type, swedish = Locale.current.language == "sv")
    val rir = line.rir?.takeIf { e.type.countsReps }?.let { " @ ${it.text()}" }.orEmpty()
    val working = if (line.sets == 0) null else (if (aim == null) pluralStringResource(Res.plurals.set_count, line.sets, line.sets) else "${line.sets} × $aim") + rir
    val warmups = if (line.warmups == 0) null else pluralStringResource(Res.plurals.target_warmups, line.warmups, line.warmups)
    val toFailure = stringResource(Res.string.target_to_failure)
    val failure = if (line.failure.isEmpty()) null
        else pluralStringResource(Res.plurals.target_failure, line.failure.size, line.failure.joinToString(", "), toFailure)
    val dropSet = pluralStringResource(Res.plurals.target_drop, line.drops)
    val drops = if (line.drops == 0) null else pluralStringResource(Res.plurals.target_drops, line.drops, line.drops, dropSet)
    val rest = line.rest?.takeIf { rests }?.let { stringResource(Res.string.target_rest, clock(it.toLong())) }
    val accents = StriveTheme.accents
    return buildAnnotatedString {
        fun part(text: String?, word: String = "", color: Color = Color.Unspecified) {
            if (text.isNullOrEmpty()) return
            if (length > 0) append(separator)
            val at = length + text.indexOf(word)
            append(text)
            if (word.isNotEmpty()) addStyle(SpanStyle(color = color), at, at + word.length)
        }
        part(weight)
        part(listOfNotNull(warmups, working).joinToString(" + "))
        part(failure, toFailure, accents.failure)
        part(drops, dropSet, accents.drop)
        part(rest)
    }
}

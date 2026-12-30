package se.carlsmeister.strive.plan

import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.library.muscleNames
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.EmptyState
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.LargeTitle
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListRow
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.ui.RowTone
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.panel
import se.carlsmeister.strive.ui.pressable
import se.carlsmeister.strive.workout.REST_KEY
import se.carlsmeister.strive.workout.ToastOverlay
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.defaultRest
import se.carlsmeister.strive.workout.local
import se.carlsmeister.strive.workout.shortDay
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_minutes
import strive.shared.generated.resources.all_archived
import strive.shared.generated.resources.all_archived_line
import strive.shared.generated.resources.create_template
import strive.shared.generated.resources.exercise_count
import strive.shared.generated.resources.exercise_library
import strive.shared.generated.resources.import_later
import strive.shared.generated.resources.import_strong
import strive.shared.generated.resources.last_done
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.never_done
import strive.shared.generated.resources.new_template
import strive.shared.generated.resources.no_templates
import strive.shared.generated.resources.no_templates_line
import strive.shared.generated.resources.set_count
import strive.shared.generated.resources.show_archived
import strive.shared.generated.resources.start_empty
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.templates
import strive.shared.generated.resources.templates_options

/**
 * Plan's root (PL-01): the templates in a row you swipe, or the first-use card, then the library. The week and the programme come with #47.
 * What a template's ⋯ writes runs in [saves], which outlives the screen. [onEdit] opens the editor on a template, null for a new one.
 */
@Composable
internal fun PlanScreen(padding: PaddingValues, saves: CoroutineScope, onTemplate: (Long) -> Unit, onEdit: (Long?) -> Unit, onStartWorkout: () -> Unit,
                        onLibrary: () -> Unit, onArchived: () -> Unit) {
    val graph = LocalAppGraph.current
    // Null until the first read, so nothing flashes and the saved scroll position is not spent on an empty page.
    val templates by remember { graph.templates.all() }.collectAsState(null)
    val exercises by remember { graph.exercises.library().map { all -> all.count { !it.archived } } }.collectAsState(null)
    val rest by remember { graph.settings.get(REST_KEY).map(::defaultRest) }.collectAsState(null)
    val unit by remember { graph.settings.defaultUnit() }.collectAsState(null)
    val toast by graph.toasts.shown.collectAsState()
    val space = StriveTheme.spacing
    Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        val all = templates
        val count = exercises
        val defaultRest = rest
        val defaultUnit = unit
        if (all != null && count != null && defaultRest != null && defaultUnit != null)
            Page(all, count, defaultRest, defaultUnit, padding, saves, onTemplate, onEdit, onStartWorkout, onLibrary, onArchived)
        ToastOverlay(toast.takeIf { it is WorkoutToast.TemplateSaved || it is WorkoutToast.TemplateCreated || it is WorkoutToast.Archived },
            bottom = padding.calculateBottomPadding() + space.s8, graph.toasts::undo)
    }
}

/** What scrolls; [all] holds the archived templates too. */
@Composable
private fun Page(all: List<Template>, exercises: Int, rest: Int, unit: WeightUnit, padding: PaddingValues, saves: CoroutineScope,
                 onTemplate: (Long) -> Unit, onEdit: (Long?) -> Unit, onStartWorkout: () -> Unit, onLibrary: () -> Unit, onArchived: () -> Unit) {
    val templates = all.filterNot { it.archived }
    val space = StriveTheme.spacing
    val side = Modifier.padding(horizontal = space.s16)
    val scroll = rememberScrollState()
    val top = with(LocalDensity.current) { space.s8.toPx() }
    var titleHeight by remember { mutableIntStateOf(0) }
    val titleGone by remember(top) { derivedStateOf { scroll.value > titleHeight + top } }
    val newTemplate = @Composable { kind: RoundKind ->
        RoundButton(StriveIcons.Plus, stringResource(Res.string.new_template), { onEdit(null) }, kind = kind, iconSize = 22.dp)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(top = space.s8, bottom = padding.calculateBottomPadding() + space.s24),
        Arrangement.spacedBy(space.s16),
    ) {
        LargeTitle(stringResource(Res.string.tab_plan), side.onSizeChanged { titleHeight = it.height }) { newTemplate(RoundKind.Disc) }
        Row(side.fillMaxWidth().padding(horizontal = space.s4), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(Res.string.templates), Modifier.semantics { heading() },
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall.css())
            if (all.isNotEmpty()) TemplatesOptions(archived = all.size - templates.size, onArchived)
        }
        if (templates.isEmpty()) NoTemplates(archived = all.isNotEmpty(), onCreate = { onEdit(null) }, onStartWorkout, side)
        else TemplateRow(templates, rest, unit, saves, onTemplate, onEdit)
        ListBlock(
            listOf(
                {
                    ListRow(stringResource(Res.string.exercise_library), leading = StriveIcons.List, chevron = true,
                        line = pluralStringResource(Res.plurals.exercise_count, exercises, exercises), onClick = onLibrary)
                },
                {
                    // Merged by hand: a row without a click is not, and VoiceOver would read each text alone.
                    ListRow(stringResource(Res.string.import_strong),
                        Modifier.alpha(StriveTheme.states.disabledOpacity).semantics(mergeDescendants = true) { disabled() },
                        leading = StriveIcons.Download, tone = RowTone.Locked, line = stringResource(Res.string.import_later))
                },
            ),
            side, hairlineInset = 56.dp,
        )
    }
    // Over the page and not above it: a tab's root has no bar until its title is gone. Opaque, as no blur softens what scrolls under it,
    // and it takes the taps, or they would reach the card behind.
    if (titleGone) NavBar(stringResource(Res.string.tab_plan), Modifier.panel().background(MaterialTheme.colorScheme.background), glassed = true) {
        newTemplate(RoundKind.Plain)
    }
}

/** PL-01-notmpl's card; [archived] is when there are templates but every one is archived. */
@Composable
private fun NoTemplates(archived: Boolean, onCreate: () -> Unit, onStartWorkout: () -> Unit, modifier: Modifier) = EmptyState(
    StriveIcons.Lift, stringResource(if (archived) Res.string.all_archived else Res.string.no_templates),
    stringResource(if (archived) Res.string.all_archived_line else Res.string.no_templates_line),
    modifier.background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large),
) {
    Column(verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        ActionButton(stringResource(Res.string.create_template), onCreate, Modifier.fillMaxWidth(), ActionKind.Filled)
        ActionButton(stringResource(Res.string.start_empty), onStartWorkout, Modifier.fillMaxWidth())
    }
}

/** The heading's ⋯ and its menu (PL-02-templates). Laid out as 24 dp: the board's margins of -10 px let the 44 dp target hang over. */
@Composable
private fun TemplatesOptions(archived: Int, onArchived: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.size(24.dp).requiredSize(StriveTheme.sizes.touch)) {
        RoundButton(StriveIcons.More, stringResource(Res.string.templates_options), { open = true }, kind = RoundKind.Plain, iconSize = 20.dp)
        // The padding takes the panel back from the button's overhang to the page's margin, where the board has it.
        GlassMenu(open, { open = false }, Modifier.padding(end = 6.dp).width(230.dp)) {
            MenuRow(stringResource(Res.string.show_archived), { open = false; onArchived() }, tail = if (archived > 0) "$archived" else null,
                lead = StriveIcons.Archive)
        }
    }
}

/**
 * `.tcar`: the cards, each as tall as the tallest, and New template last; back at its start when the newest template is another than the last
 * one seen. A card that leaves fades and the others close the gap (`motion.json`, PL-03), at once under Reduce Motion.
 */
@Composable
private fun TemplateRow(templates: List<Template>, rest: Int, unit: WeightUnit, saves: CoroutineScope, onTemplate: (Long) -> Unit, onEdit: (Long?) -> Unit) {
    val space = StriveTheme.spacing
    val reduceMotion = StriveTheme.reduceMotion
    val density = LocalDensity.current
    val row = rememberLazyListState()
    val newest = templates.first().id
    // Saved, so a template saved while another screen covered Plan counts, and coming back to Plan alone does not.
    var seen by rememberSaveable { mutableStateOf(newest) }
    LaunchedEffect(newest) {
        if (newest != seen) row.requestScrollToItem(0)
        seen = newest
    }
    // A lazy row cannot ask its cards for their height, so they are measured as they come; another text size or list starts over.
    var tallest by remember(templates, density) { mutableIntStateOf(0) }
    fun LazyItemScope.moves() = if (reduceMotion) Modifier.animateItem(placementSpec = null, fadeOutSpec = null)
        else Modifier.animateItem(placementSpec = tween(350, easing = EaseOut), fadeOutSpec = Motion.fade())
    LazyRow(state = row, contentPadding = PaddingValues(horizontal = space.s16), horizontalArrangement = Arrangement.spacedBy(space.s12)) {
        items(templates, key = { it.id }) { t ->
            TemplateCard(t, rest, unit, saves, moves().fillParentMaxWidth(.72f).onSizeChanged { tallest = maxOf(tallest, it.height) }
                .heightIn(min = with(density) { tallest.toDp() }), onEdit = { onEdit(t.id) }) { onTemplate(t.id) }
        }
        item(key = "new") {
            NewCard(moves().fillParentMaxWidth(.4f).onSizeChanged { tallest = maxOf(tallest, it.height) }
                .heightIn(min = with(density) { tallest.toDp() })) { onEdit(null) }
        }
    }
}

/** `.tcard.new`: New template, in a dashed outline. */
@Composable
private fun NewCard(modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val space = StriveTheme.spacing
    Column(
        modifier.pressable(true, onClick).drawBehind {
            val line = 1.5.dp.toPx()
            // Inside the edge as a CSS border is, in the dashes Chrome draws the board's with.
            inset(line / 2) {
                drawOutline(shape.createOutline(size, layoutDirection, this), colors.outlineVariant,
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * line, 2 * line))))
            }
        }.padding(start = space.s16, top = space.s16, end = space.s8, bottom = space.s16),
        Arrangement.spacedBy(space.s4, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(StriveIcons.Plus, contentDescription = null, Modifier.size(28.dp), tint = colors.primary)
        Text(stringResource(Res.string.new_template), color = colors.primary, style = MaterialTheme.typography.titleMedium.css(), textAlign = TextAlign.Center)
    }
}

/** `.tcard`, two buttons to a screen reader: the card, read as one, and its ⋯. */
@Composable
private fun TemplateCard(t: Template, rest: Int, unit: WeightUnit, saves: CoroutineScope, modifier: Modifier, onEdit: () -> Unit, onClick: () -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val plans = t.exercises.map { it.plan }
    val sets = plans.sumOf { it.sets.size }
    Column(
        modifier.pressable(true, onClick)
            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.extraLarge)
            .padding(start = space.s16, top = space.s16, end = space.s8, bottom = space.s16),
        Arrangement.spacedBy(space.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, Modifier.weight(1f), style = type.headlineSmall.css(), fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TemplateOptions(t, rest, unit, saves, onEdit)
        }
        Text(muscleNames(t.muscles, " · "), color = grey, style = type.bodyMedium.css(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(
                Res.string.name_time, pluralStringResource(Res.plurals.exercise_count, plans.size, plans.size),
                if (t.lastDone == null) pluralStringResource(Res.plurals.set_count, sets, sets)
                else stringResource(Res.string.about_minutes, estimatedMinutes(plans, rest)),
            ),
            Modifier.padding(top = space.s8), style = type.titleSmall.css(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(space.s4), verticalAlignment = Alignment.CenterVertically) {
            Icon(StriveIcons.Clock, contentDescription = null, Modifier.size(12.dp), tint = grey)
            Text(t.lastDone?.let { stringResource(Res.string.last_done, shortDay(local(it))) } ?: stringResource(Res.string.never_done),
                color = grey, style = type.labelMedium.css())
        }
    }
}

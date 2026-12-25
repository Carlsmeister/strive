package se.carlsmeister.strive.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.TextSizeUpTo
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.LargeTitle
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.SegmentedTabs
import se.carlsmeister.strive.ui.listRow
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.history_line
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.no_runs
import strive.shared.generated.resources.no_workouts
import strive.shared.generated.resources.no_workouts_line
import strive.shared.generated.resources.segment_all
import strive.shared.generated.resources.segment_running
import strive.shared.generated.resources.segment_strength
import strive.shared.generated.resources.start_a_workout
import strive.shared.generated.resources.week
import strive.shared.generated.resources.week_count
import strive.shared.generated.resources.weekdays_short
import kotlin.math.roundToLong

private val Segments = listOf(Res.string.segment_all, Res.string.segment_strength, Res.string.segment_running) // in [Segment]'s order

/**
 * History (WO-26), a diary: weeks under a header that sums them, each workout led by its day. Strength adds the week's volume. Runs, and
 * what All and Running say about them, arrive with #67; record stars with #46; the Extra tag with #47.
 */
@Composable
internal fun HistoryScreen(padding: PaddingValues, parent: String, onOpen: (Long) -> Unit, onBack: () -> Unit, onStart: () -> Unit) {
    val graph = LocalAppGraph.current
    val history by remember { graph.sessions.history() }.collectAsState(null)
    val default by remember { graph.settings.defaultUnit() }.collectAsState(null)
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val segment = Segment.entries[chosen]
    val scroll = rememberLazyListState()
    val space = StriveTheme.spacing
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        NavBar("", back = parent, onBack = onBack, glassed = scroll.canScrollBackward)
        // The list waits for the workouts: composed without them, it would lose the place it is scrolled to on the way back from one. It waits
        // for the unit too, or a header's sum would fade from tonnes to pounds.
        val all = history ?: return@Column
        val unit = default ?: return@Column
        val weeks = remember(all) { weeks(all, TimeZone.currentSystemDefault()) }
        LazyColumn(
            Modifier.fillMaxSize(), scroll,
            contentPadding = PaddingValues(start = space.s16, end = space.s16, top = space.s8, bottom = padding.calculateBottomPadding() + space.s24),
        ) {
            item(key = "title") { LargeTitle(stringResource(Res.string.all_activities)) }
            if (all.isEmpty()) {
                item(key = "empty") { NoWorkouts(onStart) }
                return@LazyColumn
            }
            item(key = "segments") {
                // Three segments leave "Strength" room for half again its size.
                TextSizeUpTo(1.5f) {
                    SegmentedTabs(Segments.map { stringResource(it) }, chosen, { chosen = it }, Modifier.fillMaxWidth().padding(top = space.s16, bottom = space.s8))
                }
            }
            if (segment == Segment.Running) item(key = "no runs") {
                Text(stringResource(Res.string.no_runs), fades().fillMaxWidth().padding(vertical = space.s32), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge.board())
            } else for (week in weeks) {
                stickyHeader(key = "w${week.year}-${week.week}") { WeekHeader(week.week, weekSum(week, segment, unit), unit, fades()) }
                item(key = "b${week.year}-${week.week}") {
                    // `.drow + .drow::after`'s left: 88px.
                    ListBlock(week.workouts.map { w -> { HistoryRow(w, unit) { onOpen(w.id) } } }, fades().padding(bottom = space.s8), hairlineInset = 88.dp)
                }
            }
        }
    }
}

/** What a change of segment adds fades in and what it takes away fades out, in place. */
private fun LazyItemScope.fades() = Modifier.animateItem(fadeInSpec = Motion.fade(), placementSpec = null, fadeOutSpec = Motion.fade())

/** `.hweek`: the week and its [sum], one heading to a screen reader. Opaque, as its week scrolls under it; a sum too wide goes below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekHeader(week: Int, sum: WeekSum, unit: WeightUnit, modifier: Modifier) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val count = pluralStringResource(Res.plurals.week_count, sum.workouts, sum.workouts)
    val volume = sum.volume?.let { weekVolume(it, unit, swedish = Locale.current.language == "sv") }
    FlowRow(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = space.s16, vertical = space.s8)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(Res.string.week, week), Modifier.alignByBaseline().padding(end = space.s8), style = type.titleSmall.board())
        AnimatedContent(
            if (volume == null) count else stringResource(Res.string.name_time, count, volume), Modifier.alignByBaseline(),
            transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) using null }, contentAlignment = Alignment.TopEnd,
        ) { Text(it, style = type.labelMedium.board(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** `.drow`: the day over its weekday, then the name over start, minutes and sets, then the volume over a chevron. */
@Composable
private fun HistoryRow(w: Workout, unit: WeightUnit, onClick: () -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val start = local(w.startedAt)
    val s = summary(w, now(), unit)
    val volume = if (s.volume > 0) "${grouped(s.volume.roundToLong())} ${stringResource(unit.label)}" else ""
    // At the accessibility text sizes the volume would leave the name no room beside it, so it goes under it.
    val under = LocalDensity.current.fontScale > 1.5f
    Row(
        Modifier.heightIn(min = 60.dp).listRow(onClick, padding = PaddingValues(start = space.s12, top = space.s8, end = space.s16, bottom = space.s8)),
        horizontalArrangement = Arrangement.spacedBy(space.s8), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(min = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // `.dnum b` asks for title-medium, but `.drow b` comes later in bundle.css and wins.
            Text("${start.day}", style = type.bodyLarge.board())
            Text(stringArrayResource(Res.array.weekdays_short)[start.dayOfWeek.isoDayNumber - 1], style = type.labelSmall.board(), color = grey)
        }
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(StriveIcons.Lift, contentDescription = null, Modifier.size(20.dp), tint = grey)
        }
        Column(Modifier.weight(1f)) {
            Text(w.name, style = type.bodyLarge.board())
            Text(pluralStringResource(Res.plurals.history_line, s.sets, hhmm(start), s.minutes.toInt(), s.sets), style = type.bodySmall.board(), color = grey)
            if (under && volume.isNotEmpty()) Text(volume, style = type.bodyMedium.board())
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Drawn even when blank: its line keeps the chevron level with the other rows'.
            if (!under) Text(volume, style = type.bodyMedium.board())
            Icon(StriveIcons.ChevR, contentDescription = null, Modifier.size(16.dp), tint = grey)
        }
    }
}

/** `.empty`, WO-26-empty: first use says so and offers a workout. */
@Composable
private fun NoWorkouts(onStart: () -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        // The board's 120 px, under the body's 16 px gap.
        Modifier.fillMaxWidth().padding(start = space.s16, top = 136.dp, end = space.s16, bottom = space.s32),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(space.s8),
    ) {
        Icon(StriveIcons.Lift, contentDescription = null, Modifier.size(44.dp), tint = grey)
        Text(stringResource(Res.string.no_workouts), textAlign = TextAlign.Center, style = type.titleMedium.board())
        // `.empty p`'s max-width: 30ch, as on Food.
        Text(stringResource(Res.string.no_workouts_line), Modifier.widthIn(max = 283.dp), textAlign = TextAlign.Center, color = grey, style = type.bodyMedium.board())
        // 186 dp is the board's button: its label and 32 px each side.
        ActionButton(stringResource(Res.string.start_a_workout), onStart, Modifier.padding(top = space.s8).widthIn(min = 186.dp), kind = ActionKind.Filled)
    }
}

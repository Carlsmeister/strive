package se.carlsmeister.strive.export

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.SurfaceCard
import se.carlsmeister.strive.ui.listRow
import se.carlsmeister.strive.workout.board
import se.carlsmeister.strive.workout.local
import se.carlsmeister.strive.workout.now
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.export
import strive.shared.generated.resources.export_all_since
import strive.shared.generated.resources.export_busy
import strive.shared.generated.resources.export_failed
import strive.shared.generated.resources.export_failed_line
import strive.shared.generated.resources.export_file
import strive.shared.generated.resources.export_in_period
import strive.shared.generated.resources.export_no_workouts
import strive.shared.generated.resources.export_no_workouts_line
import strive.shared.generated.resources.export_none_yet
import strive.shared.generated.resources.export_nothing_since
import strive.shared.generated.resources.export_period
import strive.shared.generated.resources.export_pick_all
import strive.shared.generated.resources.export_share
import strive.shared.generated.resources.export_share_count
import strive.shared.generated.resources.export_since
import strive.shared.generated.resources.export_since_last
import strive.shared.generated.resources.months
import strive.shared.generated.resources.months_short
import strive.shared.generated.resources.segment_all
import strive.shared.generated.resources.week_count
import kotlin.math.roundToInt

/** Export (EL-13): finished workouts as Strive JSON through the share sheet. Runs, CSV, GPX and more periods are #70's part 2. */
@Composable
internal fun ExportScreen(padding: PaddingValues, parent: String, files: FileExchange, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    val read by remember {
        combine(graph.sessions.history(), graph.settings.defaultUnit(), graph.settings.lastExport(), ::Triple)
    }.collectAsState(null)
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    var exporting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val (history, unit, last) = read ?: return Column(Modifier.padding(top = padding.calculateTopPadding())) {
        NavBar(stringResource(Res.string.export), back = parent, onBack = onBack)
    }
    val period = ExportPeriod.entries[chosen]
    val picked = remember(history, period, last) { history.forExport(period, last) }
    // Forgotten as soon as what it holds changes, so the count on screen, the file and the last export it moves cannot differ.
    var file by remember(picked, unit) { mutableStateOf<ExportFile?>(null) }
    LaunchedEffect(picked, unit) {
        if (picked.isNotEmpty()) file = withContext(Dispatchers.Default) {
            val zone = TimeZone.currentSystemDefault()
            ExportFile(exportName(now(), zone), picked, striveJson(picked, unit, zone).encodeToByteArray())
        }
    }
    fun share() {
        val ready = file
        if (exporting || ready == null) return
        exporting = true
        failed = false
        scope.launch {
            try {
                delay(250) // the label is seen before the sheet covers it (`motion.json`, EL-13)
                failed = !graph.share(ready, files)
            } finally {
                exporting = false
            }
        }
    }
    ExportPage(
        padding, parent, onBack, period,
        // Not while exporting: the file about to be shared is the old period's.
        onPeriod = { if (!exporting) { chosen = it.ordinal; failed = false } },
        last, first = history.minOfOrNull { it.startedAt }, count = picked.size, file, exporting, failed, onShare = ::share,
    )
}

/** [ExportScreen]'s page without its state: [count] workouts in [period], and [file] once it is written. [first] is the oldest finished workout's start. */
@Composable
internal fun ExportPage(
    padding: PaddingValues, parent: String, onBack: () -> Unit, period: ExportPeriod, onPeriod: (ExportPeriod) -> Unit, last: LastExport?,
    first: Long?, count: Int, file: ExportFile?, exporting: Boolean, failed: Boolean, onShare: () -> Unit,
) {
    val space = StriveTheme.spacing
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        NavBar(stringResource(Res.string.export), back = parent, onBack = onBack, glassed = scroll.canScrollBackward)
        Column(
            Modifier.verticalScroll(scroll).padding(horizontal = space.s16).padding(top = space.s8, bottom = padding.calculateBottomPadding() + space.s24),
            verticalArrangement = Arrangement.spacedBy(space.s16),
        ) {
            ListGroup(stringResource(Res.string.export_period)) {
                ListBlock(listOf(
                    {
                        val since = if (last == null) stringResource(Res.string.export_none_yet) else stringResource(Res.string.export_since, day(last.at))
                        PeriodRow(stringResource(Res.string.export_since_last), since, period == ExportPeriod.SinceLast) { onPeriod(ExportPeriod.SinceLast) }
                    },
                    {
                        val since = first?.let { local(it) }?.let {
                            stringResource(Res.string.export_all_since, stringArrayResource(Res.array.months)[it.month.number - 1], it.year)
                        }
                        PeriodRow(stringResource(Res.string.segment_all), since, period == ExportPeriod.All) { onPeriod(ExportPeriod.All) }
                    },
                ))
            }
            if (count > 0) SurfaceCard(
                pluralStringResource(Res.plurals.week_count, count, count), Modifier.fillMaxWidth(), eyebrow = stringResource(Res.string.export_in_period),
                meta = file?.let { stringResource(Res.string.export_file, it.name, kilobytes(it.bytes.size)) },
                titleStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(600)), // the board's inline weight
            ) else if (last != null && first != null) {
                WarnCard(stringResource(Res.string.export_nothing_since, day(last.at)), stringResource(Res.string.export_pick_all))
            } else WarnCard(stringResource(Res.string.export_no_workouts), stringResource(Res.string.export_no_workouts_line))
            if (failed) WarnCard(stringResource(Res.string.export_failed), stringResource(Res.string.export_failed_line))
            val label = when {
                exporting -> stringResource(Res.string.export_busy)
                count == 0 -> stringResource(Res.string.export_share)
                else -> pluralStringResource(Res.plurals.export_share_count, count, count)
            }
            ActionButton(label, onShare, Modifier.fillMaxWidth(), kind = ActionKind.Filled, enabled = file != null, busy = exporting)
        }
    }
}

/** `.row` with a `small` line under its title and `.check` when chosen. */
@Composable
private fun PeriodRow(title: String, sub: String?, checked: Boolean, onClick: () -> Unit) {
    val type = MaterialTheme.typography
    Row(
        Modifier.listRow(onClick).semantics { selected = checked },
        horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s12), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.bodyLarge.board())
            if (sub != null) Text(sub, style = type.bodySmall.board(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked) Icon(StriveIcons.Check, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** `.card.warn`, read out as it appears. */
@Composable
private fun WarnCard(title: String, line: String) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val space = StriveTheme.spacing
    Row(
        Modifier.fillMaxWidth().background(colors.surface, MaterialTheme.shapes.large).padding(space.s16)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(space.s12),
    ) {
        Icon(StriveIcons.Info, contentDescription = null, Modifier.size(24.dp), tint = colors.tertiary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = type.titleSmall.board())
            Text(line, style = type.bodyMedium.board(), color = colors.onSurfaceVariant)
        }
    }
}

/** "10 Oct", with the year when it is not this one. */
@Composable
private fun day(at: Long): String {
    val t = local(at)
    val day = "${t.day} ${stringArrayResource(Res.array.months_short)[t.month.number - 1]}"
    return if (t.year == local(now()).year) day else "$day ${t.year}"
}

/** A file of [bytes] in KB, never 0. */
internal fun kilobytes(bytes: Int) = (bytes / 1_000.0).roundToInt().coerceAtLeast(1)

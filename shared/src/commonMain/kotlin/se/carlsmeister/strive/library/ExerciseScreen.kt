package se.carlsmeister.strive.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.ui.css
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import se.carlsmeister.strive.ui.SegmentedTabs
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.stepsIn
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.archived_hidden
import strive.shared.generated.resources.archived_line
import strive.shared.generated.resources.bar_weight
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.instructions
import strive.shared.generated.resources.kg
import strive.shared.generated.resources.muscles
import strive.shared.generated.resources.no
import strive.shared.generated.resources.no_workouts
import strive.shared.generated.resources.note
import strive.shared.generated.resources.per_side
import strive.shared.generated.resources.restore
import strive.shared.generated.resources.settings_type
import strive.shared.generated.resources.tab_about
import strive.shared.generated.resources.tab_chart
import strive.shared.generated.resources.tab_history
import strive.shared.generated.resources.tab_records
import strive.shared.generated.resources.tips
import strive.shared.generated.resources.weight_step
import strive.shared.generated.resources.yes

private val Tabs = listOf(Res.string.tab_about, Res.string.tab_history, Res.string.tab_chart, Res.string.tab_records)

/**
 * Exercise detail (#17 X1): Om · Historik · Diagram · Rekord, Om first. The last three fill with #42 and #46. Its ⋯ opens the form, which
 * can delete the exercise: [onDeleted]. A null [parent] is the sheet over the workout (EX-05-sheet): no bar and no name, as the sheet's
 * head carries the name and Done, and the sheet's own 16 dp sides in place of the page's.
 */
@Composable
internal fun ExerciseScreen(id: Long, padding: PaddingValues, parent: String?, onBack: () -> Unit, onDeleted: () -> Unit = {}) {
    val exercises = LocalAppGraph.current.exercises
    val exercise by remember(id) { exercises.byId(id) }.collectAsState(null)
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val space = StriveTheme.spacing
    val side = if (parent == null) 0.dp else space.s16
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        if (parent != null) NavBar("", back = parent, onBack = onBack) {
            Box {
                RoundButton(StriveIcons.More, stringResource(Res.string.exercise_options), { menu = true }, kind = RoundKind.Teal)
                GlassMenu(menu, { menu = false }) {
                    MenuRow(stringResource(Res.string.edit), { menu = false; editing = true }, icon = StriveIcons.Pencil)
                }
            }
        }
        val e = exercise ?: return@Column
        if (parent != null) {
            Text(e.name, Modifier.padding(horizontal = space.s16), style = MaterialTheme.typography.headlineMedium)
            if (e.archived) ArchivedCard(e.id, Modifier.padding(start = side, top = space.s16, end = side, bottom = space.s8))
        }
        // In the sheet, the head's 12 dp gap already lies above the tabs, and the sheet's 12 dp gap follows them (EX-05-sheet).
        SegmentedTabs(Tabs.map { stringResource(it) }, tab, { tab = it },
            Modifier.fillMaxWidth().padding(start = side, top = if (parent == null) 0.dp else space.s8, end = side,
                bottom = if (parent == null) space.s12 else space.s8))
        if (tab == 0) {
            About(e, side, Modifier.verticalScroll(rememberScrollState()).padding(bottom = padding.calculateBottomPadding()))
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.no_workouts), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (editing) exercise?.let { ExerciseForm(it, onDismiss = { editing = false }, onSaved = { editing = false }, onDeleted = onDeleted) }
}

/** `.card` on an archived exercise's page (EX-10-archived): where it went, and Restore. */
@Composable
private fun ArchivedCard(id: Long, modifier: Modifier) {
    val exercises = LocalAppGraph.current.exercises
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(modifier.fillMaxWidth().background(colors.surface, MaterialTheme.shapes.large).padding(StriveTheme.spacing.s16),
        Arrangement.spacedBy(StriveTheme.spacing.s12), Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(StriveIcons.Archive, contentDescription = null, Modifier.size(20.dp), tint = colors.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.archived_hidden), style = type.titleSmall.css())
            // The board's `.cap` is a span in the card's own line, which is 22 px tall.
            Text(stringResource(Res.string.archived_line), color = colors.onSurfaceVariant, style = type.labelMedium.css().copy(lineHeight = 22.sp))
        }
        ActionButton(stringResource(Res.string.restore), { scope.launch { exercises.setArchived(id, false) } }, small = true)
    }
}

@Composable
private fun About(e: Exercise, side: Dp, modifier: Modifier) {
    val space = StriveTheme.spacing
    val swedish = Locale.current.language == "sv"
    // Carl's illustrations arrive one by one (decision 31); without one the page simply starts with the text.
    val image by produceState<ImageBitmap?>(null, e.name) {
        value = runCatching { Res.readBytes(imagePath(e.name)).decodeToImageBitmap() }.getOrNull()
    }
    Column(modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(space.s16)) {
        image?.let { Image(it, contentDescription = e.name, Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height)) }
        MarkRow(e)
        Section(Res.string.instructions, e.stepsIn(swedish))
        Section(Res.string.tips, if (swedish) e.tipsSv else e.tipsEn)
        Section(Res.string.muscles, (listOf(e.primary) + e.secondary).map { stringResource(it.label) }.joinToString(", "))
        Section(Res.string.equipment, Equipment[e.equipment]?.let { stringResource(it) } ?: e.equipment)
        Column {
            Setting(Res.string.settings_type, stringResource(e.type.label))
            Setting(Res.string.per_side, stringResource(if (e.perSide) Res.string.yes else Res.string.no))
            e.step?.let { Setting(Res.string.weight_step, stringResource(Res.string.kg, kilos(it, swedish))) }
            e.bar?.let { Setting(Res.string.bar_weight, stringResource(Res.string.kg, kilos(it, swedish))) }
        }
        e.note?.let { Section(Res.string.note, it) }
    }
}

/** "I mina program": a pull-down menu on the row, and a line saying what the choice does (#17 choice 10). */
@Composable
private fun MarkRow(e: Exercise) {
    val exercises = LocalAppGraph.current.exercises
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.in_my_programmes), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Box {
                TextButton({ open = true }) { Text(stringResource(e.mark.label)) }
                GlassMenu(open, { open = false }) {
                    for (mark in listOf(Mark.Yes, Mark.Sub, Mark.Test, Mark.No, null)) {
                        MenuRow(stringResource(mark.label), {
                            open = false
                            scope.launch { exercises.setMark(e.id, mark) }
                        }, checked = mark == e.mark)
                    }
                }
            }
        }
        Text(stringResource(e.mark.line), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Left out when there is no [body]. */
@Composable
private fun Section(title: StringResource, body: String) {
    if (body.isNotEmpty()) Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Setting(title: StringResource, value: String) =
    Row(Modifier.fillMaxWidth().padding(vertical = StriveTheme.spacing.s4)) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

/** 2.5 reads "2,5" in Swedish; whole kilos lose their decimals. */
internal fun kilos(value: Double, swedish: Boolean): String {
    val text = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    return if (swedish) text.replace('.', ',') else text
}
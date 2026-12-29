package se.carlsmeister.strive.library

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.data.stepLines
import se.carlsmeister.strive.data.weighs
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.sized
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.HeaderSheet
import se.carlsmeister.strive.ui.LargeTitle
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.ListRow
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.PullDownRow
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.ui.SegmentedTabs
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.workout.label
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_settings
import strive.shared.generated.resources.alternative
import strive.shared.generated.resources.archived_hidden
import strive.shared.generated.resources.archived_line
import strive.shared.generated.resources.bar_weight
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.change_in_edit
import strive.shared.generated.resources.choose
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.instructions
import strive.shared.generated.resources.muscles_equipment
import strive.shared.generated.resources.no
import strive.shared.generated.resources.no_workouts
import strive.shared.generated.resources.per_side
import strive.shared.generated.resources.primary
import strive.shared.generated.resources.restore
import strive.shared.generated.resources.secondary
import strive.shared.generated.resources.settings_type
import strive.shared.generated.resources.sticky_note
import strive.shared.generated.resources.tab_about
import strive.shared.generated.resources.tab_chart
import strive.shared.generated.resources.tab_history
import strive.shared.generated.resources.tab_records
import strive.shared.generated.resources.tips
import strive.shared.generated.resources.unit
import strive.shared.generated.resources.weight_step
import strive.shared.generated.resources.yes

private val Tabs = listOf(Res.string.tab_about, Res.string.tab_history, Res.string.tab_chart, Res.string.tab_records)

/**
 * Exercise detail (#17 X1): About · History · Chart · Records, About first (EX-05). The last three fill with #42 and #46. Its ⋯ opens the
 * form, which can delete the exercise: [onDeleted]. A null [parent] is the sheet over the workout (EX-05-sheet): no bar and no name, as the
 * sheet's head carries ⋯, the name and Done, the tabs above the scroll, and the sheet's own 16 dp sides in place of the page's. A chosen
 * tab starts at its top: at once in the sheet or under Reduce Motion, else along with the fade.
 */
@Composable
internal fun ExerciseScreen(id: Long, padding: PaddingValues, parent: String?, onBack: () -> Unit, onDeleted: () -> Unit = {}) {
    val graph = LocalAppGraph.current
    val exercise by remember(id) { graph.exercises.byId(id) }.collectAsState(null)
    val default by remember { graph.settings.defaultUnit() }.collectAsState(null)
    var tab by remember { mutableIntStateOf(0) }
    val space = StriveTheme.spacing
    val scroll = rememberScrollState()
    val top = with(LocalDensity.current) { space.s8.toPx() }
    var titleHeight by remember { mutableIntStateOf(0) }
    val titleGone by remember(top) { derivedStateOf { scroll.value > titleHeight + top } }
    val scope = rememberCoroutineScope()
    val reduceMotion = StriveTheme.reduceMotion
    fun choose(i: Int) {
        // In the sheet the tabs do not scroll away, so from far down one the next would fade in above what shows. On the page, one shorter
        // than the scroll would snap to the top once the fade is over.
        if (i != tab) scope.launch { if (parent == null || reduceMotion) scroll.scrollTo(0) else scroll.animateScrollTo(0, Motion.fade()) }
        tab = i
    }
    val tabs: @Composable () -> Unit = { SegmentedTabs(Tabs.map { stringResource(it) }, tab, ::choose, Modifier.fillMaxWidth()) }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        if (parent != null) NavBar(if (titleGone) exercise?.name.orEmpty() else "", back = parent, onBack = onBack, glassed = scroll.canScrollBackward) {
            ExerciseMenu(id, onDeleted)
        }
        // The page waits for all it draws, so nothing flashes and the saved scroll position is not spent on an empty page.
        val e = exercise ?: return@Column
        val appUnit = default ?: return@Column
        val illustration = illustration(e.name) ?: return@Column
        // In a list, empty for none, as null is not read yet.
        val alternatives by remember(e.alternativeId) {
            (e.alternativeId?.let(graph.exercises::byId) ?: flowOf(null)).map { listOfNotNull(it) }
        }.collectAsState(null)
        val alternative = (alternatives ?: return@Column).singleOrNull()
        // In the sheet, the head's 12 dp gap already lies above the tabs, and the sheet's 12 dp gap follows them (EX-05-sheet).
        if (parent == null) Box(Modifier.padding(bottom = space.s12)) { tabs() }
        val side = if (parent == null) 0.dp else space.s16
        // The sheet's padding holds its whole foot; the page's ends at the tab bar.
        val foot = padding.calculateBottomPadding() + if (parent == null) 0.dp else space.s24
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(start = side, top = if (parent == null) 0.dp else space.s8, end = side, bottom = foot),
            Arrangement.spacedBy(space.s16),
        ) {
            if (parent != null) LargeTitle(e.name, Modifier.onSizeChanged { titleHeight = it.height },
                MaterialTheme.typography.headlineLarge.sized(30.sp, 41.sp))
            if (e.archived) ArchivedCard(e.id)
            if (parent != null) tabs()
            Crossfade(tab, animationSpec = Motion.fade()) { shown ->
                if (shown == 0) About(e, alternative, e.unit ?: appUnit, illustration.getOrNull())
                else Text(stringResource(Res.string.no_workouts), Modifier.fillMaxWidth().padding(vertical = space.s32), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** ⋯ and its menu with Edit, which opens the form (EX-10) on the exercise [id]; the form can delete it: [onDeleted]. */
@Composable
internal fun ExerciseMenu(id: Long, onDeleted: () -> Unit = {}) {
    val exercises = LocalAppGraph.current.exercises
    val exercise by remember(id) { exercises.byId(id) }.collectAsState(null)
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    Box {
        RoundButton(StriveIcons.More, stringResource(Res.string.exercise_options), { menu = true }, kind = RoundKind.Teal)
        GlassMenu(menu, { menu = false }) {
            MenuRow(stringResource(Res.string.edit), { menu = false; editing = true }, icon = StriveIcons.Pencil)
        }
        if (editing) exercise?.let { ExerciseForm(it, onDismiss = { editing = false }, onSaved = { editing = false }, onDeleted = onDeleted) }
    }
}

/** `.card` on an archived exercise's page (EX-10-archived): where it went, and Restore. */
@Composable
private fun ArchivedCard(id: Long) {
    val exercises = LocalAppGraph.current.exercises
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().background(colors.surface, MaterialTheme.shapes.large).padding(StriveTheme.spacing.s16),
        Arrangement.spacedBy(StriveTheme.spacing.s12), Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(StriveIcons.Archive, contentDescription = null, Modifier.size(20.dp), tint = colors.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.archived_hidden), style = type.titleSmall.css())
            // The board's `.cap` is a span in the card's own line, which is 22 px tall, and stands on that line's 17 px baseline.
            Text(stringResource(Res.string.archived_line), Modifier.offset(y = 2.dp), color = colors.onSurfaceVariant,
                style = type.labelMedium.css().copy(lineHeight = 22.sp))
        }
        ActionButton(stringResource(Res.string.restore), { scope.launch { exercises.setArchived(id, false) } }, small = true)
    }
}

/** Carl's illustration of the exercise [name]: null until looked for, a failure when none is bundled (they arrive one by one, decision 31). */
@Composable
private fun illustration(name: String): Result<ImageBitmap>? {
    val found by produceState<Result<ImageBitmap>?>(null, name) { value = runCatching { Res.readBytes(imagePath(name)).decodeToImageBitmap() } }
    return found
}

/** What the exercise is, its [alternative] while its mark is Swap, its weights read in [unit]. A section with nothing to say is left out. */
@Composable
private fun About(e: Exercise, alternative: Exercise?, unit: WeightUnit, illustration: ImageBitmap?) {
    val exercises = LocalAppGraph.current.exercises
    val scope = rememberCoroutineScope()
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val swedish = Locale.current.language == "sv"
    Column(verticalArrangement = Arrangement.spacedBy(space.s16)) {
        if (illustration == null) MuscleFigure(e.primary, e.secondary)
        else Image(illustration, contentDescription = e.name, Modifier.fillMaxWidth().aspectRatio(illustration.width.toFloat() / illustration.height)
            .clip(MaterialTheme.shapes.large).background(Color.White))

        ListGroup(null, footnote = programmeLine(e.mark, alternative)) {
            ListBlock(listOfNotNull<@Composable () -> Unit>(
                {
                    PullDownRow(stringResource(Res.string.in_my_programmes), Marked, e.mark, { stringResource(it.label) }, line = { stringResource(it.line) }) {
                        scope.launch { exercises.setMark(e.id, it) }
                    }
                },
                if (e.mark == Mark.Sub) ({ AlternativeRow(e, alternative) }) else null,
            ))
        }

        val steps = e.stepLines(swedish)
        if (steps.isNotEmpty()) ListGroup(stringResource(Res.string.instructions)) {
            Card {
                steps.forEachIndexed { i, step ->
                    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(space.s8)) {
                        Text("${i + 1}", Modifier.widthIn(min = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.titleSmall.css())
                        Text(step, Modifier.weight(1f), style = type.bodyMedium.css())
                    }
                }
            }
        }

        val tips = (if (swedish) e.tipsSv else e.tipsEn).lines().filter { it.isNotBlank() }
        if (tips.isNotEmpty()) ListGroup(stringResource(Res.string.tips)) { Card { for (tip in tips) Text(tip, style = type.bodyMedium.css()) } }

        ListGroup(stringResource(Res.string.muscles_equipment)) {
            ListBlock(listOfNotNull(
                row(Res.string.primary, stringResource(e.primary.label)),
                if (e.secondary.isEmpty()) null else row(Res.string.secondary, muscleNames(e.secondary)),
                if (e.equipment.isEmpty()) null else row(Res.string.equipment, Equipment[e.equipment]?.let { stringResource(it) } ?: e.equipment),
            ))
        }

        e.note?.let { note ->
            ListGroup(stringResource(Res.string.sticky_note)) { ListBlock(listOf { ListRow(note, leading = StriveIcons.Pin, leadingSize = 16.dp) }) }
        }

        val unitText = stringResource(unit.label)
        fun amount(weight: Double) = "${kilos(weight, swedish)} $unitText"
        ListGroup(stringResource(Res.string.about_settings), footnote = if (e.archived) null else stringResource(Res.string.change_in_edit)) {
            ListBlock(listOfNotNull(
                row(Res.string.settings_type, stringResource(e.type.label)),
                row(Res.string.per_side, stringResource(if (e.perSide) Res.string.yes else Res.string.no)),
                // A missing step reads 2.5, as in the form and WO-12.
                if (e.type.weighs) row(Res.string.weight_step, amount(e.step ?: 2.5)) else null,
                if (e.type == ExerciseType.WeightReps) e.bar?.let { row(Res.string.bar_weight, amount(it)) } else null,
                if (e.type.weighs) row(Res.string.unit, unitText) else null,
            ))
        }
    }
}

/** The [alternative] of [e], an archived one named too (EX-05-noillo). A tap opens a sheet to choose another, or None, stored at once. */
@Composable
private fun AlternativeRow(e: Exercise, alternative: Exercise?) {
    val exercises = LocalAppGraph.current.exercises
    val scope = rememberCoroutineScope()
    val title = stringResource(Res.string.alternative)
    var choosing by remember { mutableStateOf(false) }
    ListRow(title, value = alternative?.name ?: stringResource(Res.string.choose), pullDown = true, elastic = true, onClick = { choosing = true })
    if (choosing) {
        val list = rememberLazyListState()
        HeaderSheet(title, { choosing = false }, cancel = stringResource(Res.string.cancel), full = true, opaque = true, line = list.canScrollBackward) {
            Alternatives(e.id, e.pattern, e.alternativeId, list) { choosing = false; scope.launch { exercises.setAlternative(e.id, it) } }
        }
    }
}

private fun row(title: StringResource, value: String): @Composable () -> Unit =
    { ListRow(stringResource(title), Modifier.semantics(mergeDescendants = true) {}, value = value, elastic = true) }

/** `.card` around the instructions or the tips, 8 dp between their lines. */
@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large).padding(StriveTheme.spacing.s16),
    Arrangement.spacedBy(StriveTheme.spacing.s8), content = content,
)

/** 2.5 reads "2,5" in Swedish; whole kilos lose their decimals. */
internal fun kilos(value: Double, swedish: Boolean): String {
    val text = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    return if (swedish) text.replace('.', ',') else text
}

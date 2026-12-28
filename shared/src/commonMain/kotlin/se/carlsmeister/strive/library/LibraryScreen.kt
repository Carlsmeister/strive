package se.carlsmeister.strive.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Mark
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.glass
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.BlockRow
import se.carlsmeister.strive.ui.ButtonRow
import se.carlsmeister.strive.ui.ChoiceChip
import se.carlsmeister.strive.ui.EmptyState
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.HeaderSheet
import se.carlsmeister.strive.ui.InputField
import se.carlsmeister.strive.ui.LargeTitle
import se.carlsmeister.strive.ui.ListGroup
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MenuTitle
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.panel
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.add_none
import strive.shared.generated.resources.alternatives
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.chip_conditioning
import strive.shared.generated.resources.chip_mobility
import strive.shared.generated.resources.create_named
import strive.shared.generated.resources.created_by_you
import strive.shared.generated.resources.done
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.filter
import strive.shared.generated.resources.filter_clear
import strive.shared.generated.resources.filter_on
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.library
import strive.shared.generated.resources.match_count
import strive.shared.generated.resources.new_exercise
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.no_hidden
import strive.shared.generated.resources.no_match
import strive.shared.generated.resources.no_match_hidden
import strive.shared.generated.resources.no_match_line
import strive.shared.generated.resources.remove_filter
import strive.shared.generated.resources.search_count
import strive.shared.generated.resources.sort
import strive.shared.generated.resources.sort_by
import strive.shared.generated.resources.sort_last
import strive.shared.generated.resources.sort_most
import strive.shared.generated.resources.sort_name
import strive.shared.generated.resources.superset_count
import strive.shared.generated.resources.superset_needs_two
import strive.shared.generated.resources.superset_none
import strive.shared.generated.resources.swap_line
import strive.shared.generated.resources.swap_line_pattern
import strive.shared.generated.resources.swap_named
import strive.shared.generated.resources.swap_none

/**
 * The exercise library (#17 L1, EX-01): one list with a sticky heading per muscle, search, a sort menu, pattern chips, a filter sheet and +
 * for a new exercise, which a search that nothing matches offers too, with its words as the name. Given [pick] it is the add-exercise
 * picker (Q19, EX-03): rows tick in the order tapped, and the bar at the bottom hands them over with Add, or two or more as one superset
 * with Superset given [onSuperset] (queue item 7). An exercise made here clears the search, is ticked, says New and stands first; a
 * search lists it only if it finds it, under its muscle, or still first when a chip or the filter hides it there. Given [swapFor] as well
 * it swaps that exercise (Q8, EX-04): one tap picks. Its alternatives come first, in [alternatives]' order, or a card says how to give it
 * one; it stands faded under its muscle; and there is no way to make an exercise. [parent] names the screen back goes to; the picker has
 * none, as it ends in Cancel.
 */
@Composable
internal fun LibraryScreen(padding: PaddingValues, parent: String?, onOpen: (Long) -> Unit, onBack: () -> Unit, pick: ((List<Long>) -> Unit)? = null,
                           swapFor: Long? = null, onSuperset: ((List<Long>) -> Unit)? = null) {
    var picked by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var created by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val graph = LocalAppGraph.current
    // Null until the first read, so the saved scroll position is not spent on an empty list. One read gives the list and the exercise being
    // swapped, which may be archived: read apart, the alternatives could come after the list and stand above where it is scrolled to.
    val library by remember { graph.exercises.library() }.collectAsState(null)
    val performances by remember { graph.sessions.performances() }.collectAsState(null)
    val all = remember(library) { if (pick == null) library else library?.filterNot { it.archived } }
    val swapped = remember(library) { library?.firstOrNull { it.id == swapFor } }
    var filter by rememberSaveable(stateSaver = LibraryFilterSaver) { mutableStateOf(LibraryFilter()) }
    var order by rememberSaveable { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(false) }
    // The new exercise's name from the start; null while no form is open.
    var form by remember { mutableStateOf<String?>(null) }
    val mine = created.mapNotNull { id -> all?.firstOrNull { it.id == id } }
    val list = rememberLazyListState()
    val titleGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    // A new filter or order starts at the top; a plain scroll would be undone by the list following the old first row's key.
    fun change(f: LibraryFilter) {
        filter = f
        list.requestScrollToItem(0)
    }
    // Once the list has the new exercise, which may be after the form has closed.
    LaunchedEffect(mine.size) { if (mine.isNotEmpty()) list.requestScrollToItem(0) }
    fun toggle(id: Long) { picked = if (id in picked) picked - id else picked + id }
    val space = StriveTheme.spacing
    val direction = LocalLayoutDirection.current
    val sides = Modifier.padding(start = padding.calculateStartPadding(direction), end = padding.calculateEndPadding(direction))

    val ticks = pick != null && swapFor == null
    // The tallest the bar and the line over it have been, so the list's end does not move when the line goes.
    var barHeight by remember { mutableIntStateOf(0) }
    // In a tab the shell's source is this screen; the picker routes have none, so the column is its own, for the bar's glass and the
    // sheets'. The bar stands beside it: glass cannot lie in what it blurs.
    val own = rememberHazeState()
    val shell = LocalGlassSource.current
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().then(if (shell == null) Modifier.hazeSource(own).background(MaterialTheme.colorScheme.background) else Modifier)
                .padding(top = padding.calculateTopPadding()).then(sides),
        ) {
            if (pick == null) {
                NavBar(if (titleGone) stringResource(Res.string.library) else "", back = parent, onBack = onBack, glassed = list.canScrollBackward) {
                    SortMenu(order) { order = it; list.requestScrollToItem(0) }
                    RoundButton(StriveIcons.Plus, stringResource(Res.string.new_exercise), { form = "" }, kind = RoundKind.Teal)
                }
            } else {
                // The Swap list has no title until the first read, which gives the name.
                NavBar(if (swapFor == null) stringResource(Res.string.add_exercises) else swapped?.let { stringResource(Res.string.swap_named, it.name) }.orEmpty(),
                    cancel = stringResource(Res.string.cancel), onBack = onBack, glassed = list.canScrollBackward) {
                    if (swapFor == null) NavText(stringResource(Res.string.new_short), { form = "" })
                }
            }
            val everything = library ?: return@Column
            val exercises = all ?: return@Column
            val log = performances ?: return@Column
            val sections = remember(exercises, filter, order, log) { filter(exercises, filter, Sort.entries[order], log) }
            val mates = remember(exercises, swapped) { swapped?.let { alternatives(exercises, it) }.orEmpty() }
            val suggested = remember(mates, swapped, filter) { swapped?.let { listed(mates, it, filter) }.orEmpty() }
            val searching = filter.query.isNotBlank()
            // EX-03-search draws no count in the picker.
            val matches = if (searching && !ticks) (sections.values.flatten() + suggested).distinctBy { it.id }.size else 0
            val new = if (searching) mine.filter { it.matches(filter.query) && it !in sections[it.primary].orEmpty() } else mine
            val swedish = Locale.current.language == "sv"
            val row: @Composable (Exercise) -> Unit = { e ->
                ExerciseRow(e, log[e.id]?.text(e.type, swedish), filter.query,
                    onClick = { if (pick == null) onOpen(e.id) else if (ticks) toggle(e.id) else pick(listOf(e.id)) },
                    picked = if (ticks) e.id in picked else null, created = e.id in created, faded = e.id == swapFor)
            }
            val foot = if (ticks) space.s12 + with(LocalDensity.current) { barHeight.toDp() } else 0.dp
            // A tab's padding leaves the keyboard out.
            val bottom = maxOf(padding.calculateBottomPadding(), WindowInsets.ime.asPaddingValues().calculateBottomPadding())
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = space.s8, bottom = bottom + foot)) {
                if (pick == null) item(key = "title") { LargeTitle(stringResource(Res.string.library), Modifier.padding(horizontal = space.s16)) }
                item(key = "search") {
                    SearchRow(filter, exercises.size, ::change, onFilter = { sheet = true }, Modifier.padding(top = if (pick == null) space.s16 else 0.dp))
                }
                item(key = "chips") { Chips(filter, ::change, Modifier.padding(top = space.s16, bottom = if (matches > 0) space.s8 else space.s16)) }
                if (matches > 0) item(key = "matches") {
                    Text(pluralStringResource(Res.plurals.match_count, matches, matches), Modifier.padding(start = 20.dp, end = 20.dp, bottom = space.s16),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css())
                }
                if (sections.isEmpty() && new.isEmpty() && suggested.isEmpty()) item(key = "none") {
                    NoMatch(filter.query.trim(), hidden = searching && everything.any { it.matches(filter.query) },
                        onCreate = if (swapFor == null) ({ form = it }) else null)
                }
                if (swapped != null && mates.isEmpty() && !searching) item(key = "no alternatives") { NoAlternatives(swapped.name) }
                block("created", Res.string.created_by_you, new, row = row)
                block("alternatives", Res.string.alternatives, suggested,
                    note = if (suggested.firstOrNull()?.id == swapped?.alternativeId) Res.string.swap_line else Res.string.swap_line_pattern, row = row)
                for ((muscle, those) in sections) block(muscle.key, muscle.label, those, row = row)
            }
        }
        if (ticks) PickBar(picked.size, own, onSuperset = onSuperset?.let { { it(picked) } }, onAdd = { pick(picked) },
            Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() + space.s12).then(sides).padding(horizontal = space.s16)
                .onSizeChanged { barHeight = maxOf(barHeight, it.height) })
    }
    CompositionLocalProvider(LocalGlassSource provides (shell ?: own)) {
        if (sheet) FilterSheet(filter, onChange = ::change, onDone = { sheet = false })
        form?.let { name ->
            ExerciseForm(null, onDismiss = { form = null }, onSaved = { id ->
                form = null
                if (pick != null) {
                    picked += id
                    created += id
                    // So it is seen at once, whatever its name.
                    change(filter.copy(query = ""))
                }
            }, name = name)
        }
    }
}

/** [exercises] as one block under a heading that stays while they scroll, with a [note] under it; nothing when there are none. */
private fun LazyListScope.block(key: String, title: StringResource, exercises: List<Exercise>, note: StringResource? = null, row: @Composable (Exercise) -> Unit) {
    if (exercises.isEmpty()) return
    stickyHeader(key = key) { LibraryHeading(stringResource(title)) }
    itemsIndexed(exercises, key = { _, e -> "$key ${e.id}" }) { i, e ->
        val last = i == exercises.lastIndex
        val side = StriveTheme.spacing.s16
        Box(Modifier.padding(start = side, end = side, bottom = if (last && note == null) side else 0.dp)) {
            BlockRow(i == 0, last, inset = 72.dp) { row(e) }
        }
    }
    if (note != null) item(key = "$key note") {
        val space = StriveTheme.spacing
        Text(stringResource(note), Modifier.padding(start = space.s32, top = space.s8, end = space.s32, bottom = space.s16),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css())
    }
}

/** EX-04-none: nothing to suggest for the exercise [name], and how to change that. */
@Composable
private fun NoAlternatives(name: String) {
    val space = StriveTheme.spacing
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.padding(start = space.s16, end = space.s16, bottom = space.s16).fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large).padding(space.s16),
        horizontalArrangement = Arrangement.spacedBy(space.s12), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(StriveIcons.Swap, contentDescription = null, Modifier.size(20.dp), tint = grey)
        Text(stringResource(Res.string.swap_none, name), color = grey, style = MaterialTheme.typography.bodyMedium.css())
    }
}

/**
 * `.pickbar`, glass over the list that is [source]: Superset, which takes two of the [count] ticked, and Add, which takes one. At one
 * ticked a line over it says what Superset waits for.
 */
@Composable
private fun PickBar(count: Int, source: HazeState, onSuperset: (() -> Unit)?, onAdd: () -> Unit, modifier: Modifier) =
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        val space = StriveTheme.spacing
        // Both panels take the taps that no button does, or they would tick the row behind.
        if (count == 1) Text(
            stringResource(Res.string.superset_needs_two),
            Modifier.panel().background(MaterialTheme.colorScheme.surfaceContainerHighest, ShapeFull).padding(horizontal = space.s12, vertical = space.s4),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css(), textAlign = TextAlign.Center,
        )
        // At the largest text sizes the two labels do not fit side by side, so there the buttons stand one over the other.
        val stacked = LocalDensity.current.fontScale > 1.5f
        val buttons: @Composable () -> Unit = {
            val width = if (stacked) Modifier.fillMaxWidth() else Modifier
            ActionButton(if (count == 0) stringResource(Res.string.superset_none) else stringResource(Res.string.superset_count, count),
                { onSuperset?.invoke() }, width, enabled = count > 1 && onSuperset != null, bar = true)
            ActionButton(if (count == 0) stringResource(Res.string.add_none) else stringResource(Res.string.add_count, count),
                onAdd, width, kind = ActionKind.Filled, enabled = count > 0, bar = true)
        }
        // Border-box, as the tab bar: the hairline edge takes its room inside the glass, before the 8 dp padding.
        val glass = Modifier.fillMaxWidth().panel().glass(source, StriveTheme.glass, shape = if (stacked) MaterialTheme.shapes.extraLarge else ShapeFull)
            .padding(space.s8 + StriveTheme.borders.hairline)
        if (stacked) Column(glass, Arrangement.spacedBy(space.s8)) { buttons() } else ButtonRow(glass, content = buttons)
    }

/** ⋯ and its menu (EX-01-sort): the order within each muscle, [chosen] by its index in [Sort]. */
@Composable
private fun SortMenu(chosen: Int, onChoose: (Int) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    RoundButton(StriveIcons.More, stringResource(Res.string.sort), { open = true }, kind = RoundKind.Teal)
    GlassMenu(open, { open = false }) {
        MenuTitle(stringResource(Res.string.sort_by))
        for (sort in Sort.entries) {
            val label = when (sort) {
                Sort.Name -> Res.string.sort_name
                Sort.MostUsed -> Res.string.sort_most
                Sort.LastUsed -> Res.string.sort_last
            }
            MenuRow(stringResource(label), { open = false; onChoose(sort.ordinal) }, checked = sort.ordinal == chosen)
        }
    }
}

/** `.srch`: the search among [count] exercises, and the filter's button, filled while a filter is on (#17 R1). */
@Composable
private fun SearchRow(filter: LibraryFilter, count: Int, onChange: (LibraryFilter) -> Unit, onFilter: () -> Unit, modifier: Modifier) = Row(
    modifier.padding(horizontal = StriveTheme.spacing.s16), Arrangement.spacedBy(StriveTheme.spacing.s8), Alignment.CenterVertically,
) {
    InputField(filter.query, { onChange(filter.copy(query = it)) }, Modifier.weight(1f), stringResource(Res.string.search_count, count),
        StriveIcons.Search, onClear = { onChange(filter.copy(query = "")) })
    RoundButton(StriveIcons.Sliders, stringResource(if (filter.filtering) Res.string.filter_on else Res.string.filter), onFilter,
        kind = if (filter.filtering) RoundKind.On else RoundKind.Disc, iconSize = 20.dp)
}

/** `.chips`: what the sheet's equipment filters on, each taken away by a tap, then the patterns and the two categories, one at a time. */
@Composable
private fun Chips(filter: LibraryFilter, onChange: (LibraryFilter) -> Unit, modifier: Modifier) {
    val chips = Patterns.keys.map { Chip.Pattern(it) } + Chip.Of(Category.Mobility) + Chip.Of(Category.Conditioning)
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = StriveTheme.spacing.s16), horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        // Without keys: a row at its start then shows a new equipment chip, where keys would hold it at the chip that was first.
        items(Equipment.filterKeys { it in filter.equipment }.toList()) { (value, name) ->
            val label = stringResource(name)
            ChoiceChip(label, selected = true, { onChange(filter.copy(equipment = filter.equipment - value)) }, trailing = StriveIcons.X,
                description = stringResource(Res.string.remove_filter, label))
        }
        items(chips) { chip ->
            val label = when (chip) {
                is Chip.Pattern -> stringResource(Patterns.getValue(chip.name))
                is Chip.Of -> stringResource(if (chip.category == Category.Mobility) Res.string.chip_mobility else Res.string.chip_conditioning)
            }
            ChoiceChip(label, chip == filter.chip, { onChange(filter.copy(chip = if (chip == filter.chip) null else chip)) })
        }
    }
}

/**
 * EX-01-nomatch: no row to show. After a search it says why: nothing is called [query], which [onCreate] can then make, or what is
 * called that is [hidden] from this list.
 */
@Composable
private fun NoMatch(query: String, hidden: Boolean, onCreate: ((String) -> Unit)?) = EmptyState(
    StriveIcons.Search, stringResource(Res.string.no_match),
    if (hidden) stringResource(Res.string.no_match_hidden) else if (query.isNotEmpty()) stringResource(Res.string.no_match_line, query) else null,
    Modifier.padding(horizontal = StriveTheme.spacing.s16),
    if (query.isEmpty() || hidden || onCreate == null) null else ({
        ActionButton(stringResource(Res.string.create_named, query), { onCreate(query) }, kind = ActionKind.Filled, icon = StriveIcons.Plus,
            inset = StriveTheme.spacing.s24)
    }),
)

/** EX-02: Clear takes back what the sheet can tick and leaves the search and the chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(filter: LibraryFilter, onChange: (LibraryFilter) -> Unit, onDone: () -> Unit) = HeaderSheet(
    stringResource(Res.string.filter), onDone, cancel = stringResource(Res.string.filter_clear),
    onCancel = { onChange(filter.copy(equipment = emptySet(), marks = DefaultMarks)) }, done = stringResource(Res.string.done), cancelDim = !filter.filtering,
) {
    val space = StriveTheme.spacing
    // The chips scroll when a large text size outgrows the screen, so Clear and Done stay on it.
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(space.s12)) {
        ListGroup(stringResource(Res.string.equipment), inset = space.s4) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalArrangement = Arrangement.spacedBy(space.s8)) {
                for ((value, label) in Equipment) {
                    val on = value in filter.equipment
                    ChoiceChip(stringResource(label), on, { onChange(filter.copy(equipment = if (on) filter.equipment - value else filter.equipment + value)) })
                }
            }
        }
        ListGroup(stringResource(Res.string.in_my_programmes), footnote = stringResource(Res.string.no_hidden), inset = space.s4) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalArrangement = Arrangement.spacedBy(space.s8)) {
                for (mark in listOf(Mark.Yes, Mark.Sub, Mark.Test, null, Mark.No)) {
                    val on = mark in filter.marks
                    ChoiceChip(stringResource(mark.label), on, { onChange(filter.copy(marks = if (on) filter.marks - mark else filter.marks + mark)) })
                }
            }
        }
    }
}

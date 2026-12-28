package se.carlsmeister.strive.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Mark
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.BlockRow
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
import se.carlsmeister.strive.workout.Btn
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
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
import strive.shared.generated.resources.swap_exercise
import strive.shared.generated.resources.alternatives
import strive.shared.generated.resources.superset_count

/**
 * The exercise library (#17 L1, EX-01): one list with a sticky heading per muscle, search, a sort menu, pattern chips, a filter sheet and +
 * for a new exercise, which a search that nothing matches offers too, with its words as the name. Given [pick] it is the add-exercise
 * picker (Q19): rows tick in the order tapped, and the bar at the bottom hands them over with Add, or as one superset with Superset given
 * [onSuperset] (queue item 7); an exercise made with New is ticked and stands first (EX-03-created). Given [swapFor] as well it swaps that
 * exercise (Q8): one tap picks, and its swap alternative comes first, then the exercises of the same category and pattern. [parent] names
 * the screen back goes to; the picker has none, as it ends in Cancel.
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
    val picking = ticks && picked.isNotEmpty()
    // In a tab the shell's source is this screen; the picker routes have none, so the screen is its own, for the sheets' glass.
    val own = rememberHazeState()
    val shell = LocalGlassSource.current
    Box(Modifier.fillMaxSize().then(if (shell == null) Modifier.hazeSource(own).background(MaterialTheme.colorScheme.background) else Modifier)) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).then(sides)) {
            if (pick == null) {
                NavBar(if (titleGone) stringResource(Res.string.library) else "", back = parent, onBack = onBack, glassed = list.canScrollBackward) {
                    SortMenu(order) { order = it; list.requestScrollToItem(0) }
                    RoundButton(StriveIcons.Plus, stringResource(Res.string.new_exercise), { form = "" }, kind = RoundKind.Teal)
                }
            } else {
                NavBar(stringResource(if (swapFor != null) Res.string.swap_exercise else Res.string.add_exercises),
                    cancel = stringResource(Res.string.cancel), onBack = onBack, glassed = list.canScrollBackward) {
                    if (swapFor == null) NavText(stringResource(Res.string.new_short), { form = "" })
                }
            }
            val everything = library ?: return@Column
            val exercises = all ?: return@Column
            val log = performances ?: return@Column
            val sections = remember(exercises, filter, order, log) { filter(exercises, filter, Sort.entries[order], log) }
            val suggested = remember(everything, exercises, filter, swapFor) {
                everything.firstOrNull { it.id == swapFor }?.let { listed(alternatives(exercises, it), it, filter) }.orEmpty()
            }
            val searching = filter.query.isNotBlank()
            val matches = if (searching) (sections.values.flatten() + suggested).distinctBy { it.id }.size else 0
            val swedish = Locale.current.language == "sv"
            val row: @Composable (Exercise, Boolean) -> Unit = { e, new ->
                ExerciseRow(e, log[e.id]?.text(e.type, swedish), filter.query,
                    onClick = { if (pick == null) onOpen(e.id) else if (ticks) toggle(e.id) else pick(listOf(e.id)) },
                    picked = if (ticks) e.id in picked else null, created = new)
            }
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(
                top = space.s8, bottom = padding.calculateBottomPadding() + if (picking) StriveTheme.sizes.touch + space.s32 else 0.dp,
            )) {
                if (pick == null) item(key = "title") { LargeTitle(stringResource(Res.string.library), Modifier.padding(horizontal = space.s16)) }
                item(key = "search") {
                    SearchRow(filter, exercises.size, ::change, onFilter = { sheet = true }, Modifier.padding(top = if (pick == null) space.s16 else 0.dp))
                }
                item(key = "chips") { Chips(filter, ::change, Modifier.padding(top = space.s16, bottom = if (matches > 0) space.s8 else space.s16)) }
                if (matches > 0) item(key = "matches") {
                    Text(pluralStringResource(Res.plurals.match_count, matches, matches), Modifier.padding(start = 20.dp, end = 20.dp, bottom = space.s16),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css())
                }
                if (sections.isEmpty() && mine.isEmpty() && suggested.isEmpty()) item(key = "none") {
                    NoMatch(filter.query.trim(), hidden = searching && everything.any { it.matches(filter.query) },
                        onCreate = if (swapFor == null) ({ form = it }) else null)
                }
                block("created", Res.string.created_by_you, mine) { row(it, true) }
                block("alternatives", Res.string.alternatives, suggested) { row(it, false) }
                for ((muscle, those) in sections) block(muscle.key, muscle.label, those) { row(it, false) }
            }
        }
        // Queue item 7's bar: Superset (n) beside Lägg till (n) once something is ticked; a superset takes two.
        if (picking) Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding()).then(sides).padding(space.s16).fillMaxWidth()
                .background(StriveTheme.glass.thick, ShapeFull).padding(space.s8),
            horizontalArrangement = Arrangement.spacedBy(space.s8),
        ) {
            val colors = MaterialTheme.colorScheme
            Btn({ onSuperset?.invoke(picked) }, Modifier.weight(1f).height(StriveTheme.sizes.touch), container = colors.surfaceContainerHighest,
                content = colors.primary, shape = ShapeFull, enabled = picked.size > 1 && onSuperset != null) {
                Text(stringResource(Res.string.superset_count, picked.size), style = MaterialTheme.typography.titleSmall)
            }
            Btn({ pick(picked) }, Modifier.weight(1f).height(StriveTheme.sizes.touch), container = colors.primary, content = colors.onPrimary, shape = ShapeFull) {
                Text(stringResource(Res.string.add_count, picked.size), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    CompositionLocalProvider(LocalGlassSource provides (shell ?: own)) {
        if (sheet) FilterSheet(filter, onChange = ::change, onDone = { sheet = false })
        form?.let { name ->
            ExerciseForm(null, onDismiss = { form = null }, onSaved = { id ->
                form = null
                if (pick != null) {
                    picked += id
                    created += id
                }
            }, name = name)
        }
    }
}

/** [exercises] as one block under a heading that stays while they scroll; nothing when there are none. */
private fun LazyListScope.block(key: String, title: StringResource, exercises: List<Exercise>, row: @Composable (Exercise) -> Unit) {
    if (exercises.isEmpty()) return
    stickyHeader(key = key) { LibraryHeading(stringResource(title)) }
    itemsIndexed(exercises, key = { _, e -> "$key ${e.id}" }) { i, e ->
        val last = i == exercises.lastIndex
        val side = StriveTheme.spacing.s16
        Box(Modifier.padding(start = side, end = side, bottom = if (last) side else 0.dp)) { BlockRow(i == 0, last, inset = 72.dp) { row(e) } }
    }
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
) {
    if (query.isNotEmpty() && !hidden && onCreate != null) ActionButton(stringResource(Res.string.create_named, query), { onCreate(query) },
        Modifier.padding(top = StriveTheme.spacing.s8), ActionKind.Filled, icon = StriveIcons.Plus, inset = StriveTheme.spacing.s24)
}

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

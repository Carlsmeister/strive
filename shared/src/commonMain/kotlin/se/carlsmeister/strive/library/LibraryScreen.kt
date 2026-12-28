package se.carlsmeister.strive.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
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
import se.carlsmeister.strive.ui.HeaderSheet
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.RoundButton
import se.carlsmeister.strive.ui.RoundKind
import se.carlsmeister.strive.workout.Btn
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.archived
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.chip_conditioning
import strive.shared.generated.resources.chip_mobility
import strive.shared.generated.resources.created_by_you
import strive.shared.generated.resources.done
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.filter
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.library
import strive.shared.generated.resources.new_exercise
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.no_match
import strive.shared.generated.resources.per_side_short
import strive.shared.generated.resources.search
import strive.shared.generated.resources.swap_exercise
import strive.shared.generated.resources.alternatives
import strive.shared.generated.resources.superset_count

/**
 * The exercise library (#17 L1): one list with a sticky heading per muscle, search, pattern chips, a filter sheet and + for a new
 * exercise. Given [pick] it is the add-exercise picker (Q19): rows tick in the order tapped, and the bar at the bottom hands them over
 * with Add, or as one superset with Superset given [onSuperset] (queue item 7); an exercise made with New is ticked and stands first
 * (EX-03-created). Given [swapFor] as well it swaps that exercise (Q8): one tap picks, and its swap alternative comes first, then the
 * exercises marked Swap with the same pattern. [parent] names the screen back goes to; the picker has none, as it ends in Cancel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryScreen(padding: PaddingValues, parent: String?, onOpen: (Long) -> Unit, onBack: () -> Unit, pick: ((List<Long>) -> Unit)? = null,
                           swapFor: Long? = null, onSuperset: ((List<Long>) -> Unit)? = null) {
    var picked by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var created by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val graph = LocalAppGraph.current
    // Null until the first read, so the saved scroll position is not spent on an empty list. One read gives the list and the exercise being
    // swapped, which may be archived: read apart, the alternatives could come after the list and stand above where it is scrolled to.
    val library by remember { graph.exercises.library() }.collectAsState(null)
    val all = remember(library) { if (pick == null) library else library?.filterNot { it.archived } }
    var filter by rememberSaveable(stateSaver = LibraryFilterSaver) { mutableStateOf(LibraryFilter()) }
    var sheet by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf(false) }
    val sections = remember(all, filter) { all?.let { filter(it, filter) } }
    val mine = created.mapNotNull { id -> all?.firstOrNull { it.id == id } }
    val list = rememberLazyListState()
    // A new filter starts at the top; a plain scroll would be undone by the list following the old first row's key.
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

    val picking = pick != null && swapFor == null && picked.isNotEmpty()
    // In a tab the shell's source is this screen; the picker routes have none, so the screen is its own, for the sheets' glass.
    val own = rememberHazeState()
    val shell = LocalGlassSource.current
    Box(Modifier.fillMaxSize().then(if (shell == null) Modifier.hazeSource(own).background(MaterialTheme.colorScheme.background) else Modifier)) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).then(sides)) {
            if (pick == null) {
                NavBar("", back = parent, onBack = onBack) {
                    RoundButton(StriveIcons.Plus, stringResource(Res.string.new_exercise), { form = true }, kind = RoundKind.Teal)
                }
                Text(stringResource(Res.string.library), Modifier.padding(horizontal = space.s16), style = MaterialTheme.typography.headlineMedium)
            } else {
                NavBar(stringResource(if (swapFor != null) Res.string.swap_exercise else Res.string.add_exercises),
                    cancel = stringResource(Res.string.cancel), onBack = onBack) {
                    if (swapFor == null) NavText(stringResource(Res.string.new_short), { form = true })
                }
            }
            Row(Modifier.padding(horizontal = space.s16, vertical = space.s8), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.s8)) {
                OutlinedTextField(filter.query, { change(filter.copy(query = it)) }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text(stringResource(Res.string.search)) })
                // The button fills while a filter is on (#17 R1).
                if (filter.filtering) FilledTonalButton({ sheet = true }) { Text(stringResource(Res.string.filter)) }
                else TextButton({ sheet = true }) { Text(stringResource(Res.string.filter)) }
            }
            Chips(filter.chip) { change(filter.copy(chip = if (filter.chip == it) null else it)) }
            if (sections == null) return@Column
            if (sections.isEmpty() && mine.isEmpty()) {
                Text(stringResource(Res.string.no_match), Modifier.padding(space.s16), style = MaterialTheme.typography.bodyLarge)
            }
            val swapped = library?.firstOrNull { it.id == swapFor }
            val suggested = swapped?.let { alternatives(all.orEmpty(), it) }.orEmpty()
            LazyColumn(Modifier.fillMaxSize(), list,
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + if (picking) StriveTheme.sizes.touch + space.s32 else 0.dp)) {
                if (mine.isNotEmpty()) {
                    stickyHeader(key = "created") { Heading(Res.string.created_by_you) }
                    items(mine, key = { "c${it.id}" }) { e -> ExerciseRow(e, picked = e.id in picked, created = true) { toggle(e.id) } }
                }
                if (suggested.isNotEmpty() && pick != null) {
                    stickyHeader(key = "alternatives") { Heading(Res.string.alternatives) }
                    items(suggested, key = { "a${it.id}" }) { e -> ExerciseRow(e, picked = null) { pick(listOf(e.id)) } }
                }
                for ((muscle, exercises) in sections) {
                    stickyHeader(key = muscle) { Heading(muscle.label) }
                    items(exercises, key = { it.id }) { e ->
                        if (pick == null) ExerciseRow(e, picked = null) { onOpen(e.id) }
                        else if (swapFor != null) ExerciseRow(e, picked = null) { pick(listOf(e.id)) }
                        else ExerciseRow(e, picked = e.id in picked) { toggle(e.id) }
                    }
                }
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
        if (form) ExerciseForm(null, onDismiss = { form = false }, onSaved = { id ->
            form = false
            if (pick != null) {
                picked += id
                created += id
            }
        })
    }
}

@Composable
private fun Heading(title: StringResource) = Text(
    stringResource(title),
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
        .padding(horizontal = StriveTheme.spacing.s16, vertical = StriveTheme.spacing.s8),
    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun Chips(selected: Chip?, onTap: (Chip) -> Unit) {
    val chips = Patterns.keys.map { Chip.Pattern(it) } + Chip.Of(Category.Mobility) + Chip.Of(Category.Conditioning)
    LazyRow(contentPadding = PaddingValues(horizontal = StriveTheme.spacing.s16), horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        items(chips) { chip ->
            val label = when (chip) {
                is Chip.Pattern -> stringResource(Patterns.getValue(chip.name))
                is Chip.Of -> stringResource(if (chip.category == Category.Mobility) Res.string.chip_mobility else Res.string.chip_conditioning)
            }
            FilterChip(selected = chip == selected, onClick = { onTap(chip) }, label = { Text(label) })
        }
    }
}

/** One exercise. [created] is a row under "Created by you", which says it is new and whether it is done per side. */
@Composable
private fun ExerciseRow(exercise: Exercise, picked: Boolean?, created: Boolean = false, onClick: () -> Unit) {
    val space = StriveTheme.spacing
    Row(Modifier.fillMaxWidth().heightIn(min = StriveTheme.sizes.touch).clickable(onClick = onClick).padding(horizontal = space.s16, vertical = space.s8),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.s8)) {
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
            val pattern = Patterns[exercise.pattern]?.let { stringResource(it) } ?: exercise.pattern
            val equipment = Equipment[exercise.equipment]?.let { stringResource(it) } ?: exercise.equipment
            val side = if (created && exercise.perSide) stringResource(Res.string.per_side_short) else ""
            val line = listOf(pattern, equipment, side).filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // An unmarked exercise that is neither new nor archived has no badge (#17 choice 11).
        val badge = if (created) Res.string.new_short else if (exercise.archived) Res.string.archived else exercise.mark?.label
        badge?.let {
            Text(stringResource(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small).padding(horizontal = space.s8))
        }
        // A choice gets a checkmark (#16, Lists and tables).
        if (picked != null) Text(if (picked) "✓" else "", Modifier.width(space.s24), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(filter: LibraryFilter, onChange: (LibraryFilter) -> Unit, onDone: () -> Unit) {
    val space = StriveTheme.spacing
    HeaderSheet(stringResource(Res.string.filter), onDone, done = stringResource(Res.string.done)) {
        Text(stringResource(Res.string.equipment), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(space.s8)) {
            for ((value, label) in Equipment) {
                val on = value in filter.equipment
                FilterChip(on, { onChange(filter.copy(equipment = if (on) filter.equipment - value else filter.equipment + value)) },
                    label = { Text(stringResource(label)) })
            }
        }
        Text(stringResource(Res.string.in_my_programmes), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(space.s8)) {
            for (mark in listOf(Mark.Yes, Mark.Sub, Mark.Test, null, Mark.No)) {
                val on = mark in filter.marks
                FilterChip(on, { onChange(filter.copy(marks = if (on) filter.marks - mark else filter.marks + mark)) },
                    label = { Text(stringResource(mark.label)) })
            }
        }
    }
}
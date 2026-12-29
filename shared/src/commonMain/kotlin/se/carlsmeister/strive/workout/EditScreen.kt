package se.carlsmeister.strive.workout

import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.defaultPlates
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.data.loggable
import se.carlsmeister.strive.data.plates
import se.carlsmeister.strive.data.unitIn
import se.carlsmeister.strive.plan.SaveTemplatePrompt
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.settle
import se.carlsmeister.strive.ui.ActionButton
import se.carlsmeister.strive.ui.ActionKind
import se.carlsmeister.strive.ui.ActionSheet
import se.carlsmeister.strive.ui.Alert
import se.carlsmeister.strive.ui.ListBlock
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.SheetAction
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.add_set
import strive.shared.generated.resources.add_set_rest
import strive.shared.generated.resources.already_open
import strive.shared.generated.resources.already_open_body
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.change_end
import strive.shared.generated.resources.change_start
import strive.shared.generated.resources.delete
import strive.shared.generated.resources.delete_workout
import strive.shared.generated.resources.delete_workout_body
import strive.shared.generated.resources.delete_workout_question
import strive.shared.generated.resources.discard_changes
import strive.shared.generated.resources.do_again
import strive.shared.generated.resources.done
import strive.shared.generated.resources.ended
import strive.shared.generated.resources.keep_editing
import strive.shared.generated.resources.keep_going
import strive.shared.generated.resources.log_and_save
import strive.shared.generated.resources.save_as_template
import strive.shared.generated.resources.save_without
import strive.shared.generated.resources.started
import strive.shared.generated.resources.superset_rest
import strive.shared.generated.resources.unlogged
import strive.shared.generated.resources.unsaved_question

/** What lies over the edit: a question before it saves, drops, deletes or repeats, the exercises' order, or a new template's name. */
private sealed interface Over {
    data object Unlogged : Over
    data object Unsaved : Over
    data object Delete : Over
    data class AlreadyOpen(val name: String) : Over
    data object Order : Over
    data object Naming : Over
}

/**
 * The edit of the past workout [id] (WO-25): the detail's heading, the times, and the active workout's rows with every exercise open, over
 * the workout's copy (ADR 0012), so nothing reaches the workout before Done. What ends the edit runs in [endings], which outlives the
 * screen: cut off by a tab switch after its write, it would leave the edit on the stack without a copy to show. Save as template runs there
 * too, and leaves the edit open and unsaved. [onDock] says when the dock covers the screen's foot, [onAgain] repeats the copy it gets the
 * id of, settling the toast itself once it starts, or gives the workout already open, and [onOpenWorkout] goes to that one.
 */
@Composable
internal fun EditScreen(id: Long, padding: PaddingValues, endings: CoroutineScope, onAddExercises: (Long) -> Unit, onSwap: (SessionExercise) -> Unit,
                        onDock: (Boolean) -> Unit, onClose: () -> Unit, onDeleted: () -> Unit, onAgain: suspend (Long) -> Workout?, onOpenWorkout: () -> Unit) {
    val graph = LocalAppGraph.current
    val sessions = graph.sessions
    val toasts = graph.toasts
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Long?>(null) }
    var editField by remember { mutableStateOf<Int?>(null) }
    fun edit(set: Long?, field: Int? = null) { editing = set; editField = field }
    var over by remember { mutableStateOf<Over?>(null) }
    // The time being corrected, by its prompt's title.
    var correcting by remember { mutableStateOf<StringResource?>(null) }

    // True from the moment save, drop or delete ends the edit.
    var ending by remember { mutableStateOf(false) }

    // Read fresh, as the last write may not have reached the screen, and without an exercise waiting on Undo. Null once the edit has ended.
    suspend fun edited(): Workout? {
        // Before the workout: a hold that ends between the two reads deletes the exercise first, so it is hidden here or gone there.
        val hidden = toasts.hidden.value
        return sessions.workout(-id).first()?.without(hidden)
    }

    // Save, drop and delete settle the toast once the choice is made and not before, so Undo outlives a question answered with Keep editing or Cancel.
    fun save(how: Finish) = endings.launch {
        // An edit with no logged set left would be stored as an empty workout.
        if (edited()?.keepsASet(how) == false) { over = Over.Delete; return@launch }
        ending = true
        toasts.settle()
        sessions.saveEdit(id, how)
        onClose()
    }
    fun done() = scope.launch { if (edited()?.finishTap == FinishTap.Ask) over = Over.Unlogged else save(Finish.WithoutThem) }
    fun drop() = endings.launch { ending = true; toasts.settle(); sessions.discard(-id); onClose() }
    fun cancel() = scope.launch {
        val before = sessions.workout(id).first()
        val after = edited()
        if (before != null && after != null && changed(before, after)) over = Over.Unsaved else drop()
    }
    fun delete() = endings.launch { ending = true; toasts.settle(); sessions.discard(id); onDeleted() }
    fun again() = endings.launch { onAgain(-id)?.let { over = Over.AlreadyOpen(it.name) } }
    fun saveTemplate(name: String) = endings.launch {
        graph.templates.save(edited() ?: return@launch, name)
        toasts.show(WorkoutToast.TemplateSaved)
    }

    // Back closes the dock, then cancels as the bar does. Added after the navigation's own handlers, so it is asked first.
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true,
        onBackCompleted = { if (editing != null) edit(null) else cancel() })

    val copy by remember(id) { sessions.workout(-id) }.collectAsState(null)
    // Null until read, and waited for: an exercise without a unit of its own would flash kg to a user with lb.
    val unitSetting by remember { graph.settings.defaultUnit() }.collectAsState(null)
    // The copy is gone once the edit ends, while this screen is still fading away; keep showing the last one.
    val last = remember { mutableStateOf<Workout?>(null) }
    copy?.let { last.value = it }
    val hidden by toasts.hidden.collectAsState()
    val w = (last.value ?: return).without(hidden)
    val defaultUnit = unitSetting ?: return
    val space = StriveTheme.spacing
    val place = if (StriveTheme.reduceMotion) null else Motion.settle(IntOffset.VisibilityThreshold)
    val haze = rememberHazeState()
    val list = rememberLazyListState()
    val restSetting by remember { graph.settings.get(REST_KEY) }.collectAsState(null)
    val defaultRest = defaultRest(restSetting)
    val start = local(w.startedAt)
    val tags = tags(w.exercises.filterNot { it.skipped })
    val open = editing?.let(w::setAt)
    DisposableEffect(open != null) {
        onDock(open != null)
        onDispose { onDock(false) }
    }

    Box(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalGlassSource provides haze) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            NavBar(w.name, cancel = stringResource(Res.string.cancel), onBack = { cancel() }, glassed = list.canScrollBackward) {
                NavText(stringResource(Res.string.done), { done() }, bold = true)
            }
            LazyColumn(
                // Its own background inside the source, as on the open workout, or the dock's glass would show the list sharp.
                Modifier.fillMaxSize().hazeSource(haze).background(MaterialTheme.colorScheme.background), list,
                contentPadding = PaddingValues(space.s16, space.s8, space.s16, padding.calculateBottomPadding() + space.s24),
            ) {
                item(key = "header") {
                    Column(Modifier.padding(top = space.s4), verticalArrangement = Arrangement.spacedBy(space.s4)) {
                        // `.whead .name`: 700 28/34.
                        Text(dayHeading(start), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium.board(), fontWeight = FontWeight.Bold)
                        DateLine(w, dateFirst = false)
                    }
                }
                item(key = "times") {
                    ListBlock(listOfNotNull(
                        { TimeRow(stringResource(Res.string.started), w.startedAt) { correcting = Res.string.change_start } },
                        w.endedAt?.let { end -> { TimeRow(stringResource(Res.string.ended), end) { correcting = Res.string.change_end } } },
                    ), Modifier.padding(top = space.s16))
                }
                for (block in blocks(w.exercises)) {
                    val (skipped, members) = block.partition { it.skipped }
                    val superset = members.size > 1
                    val sets = if (members.isEmpty()) emptyList() else rounds(members).flatten()
                    val badges = members.associate { it.id to badges(it.sets) }
                    if (superset) item(key = "g${block.first().id}") {
                        val rest = rounds(members).firstOrNull()?.last()?.let { (e, i) -> restOf(e.sets[i], defaultRest) } ?: defaultRest
                        SupersetLabel(stringResource(Res.string.superset_rest, clock(rest.toLong())),
                            Modifier.animateItem(placementSpec = place).padding(top = space.s32))
                    }
                    // `.exh`'s own 16, in a superset too: the open workout's board overrides that one inline, WO-25's does not. Alone,
                    // `.body`'s 16 gap comes over it, as over the superset's label.
                    members.forEach { e ->
                        item(key = "h${e.id}") {
                            val top = if (superset) space.s16 else space.s32
                            ExerciseHeader(w, e, defaultRest, defaultUnit, tags[e.id], onFold = null, onSwap = { onSwap(e) }, onOrder = { over = Over.Order },
                                Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = place).edge(superset).padding(top = top))
                        }
                    }
                    if (members.map { it.type to it.unitIn(defaultUnit) }.distinct().size == 1) item(key = "c${block.first().id}") {
                        Box(Modifier.edge(superset)) {
                            ColumnLabels(members[0].type, members[0].unitIn(defaultUnit), members[0].perSide, past = true, letters = superset)
                        }
                    }
                    sets.forEachIndexed { n, (e, i) ->
                        val s = e.sets[i]
                        item(key = s.id) {
                            // `.srow`'s 1.5 margins collapse between two rows, and no rest line parts them here.
                            val top = if (n == 0) 1.5.dp else 0.dp
                            Box(Modifier.edge(superset).bleed(6.dp).padding(top = top, bottom = 1.5.dp).animateItem(placementSpec = place)) {
                                SwipeToDelete(RowShape, onDelete = { scope.launch { sessions.deleteSet(s.id) } }) {
                                    SetRow(
                                        "set ${e.name} ${i + 1}", badges.getValue(e.id)[i], s, e.type, e.unitIn(defaultUnit), current = false,
                                        prev = null, number = numberAsWorking(e.sets, i),
                                        onKind = { kind -> scope.launch { sessions.setKind(s.id, kind) } },
                                        onOpen = { f -> tap { edit(s.id, f) } },
                                        onCheck = { tap { if (s.done || s.loggable(e.type)) scope.launch { sessions.saveSet(s.copy(done = !s.done)) } else edit(s.id) } },
                                        guard = { tap(it) }, letter = tags[e.id], past = true,
                                    )
                                }
                            }
                        }
                    }
                    members.forEachIndexed { n, e ->
                        item(key = "a${e.id}") {
                            val rest = e.sets.lastOrNull()?.let { restOf(it, defaultRest) } ?: defaultRest
                            val text = if (superset && n < members.lastIndex) stringResource(Res.string.add_set)
                                else stringResource(Res.string.add_set_rest, clock(rest.toLong()))
                            val top = if (n == 0 && sets.isNotEmpty()) 4.5.dp else 6.dp
                            AddButton(text, 40.dp, RoundedCornerShape(12.dp), Modifier.edge(superset).padding(top = top).animateItem(placementSpec = place),
                                letter = tags[e.id]) { scope.launch { sessions.addSet(e.id) } }
                        }
                    }
                    skipped.forEachIndexed { n, e ->
                        item(key = "o${e.id}") {
                            Box(Modifier.padding(top = if (n == 0) space.s16 else 0.dp).animateItem(placementSpec = place)) {
                                ExerciseOverview(e, first = n == 0, last = n == skipped.lastIndex) { scope.launch { sessions.skip(e.id, false) } }
                            }
                        }
                    }
                }
                item(key = "end") {
                    // `.vstack`'s own 12 and 8 over `.body`'s 16 gap.
                    Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(space.s8)) {
                        AddButton(stringResource(Res.string.add_exercises), 50.dp, MaterialTheme.shapes.large) { onAddExercises(w.id) }
                        ActionButton(stringResource(Res.string.do_again), { again() }, Modifier.fillMaxWidth().padding(top = space.s16), icon = StriveIcons.Play)
                        // Without a set outside its skipped exercises the template would be empty.
                        if (w.sets > 0) ActionButton(stringResource(Res.string.save_as_template), { over = Over.Naming }, Modifier.fillMaxWidth(), icon = StriveIcons.Copy)
                        ActionButton(stringResource(Res.string.delete_workout), { over = Over.Delete }, Modifier.fillMaxWidth(), ActionKind.Danger, icon = StriveIcons.Trash)
                    }
                }
            }
        }

        DockOverlay(open, onClose = { edit(null) }) { e, set ->
            val unit = e.unitIn(defaultUnit)
            val plates by remember(unit) { graph.settings.plates(unit) }.collectAsState(unit.defaultPlates)
            Dock(e, unit, set, defaultRest, haze, onSave = { scope.launch { sessions.saveSet(it) }; edit(null) }, onClose = { edit(null) },
                plates = plates, onBar = { b -> scope.launch { graph.exercises.setSettings(e.exerciseId, e.step, b, e.unit) } },
                field = editField, day = shortDay(start))
        }
        val toast by toasts.shown.collectAsState()
        ToastOverlay(toast, bottom = padding.calculateBottomPadding() + space.s8, toasts::undo)
        // The copy's sets are the workout's own once it is saved, so a tap from then until the screen has faded would change the workout.
        // The shield stands from the ending's start, as the screen sees the copy go only after the save.
        if (ending) Box(Modifier.fillMaxSize().pointerInput(Unit) {})

        // In the screen's glass source, so a sheet or an alert blurs the list behind it.
        correcting?.let { CorrectTime(w, it, scope) { correcting = null } }
        when (val o = over) {
            null -> {}
            Over.Order -> OrderDialog(w) { over = null }
            Over.Naming -> SaveTemplatePrompt(w, onSave = { over = null; saveTemplate(it) }, onDismiss = { over = null })
            Over.Unlogged -> {
                val left = w.countedSets - w.countedLogged
                ActionSheet(
                    pluralStringResource(Res.plurals.unlogged, left, left),
                    listOf(
                        SheetAction(pluralStringResource(Res.plurals.log_and_save, left)) { over = null; save(Finish.LogAsTheyStand) },
                        SheetAction(pluralStringResource(Res.plurals.save_without, left)) { over = null; save(Finish.WithoutThem) },
                    ),
                    stringResource(Res.string.keep_editing), onDismiss = { over = null },
                )
            }
            Over.Unsaved -> ActionSheet(
                stringResource(Res.string.unsaved_question),
                listOf(SheetAction(stringResource(Res.string.discard_changes), destructive = true) { over = null; drop() }),
                stringResource(Res.string.keep_editing), onDismiss = { over = null },
            )
            Over.Delete -> Alert(
                stringResource(Res.string.delete_workout_question), stringResource(Res.string.delete_workout_body, w.name, dayHeading(start)),
                stringResource(Res.string.delete), onConfirm = { over = null; delete() }, onDismiss = { over = null },
            )
            is Over.AlreadyOpen -> Alert(
                stringResource(Res.string.already_open), stringResource(Res.string.already_open_body, o.name), stringResource(Res.string.keep_going),
                onConfirm = { over = null; onOpenWorkout() }, onDismiss = { over = null }, destructive = false,
            )
        }
    } }
}

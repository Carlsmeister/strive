package se.carlsmeister.strive

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import se.carlsmeister.strive.ui.BackLabel
import se.carlsmeister.strive.ui.BubbleItem
import se.carlsmeister.strive.ui.StartBubbles
import se.carlsmeister.strive.ui.StartChoice
import se.carlsmeister.strive.ui.startChoices
import strive.shared.generated.resources.bubble_continue
import strive.shared.generated.resources.bubble_empty
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.bubble_from_template
import strive.shared.generated.resources.create_template
import strive.shared.generated.resources.last_done_desc
import strive.shared.generated.resources.name_time
import strive.shared.generated.resources.never_done
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.TemplateUpdate
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.calm
import se.carlsmeister.strive.theme.settle
import se.carlsmeister.strive.workout.EditScreen
import se.carlsmeister.strive.workout.HistoryScreen
import se.carlsmeister.strive.workout.BarState
import se.carlsmeister.strive.workout.barState
import se.carlsmeister.strive.workout.progress
import se.carlsmeister.strive.workout.SummaryScreen
import se.carlsmeister.strive.workout.WorkoutScreen
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.without
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.local
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.rememberNow
import se.carlsmeister.strive.workout.restLook
import se.carlsmeister.strive.workout.shortDay
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.back
import strive.shared.generated.resources.continue_workout
import strive.shared.generated.resources.workout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigation3.ui.NavDisplay
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.StringResource
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.export.ExportScreen
import se.carlsmeister.strive.library.ExerciseScreen
import se.carlsmeister.strive.library.LibraryScreen
import se.carlsmeister.strive.plan.ArchivedScreen
import se.carlsmeister.strive.plan.PlanScreen
import se.carlsmeister.strive.plan.TemplateEditor
import se.carlsmeister.strive.plan.TemplateEditorScreen
import se.carlsmeister.strive.plan.TemplateScreen
import se.carlsmeister.strive.plan.add
import se.carlsmeister.strive.plan.forStart
import se.carlsmeister.strive.theme.StriveTheme
import org.jetbrains.compose.resources.stringResource
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.close
import strive.shared.generated.resources.export
import strive.shared.generated.resources.library
import strive.shared.generated.resources.next_screen
import strive.shared.generated.resources.start_run
import strive.shared.generated.resources.tab_food
import strive.shared.generated.resources.tab_home
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.tab_you
import strive.shared.generated.resources.backup_make
import strive.shared.generated.resources.backup_restore
import strive.shared.generated.resources.backup_undo
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.ui.TabBar
import se.carlsmeister.strive.ui.RestRing
import se.carlsmeister.strive.ui.TabItem
import se.carlsmeister.strive.ui.WorkoutMiniBar
import se.carlsmeister.strive.ui.barBottom
import strive.shared.generated.resources.close_start
import strive.shared.generated.resources.back_to_workout
import strive.shared.generated.resources.bar_left_open
import strive.shared.generated.resources.tap_to_continue

// The navigation from #14: four tabs around a Start button. Every screen is a placeholder until its feature exists.
private enum class Tab(val title: StringResource) {
    Home(Res.string.tab_home), Food(Res.string.tab_food), Plan(Res.string.tab_plan), You(Res.string.tab_you)
}

private sealed interface Route
private data object Tabs : Route
/** A run, still a placeholder until #5. */
private data class Session(val title: StringResource) : Route
private data object ActiveWorkout : Route
/** The library as a picker for a workout, or for an edit's copy. */
private data class PickExercises(val sessionId: Long) : Route
private data class SwapExercise(val sessionExerciseId: Long, val exerciseId: Long) : Route
/** The summary after a workout. [update] is held here and not stored, so an app killed on the summary never asks about it (WO-22). */
private data class Finished(val id: Long, val update: TemplateUpdate?) : Route
/** A template before a workout from it, only ever pushed over the tabs. */
private data class TemplatePreview(val id: Long) : Route
/** The template editor, over the tabs or a preview. Its draft lives here, so the picker or a workout over it does not lose it. */
private data class EditTemplate(val editor: TemplateEditor) : Route
/** The library as a picker for the template in [editor], always over its [EditTemplate]. */
private data class PickForTemplate(val editor: TemplateEditor) : Route
private sealed interface Screen
private data class Stub(val tab: Tab, val depth: Int) : Screen
private data object Library : Screen
private data object ArchivedTemplates : Screen
private data class ExerciseDetail(val id: Long) : Screen
private data object History : Screen
private data class SessionDetail(val id: Long) : Screen
/** The edit of a past workout, always over its [SessionDetail]. */
private data class EditSession(val id: Long) : Screen
private data object Export : Screen

/** The workout rises from the bottom and sinks back to the bar it minimises to, the way Music's player does (Q19). */
private fun rise(reduceMotion: Boolean): Map<String, Any> {
    val spec = Motion.settle(IntOffset.VisibilityThreshold)
    val enter = if (reduceMotion) fadeIn(Motion.fade()) else slideInVertically(spec) { it }
    val exit = if (reduceMotion) fadeOut(Motion.fade()) else slideOutVertically(spec) { it }
    return NavDisplay.transitionSpec { enter togetherWith ExitTransition.KeepUntilTransitionsFinished } +
        NavDisplay.popTransitionSpec { EnterTransition.None togetherWith exit } +
        NavDisplay.predictivePopTransitionSpec { EnterTransition.None togetherWith exit }
}

/** MO-finish: the summary pushes in from the right over the workout, and fades in under Reduce Motion. */
private fun pushIn(reduceMotion: Boolean): Map<String, Any> {
    val enter = if (reduceMotion) fadeIn(Motion.fade()) else slideInHorizontally(Motion.calm(IntOffset.VisibilityThreshold)) { it }
    return NavDisplay.transitionSpec { enter togetherWith ExitTransition.KeepUntilTransitionsFinished }
}

/** The edit is its detail with the rows open to change, so the two cross-fade in place. */
private fun crossFade(): Map<String, Any> =
    NavDisplay.transitionSpec { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) } +
        NavDisplay.popTransitionSpec { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }

// removeAt, not removeLast: on Android below 15 removeLast binds to a Java method that does not exist.
internal fun <T> MutableList<T>.pop() {
    if (size > 1) removeAt(lastIndex)
}

// shortcut: back stacks are plain lists, so Android loses them when it recreates the activity (rotation,
// a language change) or kills the process; switch to rememberNavBackStack with serializable keys when a
// feature has state worth restoring. Known cases: leftOpen and started are plain remember too, so after a recreation a
// workout the user had minimised reads as left open; rememberSaveable fixes that, but a restore after process death must
// still show it as left open. And an edit's unsaved changes are lost with its screen, as prepare() drops the copy (ADR 0012).
// So is a half-filled exercise form, and there also when a tap on the rest's notification or its Live Activity opens the workout.
// So is a template's draft in the editor, but not by that tap: the workout opens over it.
/** The app over [graph]. [opening] asks for the open workout, from wherever the app is; [onOpened] answers, also when none is open. */
@Composable
fun App(graph: AppGraph, opening: Boolean = false, onOpened: () -> Unit = {}) = CompositionLocalProvider(LocalAppGraph provides graph) {
    LaunchedEffect(graph) { graph.prepare() }
    LifecycleStartEffect(graph) {
        graph.resting.visible = true
        onStopOrDispose { graph.resting.visible = false }
    }
    StriveTheme {
        val root = remember { mutableStateListOf<Route>(Tabs) }
        // Held here, not in TabsScreen, which leaves the composition while a session is open.
        val stacks = remember { Tab.entries.associateWith { mutableStateListOf<Screen>(Stub(it, 1)) } }
        var selected by remember { mutableStateOf(Tab.Home) }
        // Whether a template's editor is on screen, also while it slides away.
        var editing by remember { mutableStateOf(false) }
        val sessions = graph.sessions
        // A workout already open as the app starts was left open by the app being killed (R5), or by a restore or undo reopening the
        // log (#95): its id, until it is opened once.
        var leftOpen by remember { mutableStateOf<Long?>(null) }
        // Whether the first read of the open workout has come in, or a workout was shown before it did.
        var started by remember { mutableStateOf(false) }
        // A workout left open, by ⌄, by the app being killed or by a restore or undo reopening the log, is offered in the bar above
        // the tabs. The first read sets leftOpen in the same step as open, so the bar never shows a frame of the open state before the
        // left-open one.
        val open by remember {
            sessions.open().onEach {
                if (!started) {
                    started = true
                    leftOpen = it?.id
                }
            }
        }.collectAsState(null)
        // Pushed once, however many taps reach it (the bar, Continue, Start). A tap on the notification or the Live Activity can come
        // while the workout's own picker or swap covers it: they close, so the workout never lies in the stack twice. An edit's picker
        // or swap stays, under the workout.
        fun showWorkout() {
            // The workout that was open when the app was killed, or when a restore or undo reopened the log, comes back with every
            // logged set, and says so once (WO-17-killed → WO-02-s16).
            if (leftOpen != null && leftOpen == open?.id) graph.toasts.show(WorkoutToast.Restored)
            started = true
            leftOpen = null
            if (ActiveWorkout in root) while (root.last() != ActiveWorkout) root.pop() else root += ActiveWorkout
        }
        // Before the first read an open workout looks like none.
        LaunchedEffect(opening, started) {
            if (opening && started) {
                if (open != null) showWorkout()
                onOpened()
            }
        }
        val scope = rememberCoroutineScope()
        val name = stringResource(Res.string.workout)
        // Two workouts cannot run at once (Q46): Start continues the open one. Under the lock, so two quick taps start one workout
        // and push it once.
        val starting = remember { Mutex() }
        fun startWorkout() {
            scope.launch {
                starting.withLock {
                    if (sessions.open().first() == null) sessions.start(name, now())
                    showWorkout()
                }
            }
        }
        // The workout that is already open and stops it, else null. A second tap while the first one's workout rises finds the tabs
        // covered and does nothing; it would call that workout already open.
        suspend fun startAgain(id: Long): Workout? = starting.withLock {
            if (root.last() != Tabs) return@withLock null
            sessions.open().first()?.let { return@withLock it }
            graph.toasts.settle()
            if (sessions.again(id, now()) != null) showWorkout()
            null
        }
        // The same for the template [id], [from] its preview or, under Start, the tabs. Without a workout open, start gives null only for a
        // template that is gone: then a preview closes, and nothing opens.
        suspend fun startTemplate(id: Long, from: Route): Workout? = starting.withLock {
            if (root.last() != from) return@withLock null
            sessions.open().first()?.let { return@withLock it }
            graph.toasts.settle()
            val note = graph.templates.byId(id).first()?.note.orEmpty()
            val workout = graph.templates.start(id, now())
            // Not when X closed the preview meanwhile. The tabs, the last route, stay.
            if (root.last() == from) root.pop()
            if (workout != null) {
                showWorkout()
                if (note.isNotBlank()) graph.toasts.show(WorkoutToast.TemplateNote(note))
            }
            null
        }
        // Plan's root, past whatever lies over the tabs: Plan would not show behind it.
        fun showPlan() {
            while (root.last() != Tabs) root.pop()
            val plan = stacks.getValue(Tab.Plan)
            while (plan.size > 1) plan.pop()
            selected = Tab.Plan
        }
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val reduceMotion = StriveTheme.reduceMotion
        NavDisplay(
            backStack = root,
            onBack = { root.pop() },
            entryProvider = { route ->
                when (route) {
                    Tabs -> NavEntry(route) {
                        TabsScreen(scope, stacks, selected, open, leftOpen = leftOpen != null && leftOpen == open?.id, onSelect = { selected = it },
                            onStartWorkout = ::startWorkout, onStartRun = { root += Session(Res.string.start_run) },
                            onStartTemplate = { id -> scope.launch { if (startTemplate(id, Tabs) != null) showWorkout() } }, onRestore = ::showWorkout,
                            // From an edit, pushed once as from the open workout below.
                            onAddExercises = { id -> if (root.last() == Tabs) root += PickExercises(id) },
                            onSwap = { e -> if (root.last() == Tabs) root += SwapExercise(e.id, e.exerciseId) }, onAgain = ::startAgain,
                            onTemplate = { id -> if (root.last() == Tabs) root += TemplatePreview(id) },
                            // Not while one leaves: a double tap's second tap on Done lands on Plan's + under it. The tabs' own transition cannot
                            // tell, as they come back without an animation and theirs is over at once.
                            onEditTemplate = { id -> if (root.last() == Tabs && !editing) root += EditTemplate(TemplateEditor(id)) })
                    }
                    is Session -> NavEntry(route) {
                        Page { Placeholder(stringResource(route.title), Modifier.safeContentPadding(), close = { root.pop() }) }
                    }
                    ActiveWorkout -> NavEntry(route, metadata = rise(reduceMotion)) {
                        // The workout draws its own background, so what lies behind it shows as it is dragged down (P9).
                        Page(Color.Transparent) {
                            WorkoutScreen(
                                onMinimise = { root.pop() },
                                // Pushed once, however fast the taps come: a second picker would stay open under the first (#92).
                                onAddExercises = { id -> if (root.last() == ActiveWorkout) root += PickExercises(id) },
                                onSwap = { e -> if (root.last() == ActiveWorkout) root += SwapExercise(e.id, e.exerciseId) },
                                // While the finish was written, a picker or swap can have opened over the workout: it closes, as its pick would go
                                // into a finished workout. Minimised meanwhile, or finished by a double tap's first, the workout is not in the
                                // stack, and nothing opens. An update to the template that is open in the editor under the workout is not asked
                                // about: the draft's Done would write over it.
                                onFinished = { id, update ->
                                    if (ActiveWorkout in root) {
                                        while (root.last() != ActiveWorkout) root.pop()
                                        root[root.lastIndex] = Finished(id, update?.takeUnless { u ->
                                            root.any { it is EditTemplate && it.editor.id == u.templateId }
                                        })
                                    }
                                },
                            )
                        }
                    }
                    is PickExercises -> NavEntry(route, metadata = rise(reduceMotion)) {
                        Page {
                            fun add(ids: List<Long>, superset: Boolean) {
                                // Closed before the write, so a second tap finds the picker gone: it would add twice and close the workout too (#92).
                                if (root.last() != route) return
                                root.pop()
                                // Picked exercises come with last time's sets, so each first set logs in one tap (P14).
                                scope.launch { sessions.add(route.sessionId, ids, superset, lastTime = true) }
                            }
                            LibraryScreen(safe, null, onOpen = {}, onBack = { if (root.last() == route) root.pop() },
                                pick = { add(it, false) }, onSuperset = { add(it, true) })
                        }
                    }
                    is SwapExercise -> NavEntry(route, metadata = rise(reduceMotion)) {
                        Page {
                            fun swap(exerciseId: Long) {
                                if (root.last() != route) return
                                root.pop()
                                scope.launch {
                                    val swapped = sessions.swap(route.sessionExerciseId, exerciseId)
                                    if (swapped) graph.exercises.byId(exerciseId).first()?.let { graph.toasts.show(WorkoutToast.Swapped(it.name)) }
                                    else graph.toasts.show(WorkoutToast.SwapRefused)
                                }
                            }
                            LibraryScreen(safe, null, onOpen = {}, onBack = { if (root.last() == route) root.pop() }, swapFor = route.exerciseId,
                                pick = { swap(it.single()) })
                        }
                    }
                    is TemplatePreview -> NavEntry(route, metadata = rise(reduceMotion)) {
                        Page {
                            fun close() { if (root.last() == route) root.pop() }
                            TemplateScreen(route.id, safe, saves = scope, onClose = ::close,
                                onEdit = { if (root.last() == route) root += EditTemplate(TemplateEditor(route.id)) },
                                onStart = { startTemplate(route.id, route) }, onOpenWorkout = { close(); showWorkout() })
                        }
                    }
                    is EditTemplate -> NavEntry(route, metadata = rise(reduceMotion)) {
                        Page {
                            val editor = route.editor
                            DisposableEffect(Unit) {
                                editing = true
                                onDispose { editing = false }
                            }
                            // Closed before the write, so a second tap finds the editor gone: it would make the template twice.
                            fun done() {
                                if (root.last() != route) return
                                val draft = editor.draft
                                val name = draft.name.trim()
                                val note = draft.note.trim()
                                val changed = editor.changed
                                // Nothing is left to discard, so back does not ask while the editor slides away.
                                editor.original = draft
                                if (editor.id == null) {
                                    showPlan()
                                    scope.launch {
                                        graph.templates.create(name, note, draft.plans)
                                        graph.toasts.show(WorkoutToast.TemplateCreated(name))
                                    }
                                } else {
                                    root.pop()
                                    // Only a real change: a superset parted and joined again reads as one in the store, and would silence the
                                    // question after the open workout.
                                    if (changed) scope.launch { graph.templates.edit(editor.id, name, note, draft.plans) }
                                }
                            }
                            TemplateEditorScreen(editor, safe, saves = scope,
                                onAddExercises = { if (root.last() == route) root += PickForTemplate(editor) },
                                onDone = ::done, onClose = { if (root.last() == route) root.pop() },
                                // With the preview it was opened from.
                                onDeleted = {
                                    if (root.last() == route) {
                                        root.pop()
                                        if (root.last() is TemplatePreview) root.pop()
                                    }
                                })
                        }
                    }
                    is PickForTemplate -> NavEntry(route, metadata = rise(reduceMotion)) {
                        Page {
                            // Closed after the read, in one step with the draft's change: Done, reached in between, would save without the picks. A
                            // second tap finds the picker gone.
                            fun add(ids: List<Long>, superset: Boolean) {
                                scope.launch {
                                    val library = graph.exercises.library().first().associateBy { it.id }
                                    if (root.last() != route) return@launch
                                    root.pop()
                                    route.editor.draft = route.editor.draft.add(ids.mapNotNull(library::get), superset)
                                }
                            }
                            LibraryScreen(safe, null, onOpen = {}, onBack = { if (root.last() == route) root.pop() },
                                pick = { add(it, false) }, onSuperset = { add(it, true) })
                        }
                    }
                    is Finished -> NavEntry(route, metadata = pushIn(reduceMotion)) {
                        // The calm spring overshoots by a tenth: the page reaches that far past its right edge, so the workout never shows there.
                        val background = MaterialTheme.colorScheme.background
                        Box(Modifier.drawBehind { drawRect(background, size = size.copy(width = size.width * 1.1f)) }) {
                            Page {
                                // Closed once, however fast the taps come: under it can lie an edit's picker, or a template's preview or editor.
                                fun close() { if (root.last() == route) root.pop() }
                                SummaryScreen(route.id, safe, after = true, parent = null, saves = scope, update = route.update, onClose = ::close, onSaved = {
                                    // Not when Done closed it meanwhile.
                                    if (root.last() == route) {
                                        // Plan would take the draft of a template under it along.
                                        if (root.any { it is EditTemplate }) root.pop() else showPlan()
                                        graph.toasts.show(WorkoutToast.TemplateSaved)
                                    }
                                })
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun TabsScreen(
    /** The app's, for the writes that must reach their pop though the tab is switched or the tabs covered meanwhile. */
    scope: CoroutineScope,
    stacks: Map<Tab, SnapshotStateList<Screen>>,
    selected: Tab,
    open: Workout?,
    leftOpen: Boolean,
    onSelect: (Tab) -> Unit,
    onStartWorkout: () -> Unit,
    onStartRun: () -> Unit,
    onStartTemplate: (Long) -> Unit,
    onRestore: () -> Unit,
    onAddExercises: (Long) -> Unit,
    onSwap: (SessionExercise) -> Unit,
    onAgain: suspend (Long) -> Workout?,
    onTemplate: (Long) -> Unit,
    /** Opens the editor, with null on a new template. */
    onEditTemplate: (Long?) -> Unit,
) {
    val graph = LocalAppGraph.current
    val sessions = graph.sessions
    // Open, Start shows its bubbles over the screen, or the templates while picking one.
    var startOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    // Null until the first read, when Start does not know yet that there are none.
    val templates by remember { graph.templates.all().map { it.forStart() } }.collectAsState(null)
    val noTemplates = templates?.isEmpty() == true
    // An edit's dock covers the screen's foot, where the bottom stack would lie over it.
    var dockOpen by remember { mutableStateOf(false) }
    val tabState = rememberSaveableStateHolder()
    val haze = rememberHazeState()
    val density = LocalDensity.current
    val gap by rememberUpdatedState(barBottom(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
    var stackHeight by remember { mutableStateOf(0.dp) }
    var tabBarHeight by remember { mutableStateOf(0.dp) }
    // The shell's one clock, ticking only while a workout is open; a second one kept UI tests from going idle.
    val now = if (open != null) rememberNow() else 0L
    val rest by LocalAppGraph.current.resting.running.collectAsState()
    // An exercise waiting on Undo is left out of the bar's count too.
    val hidden by LocalAppGraph.current.toasts.hidden.collectAsState()

    Box(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalGlassSource provides haze) {
        val stack: SnapshotStateList<Screen> = stacks.getValue(selected)
        // A fresh display per tab, so switching tabs swaps stacks instead of animating as a push; the holder
        // keeps each tab's saved screen state (scroll, drafts) while its display is gone.
        key(selected) {
            tabState.SaveableStateProvider(selected.name) {
                NavDisplay(
                    backStack = stack,
                    modifier = Modifier.fillMaxSize().hazeSource(haze),
                    onBack = { stack.pop() },
                    entryProvider = { screen ->
                        NavEntry(screen, metadata = if (screen is EditSession) crossFade() else emptyMap()) { Page {
                            // Screens run on under the floating bottom stack; each pads its own content clear of it. Read here and not outside: an
                            // entry keeps the values it captured first, and the stack is measured after that (#44's toast lay behind the tab bar).
                            val padding = PaddingValues(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding(), bottom = stackHeight + gap)
                            when (screen) {
                                Stub(Tab.Food, 1) -> FoodScreen(padding)
                                // The library and the archived templates are pushed once, however fast the taps come.
                                Stub(Tab.Plan, 1) -> PlanScreen(padding, saves = scope, onTemplate, onEditTemplate, onStartWorkout = onStartWorkout,
                                    onLibrary = { if (stack.last() == screen) stack += Library },
                                    onArchived = { if (stack.last() == screen) stack += ArchivedTemplates })
                                ArchivedTemplates -> ArchivedScreen(padding, stringResource(Res.string.tab_plan), saves = scope, onBack = { stack.pop() })
                                is Stub -> {
                                    val title = stringResource(screen.tab.title)
                                    fun named(depth: Int) = if (depth == 1) title else "$title $depth"
                                    Placeholder(
                                        named(screen.depth),
                                        Modifier.padding(padding),
                                        back = if (screen.depth > 1) named(screen.depth - 1) else null,
                                        onBack = { stack.pop() },
                                        next = { stack += Stub(screen.tab, screen.depth + 1) },
                                        activities = if (screen.tab == Tab.You && screen.depth == 1) ({ stack += History }) else null,
                                        // Pushed once, however fast the taps come.
                                        export = if (screen.tab == Tab.You && screen.depth == 1 && LocalFiles.current != null)
                                            ({ if (stack.last() == screen) stack += Export }) else null,
                                        backup = if (screen.tab == Tab.You && screen.depth == 1) LocalBackup.current else null,
                                    )
                                }
                                // Pushed once, however fast the taps come: a second page would stay, empty, after its exercise is deleted.
                                Library -> LibraryScreen(padding, stringResource(Res.string.tab_plan),
                                    onOpen = { if (stack.last() == screen) stack += ExerciseDetail(it) }, onBack = { stack.pop() })
                                is ExerciseDetail -> ExerciseScreen(screen.id, padding, stringResource(Res.string.library), onBack = { stack.pop() },
                                    onDeleted = { if (stack.last() == screen) stack.pop() })
                                History -> HistoryScreen(padding, stringResource(Res.string.tab_you), onOpen = { stack += SessionDetail(it) }, onBack = { stack.pop() }, onStart = onStartWorkout)
                                // Never null here: the button that leads here needs it too.
                                Export -> LocalFiles.current?.let { files -> ExportScreen(padding, stringResource(Res.string.tab_you), files, onBack = { stack.pop() }) }
                                is SessionDetail -> SummaryScreen(screen.id, padding, after = false, parent = stringResource(Res.string.all_activities), saves = scope,
                                    onClose = { stack.pop() },
                                    // Pushed once the copy is there, and only over this detail: a second tap, or one after back, pushes nothing.
                                    onEdit = {
                                        scope.launch {
                                            if (stack.last() != screen) return@launch
                                            sessions.edit(screen.id)
                                            if (stack.last() == screen) stack += EditSession(screen.id)
                                        }
                                    })
                                // Each way out checks that the edit is still on top, so a double tap leaves once.
                                is EditSession -> EditScreen(screen.id, padding, scope, onAddExercises, onSwap, onDock = { dockOpen = it },
                                    onClose = { if (stack.last() == screen) stack.pop() },
                                    onDeleted = { if (stack.last() == screen) { stack.pop(); stack.pop() } },
                                    onAgain = onAgain, onOpenWorkout = onRestore)
                            }
                        } }
                    },
                )
            }
        }
        // Back goes from the templates to the bubbles, and then closes Start, before it reaches the tab's stack or an edit's own back;
        // added as Start opens, so it is asked first. A chosen tab closes Start, or the edit on that tab would add its back after this one.
        if (startOpen) NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true,
            onBackCompleted = { if (picking) picking = false else startOpen = false })
        val create = stringResource(Res.string.create_template)
        fun onCreate() { startOpen = false; onEditTemplate(null) }
        val choices = startChoices(open != null, templates = !noTemplates)
        // Beside Create the labels break after their first word (SH-03-first).
        val creating = StartChoice.Create in choices
        fun String.broken() = replaceFirst(' ', '\n')
        val items = choices.map { choice ->
            when (choice) {
                StartChoice.Continue -> {
                    val w = open!!
                    val time = clock((now - w.startedAt) / 1_000)
                    BubbleItem(StriveIcons.Lift, stringResource(Res.string.bubble_continue), stringResource(Res.string.name_time, w.name, time), filled = true,
                        description = stringResource(Res.string.continue_workout, w.name, time)) { startOpen = false; onRestore() }
                }
                StartChoice.Create -> BubbleItem(StriveIcons.Pencil, create.broken(), filled = true, description = create, onClick = ::onCreate)
                StartChoice.Empty -> {
                    val whole = stringResource(Res.string.bubble_empty_desc)
                    val label = if (creating) whole.broken() else stringResource(Res.string.bubble_empty)
                    BubbleItem(StriveIcons.Plus, label, description = whole) { startOpen = false; onStartWorkout() }
                }
                StartChoice.Template -> {
                    val from = stringResource(Res.string.bubble_from_template)
                    BubbleItem(StriveIcons.Copy, if (creating) from.broken() else from, description = from) { picking = true }
                }
                StartChoice.Run -> BubbleItem(StriveIcons.Run, stringResource(Res.string.start_run)) { startOpen = false; onStartRun() }
            }
        }
        val never = stringResource(Res.string.never_done)
        val back = BubbleItem(StriveIcons.ChevL, stringResource(Res.string.back)) { picking = false }
        val grid = listOf(back) + if (noTemplates) listOf(BubbleItem(StriveIcons.Pencil, create, onClick = ::onCreate)) else templates.orEmpty().map { t ->
            val done = t.lastDone?.let { shortDay(local(it)) }
            val description = if (done != null) stringResource(Res.string.last_done_desc, t.name, done) else stringResource(Res.string.name_time, t.name, never)
            BubbleItem(StriveIcons.Lift, t.name, done ?: never, description = description) { startOpen = false; onStartTemplate(t.id) }
        }
        // Under the bottom stack, as the board's panel (z 4) is under the tab bar (z 5); the arc rises over the workout bar.
        StartBubbles(startOpen, items, startAbove = gap + tabBarHeight / 2, lift = if (open != null) stackHeight - tabBarHeight else 0.dp,
            closeLabel = stringResource(Res.string.close_start), onDismiss = { startOpen = false }, grid = grid, picking = picking)
        // Gone, not only unseen, under a dock, or it would take the dock's taps. The height it had keeps the screens' padding still.
        if (!dockOpen) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = gap)
                .onSizeChanged { stackHeight = with(density) { it.height.toDp() } },
            verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8),
        ) {
            open?.let { w ->
                val back = stringResource(Res.string.back_to_workout)
                val r = rest
                when (barState(leftOpen, r != null)) {
                    BarState.LeftOpen -> WorkoutMiniBar(stringResource(Res.string.bar_left_open, w.name, clock((now - w.startedAt) / 1_000)),
                        stringResource(Res.string.tap_to_continue), back, onRestore)
                    BarState.Resting -> WorkoutMiniBar(w.name, progress(w.without(hidden), now), back, onRestore,
                        rest = RestRing(r!!.left(now), r.seconds, tone = restLook(r, now, null, StriveTheme.reduceMotion).tone))
                    BarState.Open -> WorkoutMiniBar(w.name, progress(w.without(hidden), now), back, onRestore)
                }
            }
            @Composable
            fun item(tab: Tab, icon: ImageVector) = TabItem(icon, stringResource(tab.title), tab == selected) { startOpen = false; onSelect(tab) }
            TabBar(
                before = listOf(item(Tab.Home, StriveIcons.Home), item(Tab.Food, StriveIcons.Food)),
                after = listOf(item(Tab.Plan, StriveIcons.Plan), item(Tab.You, StriveIcons.You)),
                startLabel = stringResource(if (startOpen) Res.string.close_start else Res.string.tab_start),
                startOpen = startOpen,
                onStart = {
                    // As Start opens, not as it closes, or the grid would turn back into bubbles on its way out.
                    if (!startOpen) picking = false
                    startOpen = !startOpen
                },
                modifier = Modifier.onSizeChanged { tabBarHeight = with(density) { it.height.toDp() } },
            )
        }
    } }
}

// Opaque by default, so the screen sliding in covers the one it leaves instead of showing both at once. A screen that draws its own
// background, as the workout does, may pass Color.Transparent.
@Composable
private fun Page(background: Color = MaterialTheme.colorScheme.background, content: @Composable () -> Unit) {
    // A back swipe that starts mid-push seeks a transition whose start state never settled, and the screens jump.
    // Like UIKit, swallow back until the slide ends; this handler, added after NavDisplay's, is asked first.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = LocalNavAnimatedContentScope.current.transition.isRunning,
        onBackCompleted = {},
    )
    Box(Modifier.fillMaxSize().background(background)) { content() }
}

@Composable
private fun Placeholder(
    title: String,
    modifier: Modifier = Modifier,
    back: String? = null,
    onBack: () -> Unit = {},
    close: (() -> Unit)? = null,
    next: (() -> Unit)? = null,
    activities: (() -> Unit)? = null,
    export: (() -> Unit)? = null,
    backup: BackupActions? = null,
) {
    Column(
        // Scrolls when the rows do not fit: on its side, or with large text.
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(StriveTheme.spacing.s16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s16, Alignment.CenterVertically),
    ) {
        back?.let { BackLabel(it, onBack) }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        next?.let { Button(it) { Text(stringResource(Res.string.next_screen)) } }
        activities?.let { Button(it) { Text(stringResource(Res.string.all_activities)) } }
        export?.let { Button(it) { Text(stringResource(Res.string.export)) } }
        backup?.let {
            Button(it.backUp) { Text(stringResource(Res.string.backup_make)) }
            Button(it.restore) { Text(stringResource(Res.string.backup_restore)) }
            it.undo?.let { undo -> Button(undo) { Text(stringResource(Res.string.backup_undo)) } }
        }
        close?.let { TextButton(it) { Text(stringResource(Res.string.close)) } }
    }
}

package se.carlsmeister.strive.plan

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.LocalAppGraph
import se.carlsmeister.strive.data.Template
import se.carlsmeister.strive.data.defaultUnit
import se.carlsmeister.strive.library.muscleNames
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.settle
import se.carlsmeister.strive.ui.ActionSheet
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.InputField
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MorePill
import se.carlsmeister.strive.ui.NavBar
import se.carlsmeister.strive.ui.NavText
import se.carlsmeister.strive.ui.Overlay
import se.carlsmeister.strive.ui.SheetAction
import se.carlsmeister.strive.ui.TextPrompt
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.workout.AddButton
import se.carlsmeister.strive.workout.Field
import se.carlsmeister.strive.workout.REST_KEY
import se.carlsmeister.strive.workout.StartCard
import se.carlsmeister.strive.workout.SupersetLabel
import se.carlsmeister.strive.workout.ToastOverlay
import se.carlsmeister.strive.workout.WorkoutToast
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.defaultRest
import se.carlsmeister.strive.workout.edge
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_minutes
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.delete_template
import strive.shared.generated.resources.discard_changes
import strive.shared.generated.resources.discard_new_template
import strive.shared.generated.resources.discard_template
import strive.shared.generated.resources.done
import strive.shared.generated.resources.edit_template
import strive.shared.generated.resources.exercise_count
import strive.shared.generated.resources.keep_editing
import strive.shared.generated.resources.new_template
import strive.shared.generated.resources.rename
import strive.shared.generated.resources.set_count
import strive.shared.generated.resources.superset_rest
import strive.shared.generated.resources.template_empty
import strive.shared.generated.resources.template_empty_body
import strive.shared.generated.resources.template_name
import strive.shared.generated.resources.template_name_options
import strive.shared.generated.resources.template_needs
import strive.shared.generated.resources.template_note

/** What an open editor holds: [id] is the template it changes, null for a new one. Kept by the route, so the picker over it does not lose it. */
internal class TemplateEditor(val id: Long?) {
    var draft by mutableStateOf(TemplateDraft())
    /** The draft as it opened; null until an edited template is read. */
    var original by mutableStateOf(if (id == null) TemplateDraft() else null)
    val changed: Boolean get() = original?.let(draft::differsFrom) ?: false
}

/**
 * A template made or changed by hand (PL-05), its values typed on the range keypad (PL-06). Nothing is stored here but a deletion, which runs
 * in [saves] and calls [onDeleted]; [onDone] saves the draft, and [onClose] leaves without it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TemplateEditorScreen(editor: TemplateEditor, padding: PaddingValues, saves: CoroutineScope, onAddExercises: () -> Unit,
                                  onDone: () -> Unit, onClose: () -> Unit, onDeleted: () -> Unit) {
    val graph = LocalAppGraph.current
    val id = editor.id
    LaunchedEffect(editor) {
        if (id == null || editor.original != null) return@LaunchedEffect
        val read = graph.templates.byId(id).first()?.draft() ?: return@LaunchedEffect onClose()
        editor.draft = read
        editor.original = read
    }
    val rest by remember { graph.settings.get(REST_KEY).map(::defaultRest) }.collectAsState(null)
    val unit by remember { graph.settings.defaultUnit() }.collectAsState(null)
    val draft = editor.draft
    val ids = draft.plans.map { it.exerciseId }.distinct()
    val last by remember(ids) { graph.sessions.lastSets(ids) }.collectAsState(null)
    val toast by graph.toasts.shown.collectAsState()

    var typing by remember { mutableStateOf<Typing?>(null) }
    var filled by remember { mutableStateOf<Filled?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var keypad by remember { mutableStateOf(0.dp) }
    val swedish = Locale.current.language == "sv"
    val focus = LocalFocusManager.current
    val space = StriveTheme.spacing
    val density = LocalDensity.current
    val reduceMotion = StriveTheme.reduceMotion
    val scroll = rememberScrollState()
    val haze = rememberHazeState()
    val scope = rememberCoroutineScope()
    val reorder = remember(editor) {
        with(density) { Reorder(editor, scroll, scope, space.s16.roundToPx(), edge = 80.dp.toPx()) { typing = null; focus.clearFocus() } }
    }
    SideEffect { reorder.still = reduceMotion }
    // A block let go but not settled is still moved when the editor leaves.
    DisposableEffect(reorder) { onDispose { reorder.finish() } }

    // Every change but a key's closes the keypad: it can remove or move the set the keypad types into.
    fun edit(to: TemplateDraft.() -> TemplateDraft) {
        reorder.finish()
        typing = null
        filled = null
        editor.draft = editor.draft.to()
    }
    fun open(key: Long, set: Int, aim: Aim) {
        focus.clearFocus()
        val s = editor.draft.exercises.first { it.key == key }.exercise.plan.sets[set]
        val default = rest ?: return
        typing = Typing(key, set, aim, s.field(aim, default, swedish), default.takeIf { s.rest == null })
    }
    fun type(to: Aim.(Field) -> Field) {
        val t = typing ?: return
        val field = t.aim.to(t.field)
        typing = t.copy(field = field)
        editor.draft = editor.draft.sets(t.key) { it.typed(t.set, t.aim, field, t.unsetRest) }
    }
    fun fill() {
        val t = typing ?: return
        val e = editor.draft.exercises.first { it.key == t.key }.exercise
        edit { sets(t.key) { it.sameForTheRest(t.set, aims(e.type)) } }
        filled = Filled(t.key, t.set)
        e.plan.sets[t.set].aimsText(e.type, swedish)?.let { graph.toasts.show(WorkoutToast.Copied(e.plan.sets.lastIndex - t.set, it)) }
    }
    fun leave() {
        reorder.finish()
        if (editor.changed) leaving = true else onClose()
    }

    // Added after the navigation's own handlers, so it is asked first.
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true,
        onBackCompleted = { if (typing != null) typing = null else leave() })

    val intoView = if (reduceMotion) AtOnce else LocalBringIntoViewSpec.current
    Box(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalGlassSource provides haze, LocalBringIntoViewSpec provides intoView) {
        // Its own background inside the source, as on the open workout, or the keypad's glass would show the page sharp.
        Column(Modifier.fillMaxSize().hazeSource(haze).background(MaterialTheme.colorScheme.background).padding(top = padding.calculateTopPadding())) {
            NavBar(stringResource(if (id == null) Res.string.new_template else Res.string.edit_template), cancel = stringResource(Res.string.cancel),
                onBack = ::leave, glassed = scroll.canScrollBackward) {
                NavText(stringResource(Res.string.done), { reorder.finish(); onDone() }, bold = true, dim = !draft.ready)
            }
            // The page waits for all it draws, so nothing flashes.
            val defaultRest = rest
            val defaultUnit = unit
            val previous = last
            if (editor.original == null || defaultRest == null || defaultUnit == null || previous == null) return@Column
            val foot = if (typing == null) 0.dp else keypad
            // Shrinks with the dock, or a page near its end would jump. Opening takes [foot] at once: the scroll to the open cell needs the room.
            val leavingFoot = animateDpAsState(foot, if (typing == null && !reduceMotion) Motion.settle(Dp.VisibilityThreshold) else snap())
            Column(
                Modifier.fillMaxSize().onPlaced { reorder.page = it }
                    .pointerInput(Unit) { detectTapGestures { typing = null; focus.clearFocus() } }.verticalScroll(scroll)
                    .padding(start = space.s16, top = space.s8, end = space.s16)
                    // A bottom padding read in layout, so its frames do not recompose the page.
                    .layout { page, constraints ->
                        val bottom = maxOf(padding.calculateBottomPadding() + space.s24, foot, leavingFoot.value).roundToPx()
                        val placeable = page.measure(constraints.offset(vertical = -bottom))
                        layout(placeable.width, placeable.height + bottom) { placeable.place(0, 0) }
                    },
                Arrangement.spacedBy(space.s16),
            ) {
                val minutes = stringResource(Res.string.about_minutes, estimatedMinutes(draft.plans, defaultRest))
                if (id == null) NameField(draft, { typing = null }) { edit { copy(name = it) } } else Head(draft, minutes, ::edit)
                for ((i, block) in draft.blocks.withIndex()) key(block.first().key) {
                    val superset = block.size > 1
                    ReorderBlock(reorder, block.first().key, i) {
                        if (superset) SupersetLabel(stringResource(Res.string.superset_rest, clock(roundRest(block.map { it.exercise }, defaultRest).toLong())),
                            Modifier.padding(top = space.s16))
                        Column(Modifier.edge(superset)) {
                            for (e in block) key(e.key) {
                                EditorExercise(e, draft, defaultRest, defaultUnit, previous[e.exercise.plan.exerciseId], typing, foot, filled,
                                    reorder, onOpen = { set, aim -> open(e.key, set, aim) }, onEdit = ::edit)
                            }
                        }
                    }
                }
                Foot(draft, minutes, onAdd = { typing = null; onAddExercises() }, onDelete = if (id == null) null else ({ typing = null; deleting = true }))
            }
        }

        Overlay(
            typing != null, Modifier.align(Alignment.BottomCenter).onSizeChanged { keypad = with(density) { it.height.toDp() } },
            enter = if (reduceMotion) fadeIn(Motion.fade()) else slideInVertically(Motion.settle(IntOffset.VisibilityThreshold)) { it },
            exit = if (reduceMotion) fadeOut(Motion.fade()) else slideOutVertically(Motion.settle(IntOffset.VisibilityThreshold)) { it },
        ) {
            // Keeps showing the set it closed on while it slides away, unless that is gone.
            val shown = remember { mutableStateOf(typing) }
            typing?.let { shown.value = it }
            val t = shown.value ?: return@Overlay
            val e = draft.exercises.firstOrNull { it.key == t.key }?.exercise?.takeIf { t.set in it.plan.sets.indices } ?: return@Overlay
            RangeDock(e, t, unit ?: return@Overlay, haze, ::type, ::fill, onOpen = { set, aim -> open(t.key, set, aim) }, onClose = { typing = null })
        }
        ToastOverlay(toast.takeIf { it is WorkoutToast.Copied || it is WorkoutToast.TemplateSaved }, bottom = 40.dp, graph.toasts::undo)

        // In the screen's glass source, so the sheet and the alert blur the page behind them.
        if (leaving) ActionSheet(
            if (draft.name.isBlank()) stringResource(Res.string.discard_new_template) else stringResource(Res.string.discard_template, draft.name),
            listOf(SheetAction(stringResource(Res.string.discard_changes), destructive = true) { leaving = false; onClose() }),
            stringResource(Res.string.keep_editing), onDismiss = { leaving = false },
        )
        val original = editor.original
        if (deleting && id != null && original != null) DeleteTemplate(
            Template(id, original.name, original.note, archived = false, original.exercises.map { it.exercise }, lastDone = null), saves,
            onClose = { deleting = false }, onDeleted,
        )
    } }
}

/** Reduce Motion's scroll to the open cell: a jump. */
// shortcut: Compose 1.12.1 calls this spec deprecated but still reads it, and has no other way; when a bump drops it, scroll by hand.
@OptIn(ExperimentalFoundationApi::class)
private val AtOnce = object : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float> = snap()
}

/** A new template's name, which takes the caret as the editor opens with nothing in it. */
@Composable
private fun NameField(draft: TemplateDraft, onFocus: () -> Unit, onName: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    InputField(draft.name, onName, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { if (it.isFocused) onFocus() },
        stringResource(Res.string.template_name), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    LaunchedEffect(Unit) { if (draft == TemplateDraft()) focus.requestFocus() }
}

/** `.whead`: an edited template's name with its ⋯, its note, and what it trains in how long. */
@Composable
private fun Head(draft: TemplateDraft, minutes: String, onEdit: (TemplateDraft.() -> TemplateDraft) -> Unit) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = space.s4), Arrangement.spacedBy(space.s4)) {
        Row(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalAlignment = Alignment.CenterVertically) {
            Text(draft.name, Modifier.weight(1f, fill = false).semantics { heading() }, style = type.headlineMedium.css(), fontWeight = FontWeight.Bold)
            Box {
                MorePill(stringResource(Res.string.template_name_options), { menu = true })
                GlassMenu(menu, { menu = false }) {
                    MenuRow(stringResource(Res.string.rename), { menu = false; naming = true }, icon = StriveIcons.Pencil)
                    MenuRow(stringResource(Res.string.template_note), { menu = false; noting = true }, icon = StriveIcons.Note)
                }
            }
        }
        if (draft.note.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(StriveIcons.Note, contentDescription = null, Modifier.size(14.dp), tint = grey)
            Text(draft.note, color = grey, style = type.bodySmall.css())
        }
        if (draft.exercises.isNotEmpty()) Text(
            "${muscleNames(draft.exercises.map { it.exercise.muscle }.distinct())} · $minutes", color = grey, style = type.bodyMedium.css(),
        )
    }
    if (naming) TextPrompt(stringResource(Res.string.rename), draft.name, onSave = { name ->
        naming = false
        if (name.isNotEmpty()) onEdit { copy(name = name) }
    }, onDismiss = { naming = false })
    if (noting) TextPrompt(stringResource(Res.string.template_note), draft.note, onSave = { note ->
        noting = false
        onEdit { copy(note = note) }
    }, onDismiss = { noting = false }, singleLine = false)
}

/** Add exercises, on a card of its own while there are none, what the template comes to, what Done still needs, and [onDelete] on an edit. */
@Composable
private fun Foot(draft: TemplateDraft, minutes: String, onAdd: () -> Unit, onDelete: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val space = StriveTheme.spacing
    val empty = draft.exercises.isEmpty()
    val caption = @Composable { text: String ->
        Text(text, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.labelMedium.css(), textAlign = TextAlign.Center)
    }
    if (empty) StartCard(StriveIcons.Lift, stringResource(Res.string.template_empty), stringResource(Res.string.template_empty_body),
        stringResource(Res.string.add_exercises), onAdd)
    Column(Modifier.padding(top = if (empty) 0.dp else space.s8), Arrangement.spacedBy(space.s8)) {
        if (!empty) {
            AddButton(stringResource(Res.string.add_exercises), 50.dp, MaterialTheme.shapes.large, onClick = onAdd)
            val sets = draft.plans.sumOf { it.sets.size }
            val count = draft.exercises.size
            caption("${pluralStringResource(Res.plurals.exercise_count, count, count)} · ${pluralStringResource(Res.plurals.set_count, sets, sets)} · $minutes")
        }
        if (!draft.ready) caption(stringResource(Res.string.template_needs))
        // Material keeps 48 dp round a button, which would set the text 2 lower than the board's 44 row.
        val touch = StriveTheme.sizes.touch
        if (onDelete != null) CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides touch) {
            TextButton(onDelete, Modifier.fillMaxWidth().heightIn(min = touch)) {
                Text(stringResource(Res.string.delete_template), color = MaterialTheme.colorScheme.error, style = type.titleMedium.css())
            }
        }
    }
}

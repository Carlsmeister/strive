package se.carlsmeister.strive.flows

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.InternalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runInternalSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.App
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.LocalFiles
import se.carlsmeister.strive.boards.clearLeftOverLanguage
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.data.stop
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.theme.LocalTextScale
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.add_count
import strive.shared.generated.resources.add_exercises
import strive.shared.generated.resources.all_activities
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.exercise_library
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.options_for
import strive.shared.generated.resources.save
import strive.shared.generated.resources.start_template
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import strive.shared.generated.resources.tab_you
import kotlin.time.Clock

// What the flows through the library, the picker and the exercise form (#60) and through templates (#44) share.

internal const val Bench = "Bench Press BB"

/**
 * The app with an empty log, once the library is seeded, on a screen of [size] whose lowest [keyboard] px the keyboard covers, with the
 * phone's text size at [fontScale]. What it shares goes to [files]; without them it has no Export and no Share. [back] sends the system's back,
 * and [opening] set to true is a tap on the rest's notification. What [seed] writes is there before the app's first read.
 */
@OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)
internal fun flow(size: Size = Size(1284f, 2778f), fontScale: Float = 1f, keyboard: Int = 0, files: FileExchange? = null,
                  back: DirectNavigationEventInput? = null, opening: MutableState<Boolean> = mutableStateOf(false),
                  seed: suspend (AppGraph) -> Unit = {}, block: suspend ComposeUiTest.(AppGraph) -> Unit) {
    check(wallClock === Clock.System) { "a test left the clock pinned" }
    clearLeftOverLanguage()
    val graph = AppGraph(memoryDriver())
    try {
        // The public runSkikoComposeUiTest takes no insets.
        val insets = object : PlatformWindowInsets {
            override val ime = PlatformInsets(bottom = keyboard)
        }
        runInternalSkikoComposeUiTest(size.width.toInt(), size.height.toInt(), Density(3f), windowInsets = insets) {
            seed(graph)
            setContent {
                if (back != null) {
                    val dispatcher = LocalNavigationEventDispatcherOwner.current!!.navigationEventDispatcher
                    DisposableEffect(dispatcher) {
                        dispatcher.addInput(back)
                        onDispose { dispatcher.removeInput(back) }
                    }
                }
                CompositionLocalProvider(LocalTextScale provides fontScale, LocalFiles provides files) {
                    App(graph, opening.value, onOpened = { opening.value = false })
                }
            }
            waitFor { graph.library().isNotEmpty() }
            block(graph)
        }
    } finally {
        runBlocking { graph.stop() }
    }
}

/** The app in English on 9 November, the sample data's day, with an empty log. */
@OptIn(ExperimentalTestApi::class)
internal fun on9November(files: FileExchange? = null, block: suspend ComposeUiTest.(AppGraph) -> Unit) = inEnglish {
    flow(files = files) { graph ->
        try {
            wallClock = object : Clock {
                override fun now() = SampleData.now
            }
            block(graph)
        } finally {
            wallClock = Clock.System
        }
    }
}

/** The app in English on Carl's sample data; [block] also gets the id of today's Push A, which is open. */
@OptIn(ExperimentalTestApi::class)
internal fun sample(files: FileExchange? = null, block: suspend ComposeUiTest.(AppGraph, Long) -> Unit) =
    on9November(files) { graph -> block(graph, SampleData.load(graph)) }

/** Push A's card on Plan, and not the bar of the workout of the same name. */
internal val PushACard = hasText("Push A") and hasText("Chest · shoulders · triceps") and hasClickAction()

/** Push A's preview, from its card. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openPreview() {
    tap(Res.string.tab_plan)
    tap(PushACard)
    see(button(getString(Res.string.start_template)))
}

/** Opens [template]'s ⋯, on its card, its preview or the archived list. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openOptions(template: String) = tap(hasContentDescription(getString(Res.string.options_for, template)))

/** From the editor on a new template: names it and adds [exercises] from the picker. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.buildTemplate(name: String, vararg exercises: String) {
    search(name)
    tap(Res.string.add_exercises)
    // The name's field first leaves with the editor.
    waitFor { !shows(hasSetTextAction() and hasText(name)) }
    for (exercise in exercises) {
        search(exercise)
        tap(button(exercise))
    }
    tap(button(getString(Res.string.add_count, exercises.size)))
    see(hasContentDescription(getString(Res.string.options_for, exercises.last())))
}

/** Waits until [id] is the open workout, and proves that it is the only one: without it none is. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.onlyOpen(graph: AppGraph, id: Long) {
    fun open() = runBlocking { graph.sessions.open().first()?.id }
    waitFor { open() == id }
    runBlocking { graph.sessions.discard(id) }
    waitFor { open() == null }
}

internal fun AppGraph.library(): List<Exercise> = runBlocking { exercises.library().first() }

internal fun AppGraph.named(name: String) = library().filter { it.name.equals(name, ignoreCase = true) }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.shows(what: SemanticsMatcher) = onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.waitFor(condition: () -> Boolean) = waitUntil(timeoutMillis = 10_000, condition = condition)

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.see(what: SemanticsMatcher) = waitFor { shows(what) }

/** Taps the last node that matches: what is drawn last lies on top. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.tap(what: SemanticsMatcher) {
    see(what)
    onAllNodes(what).onLast().performClick()
    waitForIdle()
}

// Not a text field that holds the same words, such as the search field after a search.
internal fun button(text: String) = hasText(text) and hasClickAction() and !hasSetTextAction()

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tap(text: StringResource) = tap(button(getString(text)))

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tapIcon(label: StringResource) = tap(hasContentDescription(getString(label)))

internal suspend fun inMenu(option: StringResource) = button(getString(option)) and hasAnyAncestor(hasTestTag("glass-menu"))

/** Picks [option] in the open menu and waits for the menu to go. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.pick(option: StringResource) {
    tap(inMenu(option))
    waitFor { !shows(hasTestTag("glass-menu")) }
}

/** Types into the search field on screen, once it is the only text field. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.search(query: String) {
    waitFor { onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
    onNode(hasSetTextAction()).performTextReplacement(query)
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openLibrary() {
    tap(Res.string.tab_plan)
    tap(Res.string.exercise_library)
    see(button(Bench))
}

/** From the exercise's page, or its sheet over a workout, to its form. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openEdit() {
    tapIcon(Res.string.exercise_options)
    tap(inMenu(Res.string.edit))
    see(hasText(getString(Res.string.save)))
}

/** Taps a row that may lie below the form's fold. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.tapBelow(text: StringResource) {
    val row = button(getString(text))
    see(row)
    onNode(row).performScrollTo()
    tap(row)
}

@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.startWorkout() {
    tapIcon(Res.string.tab_start)
    tapIcon(Res.string.bubble_empty_desc)
    see(hasText(getString(Res.string.finish)))
}

/** Logs every set of the open workout, which is on screen in English and has one working set, and finishes it. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.logAndFinish(graph: AppGraph) {
    for (set in graph.sessions.open().first()!!.exercises.flatMap { it.sets }) graph.sessions.saveSet(set.copy(weight = 80.0, reps = 8, rir = 2, done = true))
    see(hasText("1 of 1 sets", substring = true))
    tap(Res.string.finish)
}

/** The edit of the sample's Push A that took [length], 2 November's unless told otherwise, scrolled to its end. */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.openPushAsEdit(length: String = "58 min") {
    tap(Res.string.tab_you)
    tap(Res.string.all_activities)
    tap(hasText(length, substring = true) and hasClickAction())
    tap(Res.string.edit)
    see(hasScrollToKeyAction())
    toTheEditsEnd()
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.toTheEditsEnd() {
    onNode(hasScrollToKeyAction()).performScrollToKey("end")
    waitForIdle()
}

package se.carlsmeister.strive.flows

import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runInternalSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.App
import se.carlsmeister.strive.boards.clearLeftOverLanguage
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.data.stop
import se.carlsmeister.strive.theme.LocalTextScale
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.bubble_empty_desc
import strive.shared.generated.resources.edit
import strive.shared.generated.resources.exercise_library
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.finish
import strive.shared.generated.resources.save
import strive.shared.generated.resources.tab_plan
import strive.shared.generated.resources.tab_start
import kotlin.time.Clock

// What the flows through the library, the picker and the exercise form share (#60).

internal const val Bench = "Bench Press BB"

/**
 * The app with an empty log, once the library is seeded, on a screen of [size] whose lowest [keyboard] px the keyboard covers, with the
 * phone's text size at [fontScale].
 */
@OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)
internal fun flow(size: Size = Size(1284f, 2778f), fontScale: Float = 1f, keyboard: Int = 0, block: suspend ComposeUiTest.(AppGraph) -> Unit) {
    check(wallClock === Clock.System) { "a test left the clock pinned" }
    clearLeftOverLanguage()
    val graph = AppGraph(memoryDriver())
    try {
        // The public runSkikoComposeUiTest takes no insets.
        val insets = object : PlatformWindowInsets {
            override val ime = PlatformInsets(bottom = keyboard)
        }
        runInternalSkikoComposeUiTest(size.width.toInt(), size.height.toInt(), Density(3f), windowInsets = insets) {
            setContent { CompositionLocalProvider(LocalTextScale provides fontScale) { App(graph) } }
            waitFor { graph.library().isNotEmpty() }
            block(graph)
        }
    } finally {
        runBlocking { graph.stop() }
    }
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

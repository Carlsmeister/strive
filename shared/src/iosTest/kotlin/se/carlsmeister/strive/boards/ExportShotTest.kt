package se.carlsmeister.strive.boards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.LocalFiles
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.export.ExportFile
import se.carlsmeister.strive.export.ExportPage
import se.carlsmeister.strive.export.ExportPeriod
import se.carlsmeister.strive.export.LastExport
import se.carlsmeister.strive.export.putLastExport
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.flows.clickLabel
import se.carlsmeister.strive.theme.LocalReduceMotionSetting
import se.carlsmeister.strive.theme.StriveTheme
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.back_to_workout
import strive.shared.generated.resources.export
import strive.shared.generated.resources.tab_you
import kotlin.test.Test

/** Export's boards (#70, part 1), shot from Carl's sample data into [BOARD_SHOTS]. EL-13-share is the system's sheet, EL-13-custom part 2. */
@OptIn(ExperimentalTestApi::class)
class ExportShotTest {
    /** The eight finished workouts of weeks 45 and 44, all after the last export. */
    @Test
    fun el13InDarkAndDarkHc() = exportBoard("EL-13", waitFor = "about", lastExport = at(10, 10, 12)) { SampleData.history(it) }

    /** Last Monday's Push A alone, exported an hour after it ended. */
    @Test
    fun el13NothingInDarkAndDarkHc() = exportBoard("EL-13-nothing", waitFor = "Nothing to export since 2 Nov", lastExport = at(11, 2, 19))

    /** The page alone, since the app is only in this state for a moment. Reduce Motion stops the spinner. */
    @Test
    fun el13ExportingInDarkAndDarkHc() = boardShots("EL-13-exporting", DarkModes, waitFor = "Exporting…") {
        val made = Workout(1, "Push A", at(10, 26, 17), at(10, 26, 18), note = "", rpe = null, exercises = emptyList())
        CompositionLocalProvider(LocalReduceMotionSetting provides true) {
            StriveTheme { // reads the setting as it is composed, and boardShots has composed one outside
                Box(Modifier.padding(top = 54.dp)) {
                    ExportPage(
                        PaddingValues(), "You", onBack = {}, ExportPeriod.SinceLast, onPeriod = {}, last = LastExport(at(10, 10, 12), at(10, 10, 12)),
                        first = made.startedAt, count = 8, file = ExportFile("strive-2026-11-09.json", listOf(made), ByteArray(21_000)),
                        exporting = true, failed = false, onShare = {},
                    )
                }
            }
        }
    }
}

/** [day] [month] 2026 at [hour]:00 in the sample's zone, in epoch milliseconds. */
private fun at(month: Int, day: Int, hour: Int) = LocalDateTime(2026, month, day, hour, 0).toInstant(SampleData.zone).toEpochMilliseconds()

private object NoFiles : FileExchange {
    override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = error("nothing is shared here")
    override fun pick() = error("nothing is picked here")
}

/** Export from You after [fill] and an export at [lastExport], with today's workout discarded: the boards have no bar over the tab bar. */
@OptIn(ExperimentalTestApi::class)
private fun exportBoard(id: String, waitFor: String, lastExport: Long, fill: suspend (AppGraph) -> Unit = {}) =
    boardShots(id, DarkModes, waitFor, arrange = { graph ->
        fill(graph)
        graph.settings.putLastExport(LastExport(lastExport, lastExport))
        graph.sessions.discard(today(graph).id)
        val bar = clickLabel(getString(Res.string.back_to_workout))
        waitUntil("the workout's bar to go", 10_000) { onAllNodes(bar).fetchSemanticsNodes().isEmpty() }
        tap(Res.string.tab_you)
        tap(Res.string.export)
    }) { CompositionLocalProvider(LocalFiles provides NoFiles) { ShellBoard() } }

/** Taps the one [button] on screen, once it is there. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.tap(button: StringResource) {
    val label = getString(button)
    val node = hasText(label) and hasClickAction()
    waitUntil("'$label' to tap", 10_000) { onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    onNode(node).performClick()
    waitForIdle()
}

package se.carlsmeister.strive.flows

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.App
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.boards.clearLeftOverLanguage
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.shut
import se.carlsmeister.strive.data.stop
import se.carlsmeister.strive.data.testFiles
import se.carlsmeister.strive.data.wipeAll
import se.carlsmeister.strive.export.exportName
import se.carlsmeister.strive.export.lastExport
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.backup_make
import strive.shared.generated.resources.export
import strive.shared.generated.resources.export_busy
import strive.shared.generated.resources.export_failed
import strive.shared.generated.resources.export_nothing_since
import strive.shared.generated.resources.export_period
import strive.shared.generated.resources.export_share
import strive.shared.generated.resources.export_share_count
import strive.shared.generated.resources.segment_all
import strive.shared.generated.resources.tab_you
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/** Exporting finished workouts from the You tab (#70), over a real database file and a fake share sheet. */
@OptIn(ExperimentalTestApi::class)
class ExportFlowTest {
    private val shares = mutableListOf<Pair<String, ByteArray>>()

    @BeforeTest
    fun clean() = wipeAll()

    @AfterTest
    fun release() = wipeAll()

    /** The app over a log with the finished workout "Push A" and the open one "Pull A". Each share is recorded, then goes to [onShare]. */
    private fun flow(onShare: ((() -> Unit)?) -> Unit = {}, block: suspend ComposeUiTest.(AppHost) -> Unit) {
        check(wallClock === Clock.System) { "a test left the clock pinned" }
        clearLeftOverLanguage()
        val host = AppHost(testFiles())
        try {
            val sessions = host.graph!!.sessions
            runBlocking {
                sessions.finish(sessions.start("Push A", now() - 7_200_000), Finish.WithoutThem, now() - 3_600_000)
                sessions.start("Pull A", now())
            }
            val files = object : FileExchange {
                override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) {
                    shares += name to bytes
                    onShare(onShared)
                }
                override fun shareText(text: String) = error("no text is shared here")
                override fun pick() = error("nothing is picked here")
            }
            runSkikoComposeUiTest(Size(1284f, 2778f), Density(3f)) {
                setContent { App(host, files) }
                block(host)
            }
        } finally {
            runBlocking {
                host.graph?.stop()
                host.shut()
            }
        }
    }

    private fun ComposeUiTest.shows(what: SemanticsMatcher) = onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.waitFor(condition: () -> Boolean) = waitUntil(timeoutMillis = 10_000, condition = condition)

    private suspend fun button(text: StringResource) = hasText(getString(text)) and hasClickAction()

    /** Enabled, which it is only once the file is written. */
    private suspend fun shareOne() = hasText(getPluralString(Res.plurals.export_share_count, 1, 1)) and hasClickAction() and isEnabled()

    private fun ComposeUiTest.tap(button: SemanticsMatcher) {
        waitFor { shows(button) }
        onNode(button).performClick()
    }

    private suspend fun ComposeUiTest.openExport() {
        tap(button(Res.string.tab_you))
        tap(button(Res.string.export))
    }

    @Test
    fun aSharedExportLeavesNothingToExport() = flow(onShare = { onShared -> onShared!!() }) {
        openExport()
        tap(shareOne())
        val empty = button(Res.string.export_share)
        waitFor { shows(empty) }
        onNode(empty).assertIsNotEnabled()
        assertTrue(shows(hasText(getString(Res.string.export_nothing_since, ""), substring = true)))
        tap(button(Res.string.segment_all))
        val again = shareOne()
        waitFor { shows(again) }
    }

    @Test
    fun aCancelledShareKeepsTheWorkouts() = flow { host ->
        openExport()
        val share = shareOne()
        waitFor { shows(share) }
        // Joined below is only what the share started. `Resting`'s collectors are children too and never end, so they start first.
        host.graph!!.resting.resume()
        val scope = host.graph!!.scope.coroutineContext.job
        val before = scope.children.toSet()
        tap(share)
        waitFor { shares.isNotEmpty() }
        (scope.children.toSet() - before).forEach { it.join() }
        assertEquals(1, shares.size)
        assertNull(host.graph!!.settings.lastExport().first())
        waitFor { shows(share) }
    }

    @Test
    fun aFailedShareSaysSoAndKeepsTheWorkouts() = flow(onShare = { error("no share sheet") }) {
        openExport()
        val share = shareOne()
        tap(share)
        val failed = hasText(getString(Res.string.export_failed))
        waitFor { shows(failed) }
        waitFor { shows(share) }
    }

    @Test
    fun shareSaysExportingAndThenHandsOverOneFile() = flow {
        openExport()
        val share = shareOne()
        waitFor { shows(share) }
        mainClock.autoAdvance = false
        onNode(share).performTouchInput { click(); click() }
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertTrue(shows(hasText(getString(Res.string.export_busy))))
        assertTrue(shares.isEmpty())
        mainClock.autoAdvance = true
        waitFor { shares.isNotEmpty() }
        waitFor { shows(share) }
        val (name, bytes) = shares.single()
        assertEquals(exportName(now(), TimeZone.currentSystemDefault()), name)
        val workout = Json.parseToJsonElement(bytes.decodeToString()).jsonObject["workouts"]!!.jsonArray.single()
        assertEquals("Push A", workout.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun twoTapsOnExportOpenOneScreen() = flow {
        tap(button(Res.string.tab_you))
        val export = button(Res.string.export)
        waitFor { shows(export) }
        waitForIdle()
        mainClock.autoAdvance = false
        onNode(export).performTouchInput { click(); click() }
        mainClock.autoAdvance = true
        val period = hasText(getString(Res.string.export_period))
        waitFor { shows(period) }
        onNode(hasTestTag("back")).performClick()
        // Only You's own page has it, and for a moment both pages show.
        val you = button(Res.string.backup_make)
        waitFor { shows(you) }
        waitFor { !shows(period) }
    }
}

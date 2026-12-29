package se.carlsmeister.strive.flows

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.App
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.boards.clearLeftOverLanguage
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.bytes
import se.carlsmeister.strive.data.shut
import se.carlsmeister.strive.data.stop
import se.carlsmeister.strive.data.testFiles
import se.carlsmeister.strive.data.wipeAll
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.backup_question
import strive.shared.generated.resources.backup_replace
import strive.shared.generated.resources.backup_restore
import strive.shared.generated.resources.backup_restored
import strive.shared.generated.resources.backup_undo
import strive.shared.generated.resources.backup_undo_confirm
import strive.shared.generated.resources.backup_undo_question
import strive.shared.generated.resources.backup_undone
import strive.shared.generated.resources.cancel
import strive.shared.generated.resources.tab_you
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Clock

/** Restoring and undoing from the You tab (#95), over real database files. */
@OptIn(ExperimentalTestApi::class)
class RestoreFlowTest {
    @BeforeTest
    fun clean() = wipeAll()

    @AfterTest
    fun release() = wipeAll()

    /** The app with an empty log, on whose picker the user picks a backup that holds the open workout "Push A". */
    private fun flow(block: suspend ComposeUiTest.(AppHost) -> Unit) {
        check(wallClock === Clock.System) { "a test left the clock pinned" }
        clearLeftOverLanguage()
        val host = AppHost(testFiles())
        try {
            val sessions = host.graph!!.sessions
            val backup = runBlocking {
                val id = sessions.start("Push A", now())
                host.bytes().also { sessions.discard(id) }
            }
            val files = object : FileExchange {
                override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = error("nothing is shared here")
                override fun shareText(text: String) = error("no text is shared here")
                override fun pick() = runBlocking { host.pick(backup) }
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

    private suspend fun ComposeUiTest.see(text: StringResource) {
        val shown = hasText(getString(text))
        waitFor { shows(shown) }
    }

    private suspend fun ComposeUiTest.tap(text: StringResource) {
        val button = hasText(getString(text)) and hasClickAction()
        waitFor { shows(button) }
        onNode(button).performClick()
    }

    private suspend fun ComposeUiTest.askToRestore() {
        tap(Res.string.tab_you)
        tap(Res.string.backup_restore)
        see(Res.string.backup_question)
    }

    private suspend fun ComposeUiTest.restore() {
        askToRestore()
        tap(Res.string.backup_replace)
        val restored = hasText(getString(Res.string.backup_restored))
        // Remembered once seen: the toast's 4 seconds run on the test clock, a frame a check, and may pass before the log is read from disk.
        var said = false
        waitFor {
            said = said || shows(restored)
            said && shows(PushA)
        }
    }

    @Test
    fun aRestoredBackupReplacesWhatIsOnScreen() = flow { host ->
        val old = host.graph
        waitForIdle()
        assertFalse(shows(PushA))
        tap(Res.string.tab_you)
        see(Res.string.backup_restore)
        assertFalse(shows(hasText(getString(Res.string.backup_undo))))
        restore()
        assertNotSame(old, host.graph)
    }

    @Test
    fun aRestoreIsUndoneFromYou() = flow { host ->
        restore()
        tap(Res.string.tab_you)
        tap(Res.string.backup_undo)
        see(Res.string.backup_undo_question)
        tap(Res.string.backup_undo_confirm)
        see(Res.string.backup_undone)
        // The bar comes only after a read, so its absence alone proves nothing.
        assertNull(host.graph!!.sessions.open().first())
        waitForIdle()
        assertFalse(shows(PushA))
        tap(Res.string.tab_you)
        see(Res.string.backup_undo)
    }

    @Test
    fun cancelLeavesTheAppAsItWas() = flow { host ->
        val old = host.graph
        askToRestore()
        tap(Res.string.cancel)
        val question = hasText(getString(Res.string.backup_question))
        waitFor { !shows(question) }
        assertSame(old, host.graph)
    }
}

private val PushA = hasText("Push A", substring = true)

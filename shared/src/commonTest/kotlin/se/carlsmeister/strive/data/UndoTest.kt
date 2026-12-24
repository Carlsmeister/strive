package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.wallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Leaves the log "now" in the app and "earlier" kept. */
private suspend fun both() {
    val host = AppHost(testFiles())
    host.restore(logOf("earlier"))
    host.restore(logOf("now"))
    host.shut()
}

/** [testFiles] whose first write, or rename when [renames], is done and then holds its caller while the test starts a second one. */
private class SlowFiles(private val renames: Boolean, private val files: DatabaseFiles = testFiles()) : DatabaseFiles by files {
    val reached = CompletableDeferred<Unit>()
    var writes = 0
    private fun hold() {
        if (!reached.complete(Unit)) return
        val until = TimeSource.Monotonic.markNow() + 300.milliseconds
        while (until.hasNotPassedNow()) { /* holds the first caller */ }
    }
    override fun write(name: String, bytes: ByteArray) { files.write(name, bytes); writes++; if (!renames) hold() }
    override fun rename(from: String, to: String) { files.rename(from, to); if (renames) hold() }
}

private class Killed : Error()

/** The files of an app that is killed before its file operation number [at]: from there on nothing more happens on disk. */
private class KilledFiles(private val at: Int, private val files: DatabaseFiles = testFiles()) : DatabaseFiles by files {
    private var count = 0
    private fun step() { if (++count >= at) throw Killed() }
    override fun open(name: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver { step(); return files.open(name, schema) }
    override fun write(name: String, bytes: ByteArray) { step(); files.write(name, bytes) }
    override fun rename(from: String, to: String) { step(); files.rename(from, to) }
    override fun delete(name: String) { step(); files.delete(name) }
}

/**
 * Kills [act] before each of its file operations in turn, "now" in the app and "earlier" kept, and hands [then] the app as it starts
 * again, and whether it was killed.
 */
private suspend fun killedAtEveryStep(act: suspend AppHost.() -> Unit, then: suspend AppHost.(killed: Boolean) -> Unit) {
    var at = 0
    do {
        wipeAll()
        both()
        at++
        var host: AppHost? = null
        val killed = try { host = AppHost(KilledFiles(at)); host.act(); false } catch (e: Killed) { true }
        host?.shut()
        AppHost(testFiles()).let { it.then(killed); it.shut() }
    } while (killed)
}

class UndoTest {
    @BeforeTest
    fun clean() = wipeAll()

    @AfterTest
    fun release() {
        wallClock = Clock.System
        wipeAll()
    }

    @Test
    fun anUndoneRestoreBringsEverythingBackAlsoAfterAReopen() = runTest {
        for (reopen in listOf(false, true)) {
            wipeAll()
            var host = AppHost(testFiles())
            host.fill()
            val before = host.all()
            host.restore(logOf("new"))
            assertNotEquals(before, host.all())
            if (reopen) {
                host.shut()
                host = AppHost(testFiles())
            }
            assertTrue(host.kept)
            host.undone()
            assertEquals(before, host.all())
            assertEquals(Notice.Undone, host.notice)
            assertNull(testFiles().read(STAGED))
            host.shut()
        }
    }

    @Test
    fun aSecondUndoBringsTheRestoredLogBack() = runTest {
        both()
        val host = AppHost(testFiles())
        host.undone()
        assertEquals("earlier", host.log())
        assertTrue(host.kept)
        host.undone()
        assertEquals("now", host.log())
        assertTrue(host.kept)
        host.shut()
    }

    @Test
    fun onlyTheLatestReplacedLogIsKept() = runTest {
        both()
        val host = AppHost(testFiles())
        host.restore(logOf("new"))
        host.undone()
        assertEquals("now", host.log())
        host.undone()
        assertEquals("new", host.log())
        host.shut()
    }

    @Test
    fun noUndoIsOfferedBeforeARestore() = runTest {
        val first = AppHost(testFiles())
        SampleData.load(first.graph!!)
        assertFalse(first.kept)
        first.pick("not a database".encodeToByteArray())
        assertFalse(first.kept)
        first.pick(logOf("new"))
        assertEquals(Question.Restore, first.asking)
        first.cancel()
        assertFalse(first.kept)
        first.shut()

        val host = AppHost(testFiles())
        assertFalse(host.kept)
        host.undo()
        assertNull(host.asking)
        assertEquals(Notice.UndoFailed, host.notice)
        host.restore(logOf("new"))
        assertTrue(host.kept)
        host.shut()
    }

    @Test
    fun aRefusedFileLeavesTheKeptLogAlone() = runTest {
        both()
        val host = AppHost(testFiles())
        host.pick("not a database".encodeToByteArray())
        assertEquals("now", host.log())
        assertTrue(host.kept)
        host.undone()
        assertEquals("earlier", host.log())
        host.shut()
    }

    @Test
    fun aKeptLogThatCannotBeOpenedChangesNothing() = runTest {
        both()
        val broken = logOf("earlier").let { it.copyOf(it.size / 2) }
        testFiles().write(KEPT, broken)
        val host = AppHost(testFiles())
        host.undo()
        assertNull(host.asking)
        assertEquals(Notice.UndoFailed, host.notice)
        assertEquals("now", host.log())
        assertContentEquals(broken, testFiles().read(KEPT))
        host.shut()
    }

    @Test
    fun aKeptLogFromAnOlderStriveIsMigrated() = runTest {
        both()
        testFiles().write(KEPT, olderLog())
        val host = AppHost(testFiles())
        host.undone()
        assertEquals(listOf("Old"), host.graph!!.sessions.history().first().map { it.name })
        host.undone()
        assertEquals("now", host.log())
        host.shut()
    }

    @Test
    fun whatComesWhileTheQuestionIsUpIsIgnored() = runTest {
        both()
        val host = AppHost(testFiles())
        host.undo()
        host.undo()
        host.pick(logOf("new"))
        host.pick(null)
        assertEquals(Question.Undo, host.asking)
        assertNull(host.notice)
        host.confirm()
        host.swap()
        assertEquals("earlier", host.log())
        host.shut()
    }

    @Test
    fun aSwapThatFailsKeepsBothLogs() = runTest {
        for (at in 1..2) {
            wipeAll()
            both()
            val files = testFiles()
            var renames = 0
            val host = AppHost(object : DatabaseFiles by files {
                override fun rename(from: String, to: String) = if (++renames == at) error("disk") else files.rename(from, to)
            })
            host.restore(logOf("new"))
            assertEquals("now", host.log())
            assertEquals(Notice.RestoreFailed, host.notice)
            assertNull(files.read(STAGED))
            host.undone()
            assertEquals("earlier", host.log())
            host.shut()
        }
    }

    @Test
    fun twoUndosAtOnceStageOneCopy() = runTest {
        both()
        val files = SlowFiles(renames = false)
        val host = AppHost(files)
        val apart = CoroutineScope(Dispatchers.Default)
        val first = apart.launch { host.undo() }
        files.reached.await()
        joinAll(first, apart.launch { host.undo() })
        assertEquals(1, files.writes)
        assertEquals(Question.Undo, host.asking)
        host.confirm()
        host.swap()
        assertEquals("earlier", host.log())
        host.shut()
    }

    @Test
    fun twoSwapsAtOnceSwapOnce() = runTest {
        both()
        val files = SlowFiles(renames = true)
        val host = AppHost(files)
        host.pick(logOf("new"))
        host.confirm()
        val apart = CoroutineScope(Dispatchers.Default)
        val first = apart.launch { host.swap() }
        files.reached.await()
        joinAll(first, apart.launch { host.swap() })
        assertEquals("new", host.log())
        assertEquals(Notice.Restored, host.notice)
        host.undone()
        assertEquals("now", host.log())
        host.shut()
    }

    @Test
    fun aWriteTheGraphHasStartedIsMadeBeforeTheSwap() = runTest {
        val new = logOf("new")
        val host = AppHost(testFiles())
        val graph = host.graph!!
        // As a removal caught between its start and its write.
        graph.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally {
                withContext(NonCancellable) {
                    delay(300)
                    graph.settings.put("log", "now")
                }
            }
        }
        host.restore(new)
        assertEquals(Notice.Restored, host.notice)
        assertEquals("new", host.log())
        host.undone()
        assertEquals("now", host.log())
        host.shut()
    }

    @Test
    fun aRestoreKilledAtAnyStepLosesNoLog() = runTest {
        val new = logOf("new")
        val met = mutableSetOf<String?>()
        killedAtEveryStep({ restore(new) }) { killed ->
            val log = log()
            if (killed) met += log
            undone()
            assertEquals(mapOf("new" to "now", "now" to "earlier")[log], log(), "undone from $log")
        }
        assertEquals(setOf<String?>("now", "new"), met)
    }

    @Test
    fun anUndoKilledAtAnyStepLosesNoLog() = runTest {
        val met = mutableSetOf<String?>()
        killedAtEveryStep({ undone() }) { killed ->
            val log = log()
            if (killed) met += log
            undone()
            assertEquals(mapOf("earlier" to "now", "now" to "earlier")[log], log(), "undone from $log")
        }
        assertEquals(setOf<String?>("now", "earlier"), met)
    }

    @Test
    fun aFirstRestoreKilledAfterTheTakeoverOffersUndo() = runTest {
        val new = logOf("new")
        val files = testFiles()
        val host = AppHost(object : DatabaseFiles by files {
            override fun rename(from: String, to: String) = if (to == KEPT) throw Killed() else files.rename(from, to)
        })
        host.graph!!.settings.put("log", "now")
        assertFailsWith<Killed> { host.restore(new) }

        val next = AppHost(testFiles())
        assertEquals("new", next.log())
        assertTrue(next.kept)
        next.undone()
        assertEquals("now", next.log())
        next.shut()
    }
}

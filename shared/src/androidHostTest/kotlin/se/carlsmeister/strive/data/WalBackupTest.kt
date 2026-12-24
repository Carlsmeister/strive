package se.carlsmeister.strive.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.wallClock
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/** The backup and the swap beside a write-ahead log, which only the JVM tests can hold open from outside the app's driver. */
class WalBackupTest {
    private val copy = "copy.db"

    @BeforeTest
    fun clean() {
        wipeAll()
        testFiles().wipe(copy)
    }

    @AfterTest
    fun release() {
        wallClock = Clock.System
        clean()
    }

    /** A second connection held open: closing the last one would empty the write-ahead log into the file by itself. */
    private inline fun held(block: (Connection) -> Unit) = DriverManager.getConnection("jdbc:sqlite:${file(DATABASE).path}").use { c ->
        c.createStatement().use { it.execute("PRAGMA journal_mode=WAL") }
        block(c)
    }

    private fun Connection.countSettings() = createStatement().use { s -> s.executeQuery("SELECT count(*) FROM setting").use { it.next() } }

    @Test
    fun aSetOnlyInTheWriteAheadLogIsInTheBackup() = runTest {
        val host = AppHost(testFiles())
        val graph = host.graph!!
        SampleData.load(graph)
        val set = graph.sessions.open().first()!!.exercises.flatMap { it.sets }.first { !it.done }
        var bytes: ByteArray? = null
        held { connection ->
            connection.countSettings()
            graph.sessions.saveSet(set.copy(done = true))
            assertTrue(file("$DATABASE-wal").length() > 0)
            host.backup { bytes = it }
        }
        assertNull(host.notice)
        graph.close()

        testFiles().write(copy, bytes!!)
        val restored = AppGraph(testFiles().open(copy, StriveDatabase.Schema))
        assertTrue(restored.sessions.open().first()!!.exercises.flatMap { it.sets }.first { it.id == set.id }.done)
        restored.close()
    }

    @Test
    fun aCheckpointThatCannotFinishMakesNoBackup() = runTest {
        val host = AppHost(testFiles())
        val graph = host.graph!!
        var shared = false
        held { connection ->
            connection.autoCommit = false
            connection.countSettings() // its transaction stays open, on a snapshot from before the write
            graph.settings.put("a", "b")
            host.backup { shared = true }
        }
        assertFalse(shared)
        assertEquals(Notice.BackupFailed, host.notice)

        host.backup { shared = true }
        assertTrue(shared)
        assertNull(host.notice)
        graph.close()
    }

    @Test
    fun aCheckpointThatCannotFinishStopsTheSwap() = runTest {
        val new = logOf("new")
        val host = AppHost(testFiles())
        held { connection ->
            connection.autoCommit = false
            connection.countSettings() // its transaction stays open, on a snapshot from before the write
            host.graph!!.settings.put("log", "now")
            host.restore(new)
            assertEquals(Notice.RestoreFailed, host.notice)
            assertEquals("now", host.log())
        }
        assertEquals("now", host.log())
        host.shut()
    }
}

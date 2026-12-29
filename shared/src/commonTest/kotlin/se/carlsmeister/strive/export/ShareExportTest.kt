package se.carlsmeister.strive.export

import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.workout.wallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ShareExportTest {
    private val graph = AppGraph(memoryDriver())
    private val settings = graph.settings

    /** The first workout to start is the last to end, so the latest end is not the last workout's. */
    private val file = ExportFile("strive-2026-11-09.json", listOf(workout(1, 1_000, 4_000), workout(2, 3_000, 3_500)), byteArrayOf(1, 2, 3))

    @BeforeTest
    fun theClockStartsReleased() = check(wallClock === Clock.System) { "a test left the clock pinned" }

    @AfterTest
    fun release() {
        wallClock = Clock.System
        graph.close()
    }

    private fun workout(id: Long, start: Long, end: Long) = Workout(id, "Workout $id", start, end, note = "", rpe = null, exercises = emptyList())

    private fun files(onShare: (String, ByteArray, (() -> Unit)?) -> Unit) = object : FileExchange {
        override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = onShare(name, bytes, onShared)
        override fun shareText(text: String) = error("no text is shared here")
        override fun pick() = error("nothing is picked here")
    }

    /** Shares [file] and waits for what that started. Only that: a lazy job of `Resting`'s is a child too, and joining it never ends. */
    private suspend fun shareAndSettle(files: FileExchange): Boolean {
        val scope = graph.scope.coroutineContext.job
        val before = scope.children.toSet()
        val started = graph.share(file, files)
        (scope.children.toSet() - before).forEach { it.join() }
        return started
    }

    @Test
    fun aFailedShareLeavesTheLastExport() = runTest {
        settings.putLastExport(LastExport(1, 1))
        assertFalse(shareAndSettle(files { _, _, _ -> throw IllegalStateException("no share sheet") }))
        assertEquals(LastExport(1, 1), settings.lastExport().first())
    }

    @Test
    fun anExportWithNoWorkoutsIsNotShared() {
        var shares = 0
        assertFalse(graph.share(ExportFile("strive-2026-11-09.json", emptyList(), byteArrayOf()), files { _, _, _ -> shares++ }))
        assertEquals(0, shares)
    }

    @Test
    fun aCancelledShareLeavesTheLastExport() = runTest {
        settings.putLastExport(LastExport(1, 1))
        var callback: (() -> Unit)? = null
        assertTrue(shareAndSettle(files { _, _, onShared -> callback = onShared }))
        assertEquals(LastExport(1, 1), settings.lastExport().first())
        assertNotNull(callback)
    }

    /** `runTest` fails on an exception no scope caught, which on a phone ends the app. */
    @Test
    fun aLastExportThatCannotBeWrittenIsLeftAsItWas() = runTest {
        settings.putLastExport(LastExport(1, 1))
        graph.alone { it.execute(null, "CREATE TRIGGER full BEFORE INSERT ON setting BEGIN SELECT RAISE(ABORT, 'the phone is full'); END", 0) }
        assertTrue(shareAndSettle(files { _, _, onShared -> onShared!!() }))
        assertEquals(LastExport(1, 1), settings.lastExport().first())
    }

    @Test
    fun aSharedFileMovesTheLastExport() = runTest {
        wallClock = object : Clock {
            override fun now() = Instant.fromEpochMilliseconds(9_000)
        }
        val shared = mutableListOf<Pair<String, ByteArray>>()
        assertTrue(graph.share(file, files { name, bytes, onShared ->
            shared += name to bytes
            onShared!!()
        }))
        assertEquals(LastExport(at = 9_000, through = 4_000), settings.lastExport().filterNotNull().first())
        val (name, bytes) = shared.single()
        assertEquals(file.name, name)
        assertContentEquals(file.bytes, bytes)
    }
}

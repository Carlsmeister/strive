package se.carlsmeister.strive.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class AppGraphTest {
    @Test
    fun noOtherQueryRunsWhileTheDatabaseIsHeld() = runTest {
        val graph = AppGraph(memoryDriver())
        val apart = CoroutineScope(Dispatchers.Default)
        val jobs = graph.alone {
            val started = listOf(
                apart.launch { graph.settings.put("a", "b") },
                apart.launch { graph.sessions.start("Push", 0) },
                apart.launch { graph.exercises.setNote(1, "x") },
                apart.launch { graph.sessions.history().first() },
            )
            val until = TimeSource.Monotonic.markNow() + 300.milliseconds
            while (until.hasNotPassedNow()) { /* holds the database */ }
            assertTrue(started.none { it.isCompleted })
            started
        }
        jobs.joinAll()
        assertEquals("b", graph.settings.get("a").first())
        graph.close()
    }

    @Test
    fun aWriteWaitingForTheDatabaseIsMadeAfterItsCallerIsCancelled() = runTest {
        val graph = AppGraph(memoryDriver())
        val dialog = CoroutineScope(Dispatchers.Default)
        graph.alone {
            dialog.launch(start = CoroutineStart.UNDISPATCHED) { graph.settings.put("a", "b") } // returns once the write waits
            dialog.cancel()
        }
        assertEquals("b", graph.settings.get("a").first())
        graph.close()
    }
}

package se.carlsmeister.strive.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.workout.FakeRestAlerts
import se.carlsmeister.strive.workout.now
import se.carlsmeister.strive.workout.wallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/** The running rest when the app starts and when a log is swapped in (#43). */
class RestRestoreTest {
    private val alerts = FakeRestAlerts()

    @BeforeTest
    fun clean() = wipeAll()

    @AfterTest
    fun release() {
        wallClock = Clock.System
        wipeAll()
    }

    /** In real time: the graph's timers run on real threads, which runTest's virtual waits would not wait for. */
    private fun inRealTime(block: suspend () -> Unit) = runTest { withContext(Dispatchers.Default) { block() } }

    private suspend fun untilShown() = withTimeout(5_000) { while (alerts.shown.isEmpty()) delay(10) }

    /** Leaves a two-minute rest after a logged set in the log, as a killed app does. */
    private suspend fun AppGraph.leaveRest(): Rest {
        val workout = SampleData.load(this)
        wallClock = Clock.System
        val set = sessions.workout(workout).first()!!.exercises.first().sets.first { it.done }
        return Rest(now(), 120, set.id).also { settings.put("rest_running", "${it.startedAt},${it.seconds},${it.setId}") }
    }

    /** Stops the graph's timers before its database closes under them. */
    private suspend fun AppGraph.stop() {
        close()
        scope.coroutineContext.job.join()
    }

    @Test
    fun aRestoreTakesBackTheOldLogsNotification() = inRealTime {
        val host = AppHost(testFiles(), alerts)
        host.graph!!.leaveRest()
        host.graph!!.resting.resume()
        untilShown()

        host.restore(logOf("new"))

        assertTrue(alerts.cleared >= 1)
        host.graph!!.resting.resume()
        assertNull(host.graph!!.resting.running.value)
        host.graph!!.stop()
        host.shut()
    }

    @Test
    fun aGraphDoesNothingWithAStoredRestUntilItResumes() = inRealTime {
        val driver = memoryDriver()
        val rest = AppGraph(driver).run { leaveRest().also { stop() } }

        val graph = AppGraph(driver, alerts)
        delay(500)
        assertNull(graph.resting.running.value)
        assertTrue(alerts.shown.isEmpty())

        graph.resting.resume()
        untilShown()
        assertEquals(rest.endsAt, alerts.shown.single().endsAt)
        graph.stop()
        driver.close()
    }

    @Test
    fun aPickedFilesRestCountsOnceItIsSwappedIn() = inRealTime {
        val host = AppHost(testFiles(), alerts)
        val rest = host.graph!!.leaveRest()

        host.pick(host.bytes())
        assertEquals(Question.Restore, host.asking)
        assertTrue(alerts.shown.isEmpty())

        host.confirm()
        host.swap()
        host.graph!!.resting.resume()
        untilShown()
        assertEquals(rest.endsAt, alerts.shown.single().endsAt)
        host.graph!!.stop()
        host.shut()
    }
}

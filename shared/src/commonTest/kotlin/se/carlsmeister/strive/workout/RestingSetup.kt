package se.carlsmeister.strive.workout

import app.cash.sqldelight.db.QueryResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import se.carlsmeister.strive.data.Sessions
import se.carlsmeister.strive.data.SqlSessions
import se.carlsmeister.strive.data.SqlSettings
import se.carlsmeister.strive.data.WorkoutSet
import se.carlsmeister.strive.data.memoryDriver
import se.carlsmeister.strive.db.StriveDatabase

/** A workout holding Bench Press BB (three sets) and Pull Up (one), and the rest's owner, on the test's one scheduler. */
@OptIn(ExperimentalCoroutinesApi::class) // runCurrent and advanceTimeBy drive the clock
internal class RestingSetup(val test: TestScope) {
    private val io = StandardTestDispatcher(test.testScheduler)
    private val driver = memoryDriver()
    private val db = StriveDatabase(driver)
    val sessions = SqlSessions(db, io)
    val settings = SqlSettings(db, io)
    val hidden = MutableStateFlow(emptySet<Long>())
    val alerts = FakeRestAlerts()
    var skew = 0L
    var workout = 0L
    val resting = owner(test.backgroundScope)

    fun clock() = test.testScheduler.currentTime + skew

    fun owner(scope: CoroutineScope, alerts: RestAlerts = this.alerts, sessions: Sessions = this.sessions) =
        Resting(scope, sessions, settings, hidden, alerts, ::clock)

    suspend fun seed() {
        fun exercise(name: String, type: String): Long {
            db.exerciseQueries.insertSeed(name, "", "chest", "", "", "", type, false, 2.5, 20.0, "strength", "", "", "", "")
            return db.exerciseQueries.all().executeAsList().first { it.name == name }.id
        }
        workout = sessions.start("Pass", 0)
        sessions.add(workout, listOf(exercise("Bench Press BB", "weight_reps"), exercise("Pull Up", "bodyweight_reps")))
        sessions.saveSet(bench().sets.single().copy(weight = 80.0, reps = 8))
        repeat(2) { sessions.addSet(bench().id) }
    }

    suspend fun exercises() = sessions.open().first()!!.exercises
    suspend fun bench() = exercises()[0]
    suspend fun pull() = exercises()[1]

    suspend fun save(set: WorkoutSet, by: Resting = resting) {
        by.save(set, exercises(), 120)
        test.runCurrent()
    }

    /** Logs Bench Press BB's set [n], from 1. */
    suspend fun log(n: Int, by: Resting = resting) = save(bench().sets[n - 1].copy(done = true), by)

    /** Moves the test's time on to [millis]. */
    fun at(millis: Long) {
        test.advanceTimeBy(millis - test.testScheduler.currentTime)
        test.runCurrent()
    }

    fun actualRest(setId: Long): Long? = driver.executeQuery(
        null, "SELECT actual_rest_seconds FROM workout_set WHERE id = $setId", { it.next(); QueryResult.Value(it.getLong(0)) }, 0,
    ).value
}

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun TestScope.restingSetup(visible: Boolean = false, resume: Boolean = true) = RestingSetup(this).also {
    it.seed()
    it.resting.visible = visible
    if (resume) it.resting.resume()
    runCurrent()
}

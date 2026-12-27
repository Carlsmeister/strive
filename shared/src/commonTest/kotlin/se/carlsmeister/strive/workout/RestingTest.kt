package se.carlsmeister.strive.workout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.Sessions
import se.carlsmeister.strive.data.WorkoutSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // runCurrent drives the clock
class RestingTest {
    @Test
    fun correctingALoggedSetLeavesTheRestUnchanged() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(30_000)
        s.resting.change(135)
        s.at(40_000)
        val before = s.resting.running.value
        assertEquals(135, before?.seconds)

        s.save(s.bench().sets[0].copy(weight = 82.5))

        assertEquals(before, s.resting.running.value)
        assertEquals(82.5, s.bench().sets[0].weight)
    }

    @Test
    fun aChangedRestLengthMovesTheRunningRest() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(30_000)
        s.save(s.bench().sets[0].copy(rest = 60))
        assertEquals(30, s.resting.running.value!!.left(s.clock()))
        assertEquals(0, s.resting.running.value!!.startedAt)
    }

    @Test
    fun aFinishRightAfterALogKeepsTheSet() = runTest {
        val s = restingSetup()
        val exercises = s.exercises()
        val set = exercises[0].sets[0].copy(done = true)
        s.resting.save(set, exercises, 120)
        s.sessions.finish(s.workout, Finish.WithoutThem, s.clock())
        assertEquals(listOf(set), s.sessions.workout(s.workout).first()!!.exercises.flatMap { it.sets })
    }

    @Test
    fun anUnTickRightAfterACorrectionStands() = runTest {
        val s = restingSetup()
        s.log(1)
        val exercises = s.exercises()
        val corrected = exercises[0].sets[0].copy(weight = 82.5)
        s.resting.save(corrected, exercises, 120)
        s.sessions.saveSet(corrected.copy(done = false))
        runCurrent()
        assertEquals(corrected.copy(done = false), s.bench().sets[0])
    }

    @Test
    fun unTickingTheSetEndsTheRestAndItsNotification() = runTest {
        val s = restingSetup()
        s.log(1)
        assertNotNull(s.resting.running.value)
        s.sessions.saveSet(s.bench().sets[0].copy(done = false))
        runCurrent()
        assertNull(s.resting.running.value)
        assertEquals(1, s.alerts.cleared)
    }

    @Test
    fun theRestEndsWithItsSetItsExerciseOrItsWorkout() = runTest {
        val ends = mapOf<String, suspend (RestingSetup) -> Unit>(
            "deleteSet" to { it.sessions.deleteSet(it.bench().sets[0].id) },
            "removeExercise" to { it.sessions.removeExercise(it.bench().id) },
            "skip" to { it.sessions.skip(it.bench().id, true) },
            "finish" to { it.sessions.finish(it.workout, Finish.WithoutThem, it.clock()) },
            "discard" to { it.sessions.discard(it.workout) },
        )
        for ((name, end) in ends) {
            val s = restingSetup()
            s.log(1)
            assertNotNull(s.resting.running.value, name)
            end(s)
            runCurrent()
            assertNull(s.resting.running.value, name)
            assertEquals(1, s.alerts.cleared, name)
        }
    }

    @Test
    fun aFreeRestEndsWithTheWorkoutOnly() = runTest {
        val s = restingSetup()
        s.log(1)
        val free = Rest(s.clock(), 180)
        s.resting.start(free)
        s.sessions.saveSet(s.bench().sets[0].copy(done = false))
        runCurrent()
        assertEquals(free, s.resting.running.value)

        s.sessions.finish(s.workout, Finish.WithoutThem, s.clock())
        runCurrent()
        assertNull(s.resting.running.value)
    }

    /** The app killed at 50 s, 50 s into the rest after set 1. */
    private suspend fun TestScope.killed(): RestingSetup {
        val s = restingSetup(resume = false)
        val life = CoroutineScope(StandardTestDispatcher(testScheduler))
        val first = s.owner(life, FakeRestAlerts())
        first.resume()
        s.log(1, by = first)
        s.at(50_000)
        life.cancel()
        runCurrent()
        return s
    }

    @Test
    fun aKilledAppComesBackWithTheRightTimeLeft() = runTest {
        val s = killed()
        s.resting.resume()
        runCurrent()
        assertEquals(70, s.resting.running.value!!.left(s.clock()))
        assertEquals(120_000, s.alerts.shown.single().endsAt)
    }

    @Test
    fun aRestThatEndedWhileAwayIsGoneAndSilent() = runTest {
        val s = killed()
        s.at(121_000)
        assertEquals("0,120,${s.bench().sets[0].id}", s.settings.get("rest_running").first())
        val sent = mutableListOf<Rest?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { s.resting.running.collect { sent += it } }

        s.resting.visible = true
        s.resting.resume()
        s.at(125_000)

        assertEquals(listOf<Rest?>(null), sent)
        assertEquals(0, s.alerts.rings)
        assertEquals(emptyList(), s.alerts.shown)
    }

    @Test
    fun aRestDroppedAtStartTakesItsNotificationBack() = runTest {
        val s = killed()
        s.sessions.saveSet(s.bench().sets[0].copy(done = false))
        s.resting.resume()
        runCurrent()
        assertNull(s.resting.running.value)
        assertEquals(1, s.alerts.cleared)
    }

    @Test
    fun aCancelledCallerDoesNotStopTheResume() = runTest {
        val s = restingSetup(visible = true, resume = false)
        launch(start = CoroutineStart.UNDISPATCHED) { s.resting.resume() }.cancel() // returns once the resume waits
        runCurrent()
        s.log(1)
        s.at(120_000)
        assertTrue(s.resting.running.value!!.over)
        assertEquals(1, s.alerts.rings)
        s.at(121_000)
        assertNull(s.resting.running.value)
        assertEquals(1, s.alerts.rings)
    }

    @Test
    fun aStoredValueThatCannotBeReadIsNoRest() = runTest {
        val s = restingSetup(resume = false)
        s.settings.put("rest_running", "x,y")
        s.resting.resume()
        runCurrent()
        assertNull(s.resting.running.value)
    }

    @Test
    fun theEndRingsOnceWithNoCardOnScreen() = runTest {
        val s = restingSetup(visible = true)
        s.log(1)
        s.at(120_000)
        assertTrue(s.resting.running.value!!.over)
        assertEquals(1, s.alerts.rings)
        s.at(120_700)
        assertNull(s.resting.running.value)
        assertEquals(1, s.alerts.rings)
    }

    @Test
    fun outOfSightTheEndIsThePhonesOwn() = runTest {
        val s = restingSetup(visible = false)
        s.log(1)
        s.at(121_000)
        assertNull(s.resting.running.value)
        assertEquals(0, s.alerts.rings)
        assertEquals(0, s.alerts.cleared)
    }

    @Test
    fun comingBackJustAfterTheEndStaysSilent() = runTest {
        val s = restingSetup(visible = false)
        s.log(1)
        s.at(119_500)
        s.skew += 1_000
        s.resting.visible = true
        s.at(120_500)
        assertNull(s.resting.running.value)
        assertEquals(0, s.alerts.rings)
    }

    @Test
    fun aPhoneThatSleptEndsTheRestByTheClock() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(10_000)
        s.skew += 200_000
        s.at(11_000)
        assertNull(s.resting.running.value)
    }

    @Test
    fun aRestShortenedPastItsEndEndsQuietly() = runTest {
        for (end in listOf<(Resting) -> Unit>({ it.change(15) }, { it.skip() })) {
            val s = restingSetup(visible = true)
            s.log(1)
            s.at(testScheduler.currentTime + 20_000)
            end(s.resting)
            runCurrent()
            assertNull(s.resting.running.value)
            assertEquals(0, s.alerts.rings)
            assertEquals(1, s.alerts.cleared)
        }
    }

    @Test
    fun moreTimeDuringTheHoldRunsOn() = runTest {
        val s = restingSetup(visible = true)
        s.log(1)
        s.at(120_300)
        assertTrue(s.resting.running.value!!.over)
        s.resting.change(135)
        s.at(121_000) // past the hold
        val rest = s.resting.running.value!!
        assertFalse(rest.over)
        assertTrue(rest.left(120_300) in 14..15)
        assertEquals(135_000, s.alerts.shown.last().endsAt)
    }

    @Test
    fun aRestOfZeroStartsNone() = runTest {
        val s = restingSetup()
        s.resting.start(Rest(s.clock(), 0))
        assertNull(s.resting.running.value)
        s.save(s.bench().sets[0].copy(rest = 0, done = true))
        assertNull(s.resting.running.value)
    }

    @Test
    fun loggingASetWithNoRestEndsTheOneBefore() = runTest {
        for (free in listOf(false, true)) {
            val s = restingSetup(visible = true)
            s.log(1)
            if (free) s.resting.start(Rest(s.clock(), 180))
            s.save(s.bench().sets[1].copy(rest = 0, done = true))
            assertNull(s.resting.running.value)
            assertEquals(1, s.alerts.cleared)
            assertEquals(0, s.alerts.rings)
        }
    }

    @Test
    fun anUnfinishedRoundLeavesTheRunningRest() = runTest {
        val s = restingSetup()
        s.sessions.superset(s.bench().id, s.pull().id)
        s.sessions.addSet(s.pull().id)
        s.log(1)
        s.save(s.pull().sets[0].copy(reps = 8, done = true))
        val rest = assertNotNull(s.resting.running.value)
        s.at(20_000)
        s.log(2)
        assertEquals(rest, s.resting.running.value)
    }

    @Test
    fun theSecondsRestedAreStoredAcrossAKilledApp() = runTest {
        val s = killed()
        s.resting.resume()
        s.at(95_000)
        s.log(2)
        assertEquals(95, s.actualRest(s.bench().sets[0].id))
    }

    @Test
    fun theSecondsRestedAreStoredWhenTheNextSetIsLogged() = runTest {
        /** What set 1's column holds once set 2 is logged [millis] after it, with [between] done 40 s after it. */
        suspend fun rested(millis: Long, between: (RestingSetup) -> Unit = {}): Long? {
            val s = restingSetup()
            val from = testScheduler.currentTime
            s.log(1)
            s.at(from + 40_000)
            between(s)
            s.at(from + millis)
            s.log(2)
            return s.actualRest(s.bench().sets[0].id)
        }
        assertEquals(95, rested(95_000))
        assertEquals(95, rested(95_000) { it.resting.skip() })
        assertEquals(150, rested(150_000))
        assertEquals(95, rested(95_000) { it.resting.start(Rest(it.clock(), 30)) })
    }

    @Test
    fun aRoundsRestIsStoredOnItsLastSet() = runTest {
        val s = restingSetup()
        s.sessions.superset(s.bench().id, s.pull().id)
        s.log(1)
        s.at(10_000)
        s.save(s.pull().sets[0].copy(reps = 8, done = true))
        s.at(70_000)
        s.log(2)
        assertEquals(60, s.actualRest(s.pull().sets[0].id))
        assertNull(s.actualRest(s.bench().sets[0].id))
    }

    @Test
    fun theSecondsRestedAreStoredAgainAfterAMistakenLogIsUnTicked() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(10_000)
        s.log(2)
        s.sessions.saveSet(s.bench().sets[1].copy(done = false))
        s.at(120_000)
        s.log(2)
        assertEquals(120, s.actualRest(s.bench().sets[0].id))
    }

    @Test
    fun aMistakenLogWithNoRestIsForgottenWhenAnotherSetIsLogged() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(10_000)
        s.save(s.bench().sets[1].copy(rest = 0, done = true))
        s.sessions.saveSet(s.bench().sets[1].copy(done = false))
        s.at(120_000)
        s.log(3)
        assertEquals(120, s.actualRest(s.bench().sets[0].id))
    }

    @Test
    fun aMistakenLogInAnUnfinishedRoundIsForgotten() = runTest {
        val s = restingSetup()
        s.sessions.superset(s.bench().id, s.pull().id)
        s.sessions.addSet(s.pull().id)
        s.log(1)
        s.save(s.pull().sets[0].copy(reps = 8, done = true))
        s.at(10_000)
        s.log(2)
        s.sessions.saveSet(s.bench().sets[1].copy(done = false))
        s.at(120_000)
        s.log(2)
        assertEquals(120, s.actualRest(s.pull().sets[0].id))
    }

    @Test
    fun unTickingTheLastLogClearsTheSecondsItStored() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(10_000)
        s.log(2)
        assertEquals(10, s.actualRest(s.bench().sets[0].id))
        s.sessions.saveSet(s.bench().sets[1].copy(done = false))
        runCurrent()
        assertNull(s.actualRest(s.bench().sets[0].id))
        assertNull(s.resting.running.value)
    }

    @Test
    fun skippingTheLastLogsExerciseKeepsTheSecondsItStored() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(120_000)
        s.save(s.pull().sets[0].copy(reps = 8, done = true))
        s.sessions.skip(s.pull().id, true)
        runCurrent()
        assertEquals(120, s.actualRest(s.bench().sets[0].id))
    }

    @Test
    fun finishingKeepsTheSecondsRested() = runTest {
        val s = restingSetup()
        s.log(1)
        s.at(10_000)
        s.log(2)
        val first = s.bench().sets[0].id
        s.sessions.finish(s.workout, Finish.WithoutThem, s.clock())
        runCurrent()
        assertEquals(10, s.actualRest(first))
    }

    @Test
    fun theNotificationFollowsTheNextSet() = runTest {
        val s = restingSetup()
        s.log(1)
        assertEquals(NextSet("Bench Press BB", 2, 3), s.alerts.shown.last().next)
        s.sessions.deleteSet(s.bench().sets[1].id)
        runCurrent()
        assertEquals(NextSet("Bench Press BB", 2, 2), s.alerts.shown.last().next)
    }

    @Test
    fun anExerciseWaitingOnUndoKeepsItsRestAndIsNotNamedNext() = runTest {
        val s = restingSetup()
        s.log(1)
        s.hidden.value = setOf(s.bench().id)
        runCurrent()
        assertNotNull(s.resting.running.value)
        assertEquals(NextSet("Pull Up", 1, 1), s.alerts.shown.last().next)
    }

    @Test
    fun aRunningRestIsHandedToThePhoneWithItsEnd() = runTest {
        val s = restingSetup()
        s.log(1)
        val notice = s.alerts.shown.single()
        assertEquals(120_000, notice.endsAt)
        assertFalse(notice.free)
    }

    @Test
    fun theNoticeCarriesTheWorkoutAndTheNextSetsPlan() = runTest {
        val s = restingSetup()
        s.at(10_000) // so the rest's start is not the workout's
        s.log(1)
        val notice = s.alerts.shown.single()
        assertEquals(Rest(10_000, 120, s.bench().sets[0].id), notice.rest)
        assertEquals("Pass", notice.workout)
        assertEquals(0, notice.workoutStartedAt)
        assertEquals(Planned(s.bench().sets[1], ExerciseType.WeightReps), notice.planned)
    }

    @Test
    fun aNextSetWithNewValuesReachesThePhoneAgain() = runTest {
        val s = restingSetup()
        s.log(1)
        s.save(s.bench().sets[1].copy(weight = 82.5))
        assertEquals(2, s.alerts.shown.size)
        assertEquals(82.5, s.alerts.shown.last().planned?.set?.weight)
    }

    @Test
    fun thePhoneFollowsAChangedAndASkippedRest() = runTest {
        val s = restingSetup(visible = true)
        s.log(1)
        s.at(30_000)
        s.resting.change(135)
        runCurrent()
        assertEquals(Rest(0, 135, s.bench().sets[0].id), s.alerts.shown.last().rest)
        assertEquals(0, s.alerts.cleared)
        s.resting.skip()
        runCurrent()
        assertEquals(1, s.alerts.cleared)
    }

    @Test
    fun aRestThatRanOutOffScreenIsTidiedOnceTheAppIsBack() = runTest {
        val s = restingSetup(visible = false)
        s.log(1)
        s.at(125_000)
        assertNull(s.resting.running.value)
        assertEquals(0, s.alerts.tidied) // "Rest over" stays while nobody has seen it
        s.resting.visible = true
        runCurrent()
        assertTrue(s.alerts.tidied > 0)
        assertEquals(0, s.alerts.cleared)
    }

    @Test
    fun aRestThatRanOutWhileTheAppWasKilledIsTidiedAtStart() = runTest {
        val s = killed()
        s.at(130_000)
        s.resting.visible = true
        s.resting.resume()
        runCurrent()
        assertTrue(s.alerts.tidied > 0)
    }

    @Test
    fun aRunningRestIsNotTidied() = runTest {
        val s = restingSetup(visible = false)
        s.log(1)
        s.at(30_000)
        s.resting.visible = true
        s.at(60_000)
        assertNotNull(s.resting.running.value)
        assertEquals(0, s.alerts.tidied)
    }

    @Test
    fun aRestOutlastsASlowWriteOfItsLog() = runTest {
        val s = restingSetup(resume = false)
        val slow = object : Sessions by s.sessions {
            override suspend fun saveSet(set: WorkoutSet) { delay(5_000); s.sessions.saveSet(set) }
        }
        val resting = s.owner(backgroundScope, sessions = slow)
        resting.resume()
        s.log(1, by = resting)
        s.at(4_000)
        assertNotNull(resting.running.value)
        s.at(6_000)
        assertNotNull(resting.running.value)
        assertEquals(NextSet("Bench Press BB", 2, 3), s.alerts.shown.single().next)
    }
}

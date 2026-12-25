package se.carlsmeister.strive.workout

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import se.carlsmeister.strive.data.Finish
import se.carlsmeister.strive.data.Rest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class) // runCurrent drives the clock
class RestPromptTest {
    /** The first rest of a workout, with the app in front and the phone's [permission]. */
    private suspend fun TestScope.firstRest(permission: Permission, answer: Boolean = true) = restingSetup(visible = true).also {
        it.alerts.permission = permission
        it.alerts.answer = answer
        it.log(1)
    }

    private fun TestScope.leaveAndComeBack(s: RestingSetup, permission: Permission) {
        s.resting.visible = false
        runCurrent()
        s.alerts.permission = permission
        s.resting.visible = true
        runCurrent()
    }

    private val ends = listOf<suspend (RestingSetup) -> Unit>(
        { it.sessions.finish(it.workout, Finish.WithoutThem, it.clock()) },
        { it.sessions.discard(it.workout) }, // the next workout gets its id
    )

    @Test
    fun strivesOwnLineComesBeforeTheSystemDialog() = runTest {
        val s = firstRest(Permission.NotAsked)
        assertEquals(RestPrompt.Ask, s.resting.prompt.value)
        assertEquals(0, s.alerts.asked)
        assertEquals(1, s.alerts.shown.size) // the phone has the notice whatever the permission

        s.resting.allow()
        assertNull(s.resting.prompt.value) // before the dialog is even up
        s.resting.allow()
        runCurrent()
        assertEquals(1, s.alerts.asked)
        assertNull(s.resting.prompt.value)
        assertEquals(2, s.alerts.shown.size)
        assertEquals(s.alerts.shown[0], s.alerts.shown[1])
    }

    @Test
    fun aDeniedPermissionIsSaidWithAWayToSettings() = runTest {
        val denied = firstRest(Permission.Denied)
        assertEquals(RestPrompt.Denied, denied.resting.prompt.value)
        denied.resting.openSettings()
        assertEquals(1, denied.alerts.settingsOpened)

        val asked = firstRest(Permission.NotAsked, answer = false)
        asked.resting.allow()
        runCurrent()
        assertEquals(1, asked.alerts.asked)
        assertEquals(RestPrompt.Denied, asked.resting.prompt.value)
        assertEquals(1, asked.alerts.shown.size)
    }

    @Test
    fun notNowHoldsUntilTheNextWorkout() = runTest {
        for (end in ends) {
            val s = firstRest(Permission.NotAsked)
            s.resting.dismissPrompt()
            s.log(2)
            assertNull(s.resting.prompt.value)

            end(s)
            runCurrent()
            s.sessions.start("Pass 2", s.clock())
            s.resting.start(Rest(s.clock(), 60))
            runCurrent()
            assertEquals(RestPrompt.Ask, s.resting.prompt.value)
            assertEquals(0, s.alerts.asked)
        }
    }

    @Test
    fun anUnansweredPromptLeavesWithItsWorkout() = runTest {
        for (permission in listOf(Permission.NotAsked, Permission.Denied)) for (end in ends) {
            val s = firstRest(permission)
            end(s)
            runCurrent()
            assertNull(s.resting.prompt.value)
            s.sessions.start("Pass 2", s.clock())
            runCurrent()
            assertNull(s.resting.prompt.value)
        }
    }

    @Test
    fun allowedInSettingsTheLineGoes() = runTest {
        for (dismissed in listOf(false, true)) {
            val s = firstRest(Permission.Denied)
            if (dismissed) s.resting.dismissPrompt()
            leaveAndComeBack(s, Permission.Allowed)
            assertNull(s.resting.prompt.value)
            assertEquals(2, s.alerts.shown.size)
            assertEquals(s.alerts.shown[0], s.alerts.shown[1])
        }
    }

    @Test
    fun comingBackRaisesNoNewPrompt() = runTest {
        val dismissed = firstRest(Permission.Denied)
        dismissed.resting.dismissPrompt()
        leaveAndComeBack(dismissed, Permission.Denied)
        assertNull(dismissed.resting.prompt.value)
        assertEquals(1, dismissed.alerts.shown.size)

        val allowed = firstRest(Permission.Allowed)
        leaveAndComeBack(allowed, Permission.Denied)
        assertNull(allowed.resting.prompt.value)
        assertEquals(1, allowed.alerts.shown.size)
    }

    @Test
    fun theOpenDialogHoldsNothingUp() = runTest {
        val s = restingSetup(resume = false)
        s.alerts.permission = Permission.NotAsked
        val answer = CompletableDeferred<Boolean>()
        val resting = s.owner(backgroundScope, object : RestAlerts by s.alerts {
            override suspend fun ask() = answer.await()
        })
        resting.resume()
        s.log(1, by = resting)
        resting.allow()
        resting.change(180)
        runCurrent()
        assertEquals(180_000, s.alerts.shown.last().endsAt)
        assertNull(resting.prompt.value)

        // An answer that comes after the workout has no rest to speak of.
        s.sessions.discard(s.workout)
        answer.complete(false)
        runCurrent()
        assertNull(resting.prompt.value)
    }
}

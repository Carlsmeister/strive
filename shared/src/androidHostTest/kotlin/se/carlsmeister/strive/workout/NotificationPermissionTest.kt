package se.carlsmeister.strive.workout

import kotlin.test.Test
import kotlin.test.assertEquals

/** What Strive makes of the phone's answers; from Android 13, API 33, notifications need a permission. */
class NotificationPermissionTest {
    @Test
    fun notificationsThatAreOnAreAllowed() {
        assertEquals(Permission.Allowed, notificationPermission(enabled = true, api = 32, asked = false))
        assertEquals(Permission.Allowed, notificationPermission(enabled = true, api = 33, asked = false))
        assertEquals(Permission.Allowed, notificationPermission(enabled = true, api = 33, asked = true))
    }

    @Test
    fun beforeAndroid13ThereIsNothingToAsk() =
        assertEquals(Permission.Denied, notificationPermission(enabled = false, api = 32, asked = false))

    @Test
    fun fromAndroid13TheQuestionIsLeftUntilItIsAsked() =
        assertEquals(Permission.NotAsked, notificationPermission(enabled = false, api = 33, asked = false))

    /** Also after a yes: the phone says only that they are off, not who turned them off. */
    @Test
    fun notificationsOffAfterTheQuestionAreDenied() =
        assertEquals(Permission.Denied, notificationPermission(enabled = false, api = 33, asked = true))
}

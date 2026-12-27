package se.carlsmeister.strive.workout

import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/** The one identifier: a new request replaces the one before it. */
private const val REST = "rest"

/**
 * iOS's side of a rest: its notification, and its Live Activity on [live]. [show] starts the activity or updates the one there is;
 * [clear], [tidy] and [ring], which clears, take it down. The notification centre may answer on any thread.
 */
internal object IosRestAlerts : RestAlerts {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    /** Set by Swift as the app starts; null in a debug start that stages the activity itself. */
    var live: LiveRests? = null

    override suspend fun show(notice: RestNotice) {
        // Before the wait for the centre: iOS starts an activity only while the app is in front.
        live?.show(notice.live())
        val words = notice.words()
        val content = UNMutableNotificationContent().apply {
            setTitle(words.title)
            words.body?.let { setBody(it) }
            setSound(UNNotificationSound.defaultSound)
        }
        center.removeDeliveredNotificationsWithIdentifiers(listOf(REST))
        // The clock is read last, since the end may have passed by now; iOS throws on a delay of 0 or less.
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(maxOf(0.1, (notice.endsAt - now()) / 1_000.0), repeats = false)
        // Waits until the centre has it, so a clear that follows finds it. Any error is dropped, the usual one being no permission.
        suspendCoroutine { added ->
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(REST, content, trigger)) { added.resume(Unit) }
        }
    }

    override fun clear() {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(REST))
        live?.end()
    }

    override fun tidy() {
        live?.end()
    }

    /**
     * Clears first: a request still pending could sound too if the phone is locked as it rings. Outside the dispatched block, so a notice
     * shown after the ring stays.
     */
    override fun ring() {
        clear()
        dispatch_async(dispatch_get_main_queue()) {
            AudioServicesPlaySystemSound(1007u)
            AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
            UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        }
    }

    override suspend fun permission() = suspendCoroutine { answer ->
        center.getNotificationSettingsWithCompletionHandler { settings ->
            answer.resume(when (settings?.authorizationStatus) {
                UNAuthorizationStatusNotDetermined -> Permission.NotAsked
                UNAuthorizationStatusDenied -> Permission.Denied
                else -> Permission.Allowed
            })
        }
    }

    override suspend fun ask() = suspendCoroutine { answer ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ -> answer.resume(granted) }
    }

    override fun openSettings() {
        val settings = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(settings, options = emptyMap<Any?, Any>(), completionHandler = null)
    }
}

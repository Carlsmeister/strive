package se.carlsmeister.strive

import androidx.compose.ui.window.ComposeUIViewController
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.IosDatabaseFiles
import se.carlsmeister.strive.workout.IosRestAlerts

/** One host per process: a second one could settle files in the middle of a swap. */
private val host by lazy { AppHost(IosDatabaseFiles, IosRestAlerts) }

/**
 * Held here, since the centre keeps only a weak reference. It has no willPresent, so iOS shows nothing while the app is in front, where
 * the rest's owner rings; without a delegate the banner would come too.
 */
private val restTaps = object : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) = dispatch_async(dispatch_get_main_queue()) { // iOS does not say which thread it calls on
        host.opening = true
        withCompletionHandler()
    }
}

/** Called before launch finishes: a tap that starts the app reaches only a delegate set by then. */
fun listenForRestTaps() {
    UNUserNotificationCenter.currentNotificationCenter().delegate = restTaps
}

fun MainViewController() = ComposeUIViewController { App(host) }

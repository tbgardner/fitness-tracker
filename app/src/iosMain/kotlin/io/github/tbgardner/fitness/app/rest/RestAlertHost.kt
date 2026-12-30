package io.github.tbgardner.fitness.app.rest

import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.NSObject as DarwinNSObject

/** What lives as long as the process on iOS: the rest alert and the tap on it (ARCH-006 D-4). */
internal object RestAlertHost {
    val openWorkout = OpenWorkoutRequest()
    val alert: RestAlert = IosRestAlert(SystemNotificationCenter())
    private val handler = RestAlertTapHandler(openWorkout)

    // Kept here: the notification centre holds its delegate weakly.
    private val delegate = Delegate(handler)

    fun install() {
        UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
    }

    private class Delegate(private val handler: RestAlertTapHandler) :
        DarwinNSObject(),
        UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
        ) = withCompletionHandler(handler.presentationOptions())

        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit,
        ) {
            val identifier = didReceiveNotificationResponse.notification.request.identifier
            // The shell's state is read on the main thread.
            dispatch_async(dispatch_get_main_queue()) { handler.onTap(identifier) }
            withCompletionHandler()
        }
    }
}

/** Called from the host app's `didFinishLaunching`: the delegate is set before the first screen, so a tap that starts the app reaches it. */
fun installRestAlertDelegate() = RestAlertHost.install()

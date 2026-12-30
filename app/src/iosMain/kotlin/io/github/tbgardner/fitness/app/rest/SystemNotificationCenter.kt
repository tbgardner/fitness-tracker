package io.github.tbgardner.fitness.app.rest

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

/** The real notification centre behind [NotificationCenter]. Not covered by unit tests: the rules it serves are in [IosRestAlert]. */
internal class SystemNotificationCenter : NotificationCenter {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun authorization(): NotificationAuthorization = suspendCancellableCoroutine { continuation ->
        center.getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            continuation.resume(
                when (status) {
                    UNAuthorizationStatusNotDetermined, null -> NotificationAuthorization.NotDetermined
                    UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral ->
                        NotificationAuthorization.Authorized
                    else -> NotificationAuthorization.Denied
                },
            )
        }
    }

    override suspend fun requestAuthorization(): Boolean = suspendCancellableCoroutine { continuation ->
        // Sound and alert only: no badge, no critical alerts, no time-sensitive entitlement.
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
            continuation.resume(granted)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override fun add(identifier: String, title: String, body: String, seconds: Double) {
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(body)
            setSound(UNNotificationSound.defaultSound)
            // The interruption level stays at its default, the normal one: silent mode and focus modes decide (ARCH-006 D-4).
        }
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
        // The same identifier replaces the request before.
        center.addNotificationRequest(
            UNNotificationRequest.requestWithIdentifier(identifier, content, trigger),
            withCompletionHandler = null,
        )
    }

    override fun removePending(identifier: String) = center.removePendingNotificationRequestsWithIdentifiers(listOf(identifier))

    override fun removeDelivered(identifier: String) = center.removeDeliveredNotificationsWithIdentifiers(listOf(identifier))

    override fun openSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
    }

    override fun vibrate() = AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
}

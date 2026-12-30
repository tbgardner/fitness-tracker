@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** What the user decided about notifications, as the phone says it. */
internal enum class NotificationAuthorization { NotDetermined, Denied, Authorized }

/** What the rest alert needs of the phone's notification centre (PLAN-006/TASK-32); [SystemNotificationCenter] is the real one. */
internal interface NotificationCenter {
    suspend fun authorization(): NotificationAuthorization

    /** The phone's question, for sound and alert only; returns whether it was given. */
    suspend fun requestAuthorization(): Boolean

    /** A request for [seconds] from now with the standard sound and the normal interruption level; one with the same [identifier] is replaced. */
    fun add(identifier: String, title: String, body: String, seconds: Double)

    fun removePending(identifier: String)

    fun removeDelivered(identifier: String)

    fun openSettings()

    fun vibrate()
}

/** The one identifier of the rest alert: a new one replaces the one before (ARCH-006 D-4). */
internal const val REST_ALERT_IDENTIFIER = "io.github.tbgardner.fitness.rest-alert"

/**
 * The iOS part of the rest alert (ARCH-006 §3.1, D-4): a local notification with [REST_ALERT_IDENTIFIER], the standard sound and the
 * normal interruption level, so silent mode and focus modes decide. No entitlement is used. Nothing of it is logged (ARCH-006 §9).
 */
internal class IosRestAlert(private val center: NotificationCenter, private val now: () -> Instant = { Clock.System.now() }) : RestAlert {
    override suspend fun state(): RestAlertState = when (center.authorization()) {
        NotificationAuthorization.NotDetermined -> RestAlertState.NotAsked
        NotificationAuthorization.Denied -> RestAlertState.Refused
        NotificationAuthorization.Authorized -> RestAlertState.Allowed
    }

    override suspend fun ask(): RestAlertState {
        // The phone asks once; after that the answer stands and only the settings change it.
        if (center.authorization() == NotificationAuthorization.NotDetermined) center.requestAuthorization()
        return state()
    }

    override suspend fun schedule(endsAt: Instant, exerciseName: String) {
        val seconds = (endsAt - now()).inWholeMilliseconds / MILLIS_PER_SECOND
        // A request needs a time interval above zero; the identifier replaces the pending alert.
        center.add(REST_ALERT_IDENTIFIER, "Rest over", exerciseName, maxOf(seconds, MIN_SECONDS))
        // A shown alert of the rest before goes too (CP-006/US-5.AC-2).
        center.removeDelivered(REST_ALERT_IDENTIFIER)
    }

    override suspend fun cancel() {
        center.removePending(REST_ALERT_IDENTIFIER)
        center.removeDelivered(REST_ALERT_IDENTIFIER)
    }

    override suspend fun openSettings() = center.openSettings()

    override fun vibrate() = center.vibrate()

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
        const val MIN_SECONDS = 1.0
    }
}

/**
 * What the notification delegate does (ARCH-006 D-4). While the app is on screen a notification shows nothing, as the app alerts by
 * itself (CP-006/US-5.AC-1); a tap on the rest alert asks the shell to open the workout. The request stays pending until the shell
 * takes it, so a tap that starts the app is not lost.
 */
internal class RestAlertTapHandler(private val openWorkout: OpenWorkoutRequest) {
    /** The presentation options of a notification that arrives while the app is on screen: none. */
    fun presentationOptions(): ULong = 0u

    fun onTap(identifier: String) {
        if (identifier == REST_ALERT_IDENTIFIER) openWorkout.request()
    }
}

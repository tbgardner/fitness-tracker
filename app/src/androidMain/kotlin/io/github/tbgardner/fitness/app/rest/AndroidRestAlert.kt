@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.rest.TimerStore
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** What the rest alert needs of the phone (PLAN-006/TASK-31); [SystemAlertPlatform] is the real one, tests use a fake. */
internal interface AlertPlatform {
    /** The Android version (API level). */
    val sdk: Int

    /** Whether the app may show notifications now. */
    fun notificationsEnabled(): Boolean

    /** Whether exact alarms are allowed: always before Android 12, else "Alarms & reminders" (`SCHEDULE_EXACT_ALARM`). */
    fun canScheduleExact(): Boolean

    /** `setExactAndAllowWhileIdle` for [atMillis]; it replaces the alarm set before. */
    fun setExact(atMillis: Long, exerciseName: String)

    /** `setWindow` from [atMillis] for [lengthMillis]; it replaces the alarm set before. */
    fun setWindow(atMillis: Long, lengthMillis: Long, exerciseName: String)

    fun cancelAlarm()

    /** Removes the rest alert if it is shown. */
    fun cancelShown()

    /** Shows the rest alert: "Rest over" and the exercise's name. */
    fun showAlert(exerciseName: String)

    fun openNotificationSettings()

    fun openExactAlarmSettings()

    fun vibrate()
}

/** Shows the phone's question for `POST_NOTIFICATIONS` and returns whether it was given. */
internal fun interface NotificationAsker {
    suspend fun ask(): Boolean
}

/**
 * The Android part of the rest alert (ARCH-006 §3.1, D-3). The alarm is set with `setExactAndAllowWhileIdle` when the app may
 * ("Alarms & reminders"), else with `setWindow`, which Android may deliver late. Notifications are asked for from Android 13 on;
 * [store] keeps the device's flag that they were asked (D-4). Nothing of it is logged (ARCH-006 §9).
 */
internal class AndroidRestAlert(private val platform: AlertPlatform, private val asker: NotificationAsker, private val store: TimerStore) :
    RestAlert {
    override suspend fun state(): RestAlertState {
        if (!platform.notificationsEnabled()) {
            // Before Android 13 there is no question: notifications that are off were turned off by the user.
            val asked = platform.sdk < ASKS_FROM_SDK || store.notificationsAsked()
            return if (asked) RestAlertState.Refused else RestAlertState.NotAsked
        }
        return if (platform.canScheduleExact()) RestAlertState.Allowed else RestAlertState.AllowedMaybeLate
    }

    override suspend fun ask(): RestAlertState {
        if (platform.sdk >= ASKS_FROM_SDK && !platform.notificationsEnabled()) {
            // Written first: a question that is cut short by the process ending still counts as asked.
            store.setNotificationsAsked(true)
            asker.ask()
        }
        return state()
    }

    override suspend fun schedule(endsAt: Instant, exerciseName: String) {
        val at = endsAt.toEpochMilliseconds()
        // Replaces the alarm set before, as both use the same pending intent.
        if (platform.canScheduleExact()) platform.setExact(at, exerciseName) else platform.setWindow(at, WINDOW_MILLIS, exerciseName)
    }

    override suspend fun cancel() {
        platform.cancelAlarm()
        platform.cancelShown()
    }

    override suspend fun openSettings() {
        // The page for the state: the exact-alarm page when only that is missing, else the app's notification settings.
        if (platform.notificationsEnabled() && !platform.canScheduleExact()) {
            platform.openExactAlarmSettings()
        } else {
            platform.openNotificationSettings()
        }
    }

    override fun vibrate() = platform.vibrate()

    companion object {
        /** Android 13 (API 33) asks for `POST_NOTIFICATIONS`. */
        const val ASKS_FROM_SDK = 33

        /** The window of an alarm that is not exact: Android makes it at least this long. */
        const val WINDOW_MILLIS = 10 * 60 * 1000L
    }
}

/**
 * What the receiver does when the alarm fires (ARCH-006 D-3): it shows the alert from what the alarm carries, reads neither the
 * store nor the network, and shows nothing while the app is on screen ([onScreen]), where the app alerts by itself (CP-006/US-4.AC-1).
 */
internal class RestAlertDelivery(private val platform: AlertPlatform, private val onScreen: () -> Boolean) {
    fun deliver(exerciseName: String) {
        if (onScreen() || !platform.notificationsEnabled()) return
        platform.showAlert(exerciseName)
    }
}

/** Whether the app's activity is in front, kept by `MainActivity`; false in a process the alarm started. */
internal object AppOnScreen {
    @Volatile
    var value: Boolean = false
}

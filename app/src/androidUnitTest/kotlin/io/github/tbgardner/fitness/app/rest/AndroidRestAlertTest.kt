@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The rest alert on Android 8, 12, 13 and 14, where their rules differ (PLAN-006/TASK-31, ARCH-006 D-3, D-4). */
class AndroidRestAlertTest {
    private class Phone(override val sdk: Int, var notifications: Boolean, var exact: Boolean) : AlertPlatform {
        val calls = mutableListOf<String>()
        var shown = 0

        override fun notificationsEnabled() = notifications

        override fun canScheduleExact() = exact

        override fun setExact(atMillis: Long, exerciseName: String) {
            calls += "exact $atMillis $exerciseName"
        }

        override fun setWindow(atMillis: Long, lengthMillis: Long, exerciseName: String) {
            calls += "window $atMillis $lengthMillis $exerciseName"
        }

        override fun cancelAlarm() {
            calls += "cancelAlarm"
        }

        override fun cancelShown() {
            calls += "cancelShown"
        }

        override fun showAlert(exerciseName: String) {
            shown++
            calls += "show $exerciseName"
        }

        override fun openNotificationSettings() {
            calls += "notificationSettings"
        }

        override fun openExactAlarmSettings() {
            calls += "exactAlarmSettings"
        }

        override fun vibrate() {
            calls += "vibrate"
        }
    }

    private val android8 = 26
    private val android12 = 31
    private val android13 = 33
    private val android14 = 34
    private val end = Instant.fromEpochMilliseconds(1_800_000_000_000)

    private fun alert(phone: Phone, grant: Boolean = true, store: InMemoryTimerStore = InMemoryTimerStore()) = AndroidRestAlert(
        phone,
        {
            phone.notifications = grant
            grant
        },
        store,
    )

    @Test
    fun android8AndroidIs12AllowedAndExactWithNoQuestion() = runTest {
        // Android 8: notifications are on, exact alarms need no permission.
        assertEquals(RestAlertState.Allowed, alert(Phone(android8, true, true)).state())
        // Notifications off on Android 8 or 12: the user turned them off, so there is no "not asked".
        assertEquals(RestAlertState.Refused, alert(Phone(android8, false, true)).state())
        assertEquals(RestAlertState.Refused, alert(Phone(android12, false, true)).state())
    }

    @Test
    fun android12AllowedWhenAlarmsAndRemindersAreGiven() = runTest {
        assertEquals(RestAlertState.Allowed, alert(Phone(android12, true, true)).state())
    }

    @Test
    fun android13NotAskedThenAskedAndAllowedOrRefused() = runTest {
        val allowed = Phone(android13, false, true)
        val a = alert(allowed, grant = true)
        assertEquals(RestAlertState.NotAsked, a.state())
        assertEquals(RestAlertState.Allowed, a.ask())
        val refused = Phone(android13, false, true)
        val b = alert(refused, grant = false)
        assertEquals(RestAlertState.Refused, b.ask())
        assertEquals(RestAlertState.Refused, b.state())
    }

    @Test
    fun theFlagThatTheAppAskedSurvivesInTheStore() = runTest {
        val store = InMemoryTimerStore()
        alert(Phone(android13, false, true), grant = false, store = store).ask()
        assertTrue(store.notificationsAsked())
        // A new alert object, as after a restart: still refused, not "not asked".
        assertEquals(RestAlertState.Refused, alert(Phone(android13, false, true), store = store).state())
    }

    @Test
    fun beforeAndroid13NoQuestionIsShown() = runTest {
        var asked = false
        val phone = Phone(android12, false, true)
        val a = AndroidRestAlert(
            phone,
            {
                asked = true
                true
            },
            InMemoryTimerStore(),
        )
        assertEquals(RestAlertState.Refused, a.ask())
        assertFalse(asked)
    }

    @Test
    fun android14WithoutAlarmsAndRemindersIsAllowedMaybeLateAndUsesTheWindow() = runTest {
        val phone = Phone(android14, true, false)
        val a = alert(phone)
        assertEquals(RestAlertState.AllowedMaybeLate, a.state())
        a.schedule(end, "Back Squat")
        assertEquals(listOf("window ${end.toEpochMilliseconds()} ${AndroidRestAlert.WINDOW_MILLIS} Back Squat"), phone.calls)
    }

    @Test
    fun scheduleIsExactWithThePermissionOnAndroid8And12To14() = runTest {
        for (sdk in listOf(android8, android12, android13, android14)) {
            val phone = Phone(sdk, true, true)
            alert(phone).schedule(end, "Back Squat")
            assertEquals(listOf("exact ${end.toEpochMilliseconds()} Back Squat"), phone.calls, "Android API $sdk")
        }
    }

    @Test
    fun theUserReturnsWithThePermissionAndTheNextScheduleIsExact() = runTest {
        val phone = Phone(android14, true, false)
        val a = alert(phone)
        a.schedule(end, "Back Squat")
        phone.exact = true
        assertEquals(RestAlertState.Allowed, a.state())
        a.schedule(end, "Back Squat")
        assertTrue(phone.calls.last().startsWith("exact "))
    }

    @Test
    fun cancelRemovesTheAlarmAndTheShownAlert() = runTest {
        val phone = Phone(android14, true, true)
        alert(phone).cancel()
        assertEquals(listOf("cancelAlarm", "cancelShown"), phone.calls)
    }

    @Test
    fun settingsOpenTheExactAlarmPageOnlyWhenThatIsWhatIsMissing() = runTest {
        val late = Phone(android14, true, false)
        alert(late).openSettings()
        assertEquals(listOf("exactAlarmSettings"), late.calls)
        val refused = Phone(android13, false, false)
        alert(refused).openSettings()
        assertEquals(listOf("notificationSettings"), refused.calls)
    }

    @Test
    fun vibrateVibratesOnce() {
        val phone = Phone(android14, true, true)
        alert(phone).vibrate()
        assertEquals(listOf("vibrate"), phone.calls)
    }

    @Test
    fun theReceiverShowsOneAlertWhenTheAppIsNotOnScreenAndNotificationsAreAllowed() {
        val phone = Phone(android14, true, true)
        RestAlertDelivery(phone, { false }).deliver("Back Squat")
        assertEquals(listOf("show Back Squat"), phone.calls)
    }

    @Test
    fun theReceiverShowsNothingWhileTheAppIsOnScreenOrNotificationsAreOff() {
        val phone = Phone(android14, true, true)
        RestAlertDelivery(phone, { true }).deliver("Back Squat")
        phone.notifications = false
        RestAlertDelivery(phone, { false }).deliver("Back Squat")
        assertEquals(0, phone.shown)
    }
}

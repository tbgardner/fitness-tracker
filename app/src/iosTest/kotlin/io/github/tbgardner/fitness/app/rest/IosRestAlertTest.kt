@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The rest alert on iOS with a faked notification centre (PLAN-006/TASK-32, ARCH-006 D-4). */
class IosRestAlertTest {
    private class Request(val title: String, val body: String, val seconds: Double)

    private class FakeCenter(var status: NotificationAuthorization, val answer: Boolean = true) : NotificationCenter {
        val pending = mutableMapOf<String, Request>()
        val shown = mutableMapOf<String, Request>()
        var asked = 0
        var settingsOpened = 0
        var vibrations = 0

        override suspend fun authorization() = status

        override suspend fun requestAuthorization(): Boolean {
            asked++
            status = if (answer) NotificationAuthorization.Authorized else NotificationAuthorization.Denied
            return answer
        }

        // The same identifier replaces the request before, as the phone's centre does.
        override fun add(identifier: String, title: String, body: String, seconds: Double) {
            pending[identifier] = Request(title, body, seconds)
        }

        override fun removePending(identifier: String) {
            pending.remove(identifier)
        }

        override fun removeDelivered(identifier: String) {
            shown.remove(identifier)
        }

        override fun openSettings() {
            settingsOpened++
        }

        override fun vibrate() {
            vibrations++
        }

        /** The pending request fires: it moves to the shown ones. */
        fun fire(identifier: String) {
            pending.remove(identifier)?.let { shown[identifier] = it }
        }
    }

    private val now = Instant.fromEpochMilliseconds(1_800_000_000_000)

    private fun alert(center: FakeCenter) = IosRestAlert(center) { now }

    @Test
    fun stateFollowsThePhone() = runTest {
        assertEquals(RestAlertState.NotAsked, alert(FakeCenter(NotificationAuthorization.NotDetermined)).state())
        assertEquals(RestAlertState.Allowed, alert(FakeCenter(NotificationAuthorization.Authorized)).state())
        assertEquals(RestAlertState.Refused, alert(FakeCenter(NotificationAuthorization.Denied)).state())
    }

    @Test
    fun askShowsThePhonesQuestionOnceAndReturnsTheNewState() = runTest {
        val granted = FakeCenter(NotificationAuthorization.NotDetermined, answer = true)
        assertEquals(RestAlertState.Allowed, alert(granted).ask())
        val refused = FakeCenter(NotificationAuthorization.NotDetermined, answer = false)
        assertEquals(RestAlertState.Refused, alert(refused).ask())
        assertEquals(1, refused.asked)
        // A decided phone is not asked again.
        alert(refused).ask()
        assertEquals(1, refused.asked)
    }

    @Test
    fun scheduleReplacesTheAlertBefore() = runTest {
        val center = FakeCenter(NotificationAuthorization.Authorized)
        val alert = alert(center)
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 90_000), "Back Squat")
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 60_000), "Bench Press")
        assertEquals(setOf(REST_ALERT_IDENTIFIER), center.pending.keys)
        val request = center.pending.getValue(REST_ALERT_IDENTIFIER)
        assertEquals("Rest over", request.title)
        assertEquals("Bench Press", request.body)
        assertEquals(60.0, request.seconds)
    }

    @Test
    fun scheduleRemovesAShownAlertOfTheRestBefore() = runTest {
        val center = FakeCenter(NotificationAuthorization.Authorized)
        val alert = alert(center)
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 60_000), "Back Squat")
        center.fire(REST_ALERT_IDENTIFIER)
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 60_000), "Back Squat")
        assertTrue(center.shown.isEmpty())
        assertEquals(1, center.pending.size)
    }

    @Test
    fun aMomentThatHasPassedStillSchedulesAPositiveInterval() = runTest {
        val center = FakeCenter(NotificationAuthorization.Authorized)
        alert(center).schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() - 5_000), "Back Squat")
        assertEquals(1.0, center.pending.getValue(REST_ALERT_IDENTIFIER).seconds)
    }

    @Test
    fun cancelRemovesAPendingAndAShownAlert() = runTest {
        val center = FakeCenter(NotificationAuthorization.Authorized)
        val alert = alert(center)
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 60_000), "Back Squat")
        alert.cancel()
        assertTrue(center.pending.isEmpty())
        alert.schedule(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 60_000), "Back Squat")
        center.fire(REST_ALERT_IDENTIFIER)
        assertEquals(1, center.shown.size)
        alert.cancel()
        assertTrue(center.shown.isEmpty())
    }

    @Test
    fun openSettingsAndVibrateGoToThePhone() = runTest {
        val center = FakeCenter(NotificationAuthorization.Denied)
        val alert = alert(center)
        alert.openSettings()
        alert.vibrate()
        assertEquals(1, center.settingsOpened)
        assertEquals(1, center.vibrations)
    }

    @Test
    fun theDelegateShowsNothingWhileTheAppIsOnScreen() {
        assertEquals(0uL, RestAlertTapHandler(OpenWorkoutRequest()).presentationOptions())
    }

    @Test
    fun aTapOnTheRestAlertOpensTheWorkoutAlsoWhenItStartedTheApp() {
        val request = OpenWorkoutRequest()
        val handler = RestAlertTapHandler(request)
        // The app was started by the tap: nothing is shown yet, so the request waits.
        handler.onTap(REST_ALERT_IDENTIFIER)
        assertTrue(request.pending)
        request.consume()
        assertFalse(request.pending)
    }

    @Test
    fun aTapOnAnotherNotificationOpensNothing() {
        val request = OpenWorkoutRequest()
        RestAlertTapHandler(request).onTap("another")
        assertFalse(request.pending)
    }
}

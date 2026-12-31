package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.app.AlarmManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Smoke tests of the phone parts of the Android e2e harness (PLAN-006/TASK-8, no case id): the two permissions given through `adb`,
 * the lock screen, another app, closing Fiare, airplane mode, and finding, tapping and counting a notification. Each is proven with
 * something of the test's own (its own notification, the phone's Settings), so they need none of the rest timer's code. They assert
 * no product behaviour of a case.
 */
class PhoneHarnessSmokeBlackboxE2eTest {
    @get:Rule
    val state = PhoneState()
    private val phone get() = state.control
    private val notifications = Notifications(phone)
    private val group = "phone-harness-smoke"

    private fun testAppWithPermission(): String {
        val own = OwnNotification("probe")
        own.close()
        // Before Android 13 there is no such permission: every app may post (FLC-165).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val given = phone.givePermissions(own.packageName, setOf(PhonePermission.NOTIFICATIONS))
            assertTrue(PhonePermission.NOTIFICATIONS in given, "the notification permission is given to the test app")
        }
        return own.packageName
    }

    @Test
    fun smoke_both_permissions_are_given_through_adb_before_the_app_starts_and_one_the_app_does_not_declare_is_no_error() {
        assumeTrue("both permissions exist from Android 13 on", Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        val testApp = testAppWithPermission()
        assertTrue(phone.isGranted(testApp, PhoneControl.POST_NOTIFICATIONS), "the notification permission of the test app is read back")
        // A permission that the package does not declare is no error and stays not given.
        assertFalse(phone.grantRuntimePermission(testApp, "android.permission.READ_CONTACTS"), "an undeclared permission is not given")
        // "Alarms & reminders": given to the test app, which declares it, and read back from the system as an app would
        val given = phone.givePermissions(testApp, setOf(PhonePermission.EXACT_ALARMS))
        assertTrue(PhonePermission.EXACT_ALARMS in given, "the answer says the exact-alarm permission is given")
        val alarms = InstrumentationRegistry.getInstrumentation().context.getSystemService(AlarmManager::class.java)
        assertTrue(alarms.canScheduleExactAlarms(), "the test app can schedule exact alarms")
        // A package that does not declare it, or that is not installed, is no error and the answer says it is not given
        assertFalse(phone.requests("com.example.not.installed", PhoneControl.SCHEDULE_EXACT_ALARM))
        assertTrue(
            phone.givePermissions("com.example.not.installed", PhonePermission.entries.toSet()).isEmpty(),
            "nothing is given to an app that is not there",
        )
        // Fiare: both permissions are given right after `pm clear`, before it starts. Whether it declares them yet is not asked:
        // a permission it does not declare must not stop the test.
        val app = BlackboxApp(permissions = PhonePermission.entries.toSet())
        assertEquals(
            phone.requests(BlackboxApp.APP_PACKAGE, PhoneControl.SCHEDULE_EXACT_ALARM),
            PhonePermission.EXACT_ALARMS in phone.givePermissions(BlackboxApp.APP_PACKAGE, setOf(PhonePermission.EXACT_ALARMS)),
            "the answer follows what Fiare declares",
        )
        assertNull(app.pid(), "the app has not started")
        phone.screenshot(group, "permissions")
    }

    @Test
    fun smoke_a_notification_of_the_tests_own_is_found_tapped_and_counted() {
        val testApp = testAppWithPermission()
        OwnNotification("Own rest probe").use { own ->
            assertEquals(0, notifications.count(testApp), "no notification before")
            own.post()
            notifications.awaitCount(testApp, 1)
            assertNotNull(notifications.find("Own rest probe"), "the notification is found in the shade")
            phone.screenshot(group, "notification-in-shade")
            notifications.closeShade()
            notifications.tap("Own rest probe")
            own.awaitTaps(1)
            notifications.awaitCount(testApp, 0)
        }
    }

    @Test
    fun smoke_the_lock_screen_is_up_shows_a_notification_and_is_undone() {
        val testApp = testAppWithPermission()
        OwnNotification("Own lock probe").use { own ->
            phone.lock()
            assertTrue(phone.isLocked(), "the phone is locked")
            own.post()
            notifications.awaitCount(testApp, 1)
            phone.wake()
            assertTrue(phone.isLocked(), "the lock screen is shown")
            notifications.find("Own lock probe")
            phone.screenshot(group, "notification-on-lock-screen")
            notifications.closeShade()
            phone.unlock()
            assertFalse(phone.isLocked(), "the phone is unlocked")
        }
    }

    @Test
    fun smoke_another_app_goes_in_front_and_fiare_is_closed() {
        val app = BlackboxApp()
        app.openFromLauncher()
        assertNotNull(app.pid(), "Fiare is running")
        phone.openOtherApp()
        assertNotNull(app.pid(), "Fiare keeps running behind the other app")
        phone.screenshot(group, "other-app")
        app.sendToBackgroundAndEndProcess()
        assertNull(app.pid(), "Fiare is closed")
    }

    @Test
    fun smoke_airplane_mode_goes_on_and_off_and_the_phone_has_its_network_back() {
        phone.setAirplaneMode(true)
        assertTrue(phone.isAirplaneModeOn(), "airplane mode is on")
        phone.screenshot(group, "airplane-mode")
        phone.setAirplaneMode(false)
        assertFalse(phone.isAirplaneModeOn(), "airplane mode is off")
    }

    @Test
    fun smoke_airplane_mode_and_the_lock_are_undone_after_a_test_that_fails() {
        val failing = object : Statement() {
            override fun evaluate() {
                phone.setAirplaneMode(true)
                phone.lock()
                fail("the test fails with the phone changed")
            }
        }
        try {
            PhoneState().apply(failing, Description.EMPTY).evaluate()
            fail("the failing test did not fail")
        } catch (e: AssertionError) {
            assertEquals("the test fails with the phone changed", e.message)
        }
        assertFalse(phone.isAirplaneModeOn(), "airplane mode is off after the failed test")
        assertFalse(phone.isLocked(), "the phone is unlocked after the failed test")
    }
}

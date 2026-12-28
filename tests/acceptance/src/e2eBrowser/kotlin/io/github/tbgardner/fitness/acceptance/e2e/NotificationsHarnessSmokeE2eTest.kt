package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.allowNotifications
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.notificationPermission
import io.github.tbgardner.fitness.acceptance.e2e.support.recordNotifications
import io.github.tbgardner.fitness.acceptance.e2e.support.showOwnNotification
import io.github.tbgardner.fitness.acceptance.e2e.support.stayInOtherTab
import io.github.tbgardner.fitness.acceptance.helper.HelperRestSettings
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Smoke tests of the browser parts of the rest timer's e2e harness (PLAN-006/TASK-8, no case id): the record of requests for
 * notifications and of notifications shown, with a notification of the test's own; another tab for a while; and the rest settings set
 * through the API with a rest time of 0:15. They prove the level reaches the app and the helper; they assert no product behaviour of a
 * case. The web app's address is DevStack.WEB_APP_URL, which the visitor opens.
 */
class NotificationsHarnessSmokeE2eTest {
    @Test
    fun `smoke the browser records a request for notifications and a notification of the tests own`() =
        e2eTest("harness-smoke-notifications") { _, newVisitor ->
            val visitor = newVisitor("harness-smoke-notifications")
            val record = visitor.recordNotifications()
            visitor.seeLoginScreen()
            assertEquals(0, record.permissionRequests(), "no request for notifications was made by the app on its first screen")

            // The permission is given, and a request of the test's own is recorded and answered by the browser as before
            visitor.allowNotifications()
            assertEquals("granted", visitor.page.evaluate("Notification.requestPermission()"), "the browser answers the request")
            assertEquals(1, record.permissionRequests(), "the request for the notification permission is recorded")
            assertEquals("granted", visitor.notificationPermission(), "the permission is given")
            visitor.showOwnNotification("Own rest probe")
            assertEquals(listOf("Own rest probe"), record.shownTitles(), "the notification of the test's own is recorded")
            visitor.screenshot("notification-recorded")
        }

    @Test
    fun `smoke the visitor stays in another tab for a while and the web app is in front again`() =
        e2eTest("harness-smoke-other-tab") { _, newVisitor ->
            val visitor = newVisitor("harness-smoke-other-tab")
            visitor.seeLoginScreen()
            val before = System.currentTimeMillis()

            visitor.stayInOtherTab(2_000)

            assertTrue(System.currentTimeMillis() - before >= 2_000, "the visitor stayed away for 2 s")
            assertEquals("visible", visitor.page.evaluate("document.visibilityState"), "the web app's tab is shown again")
            visitor.seeLoginScreen()
            visitor.screenshot("back-from-other-tab")
        }

    @Test
    fun `smoke a rest time of 15 seconds is set through the API for a fixed account`() =
        e2eTest("harness-smoke-rest-settings") { accounts, newVisitor ->
            val visitor = newVisitor("harness-smoke-rest-settings")
            val email = accounts.fixedEmail("smoke-rest@example.com")
            accounts.prepareFixed(email, "Lift2026")

            val kept = runBlocking { accounts.helper.setRestTime(email, "Lift2026", "back-squat", 15) }
            assertEquals(15, kept.ownSeconds, "the rest time of Back Squat the API kept")

            val timerOn = runBlocking { accounts.helper.setRestSettings(email, "Lift2026", HelperRestSettings(timerOn = true)) }
            assertTrue(timerOn.timerOn, "the rest timer is on")
            visitor.screenshot("rest-time-set")
        }
}

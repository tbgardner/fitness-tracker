package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.continueWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logInWithRestTimerOn
import io.github.tbgardner.fitness.acceptance.e2e.support.recordNotifications
import io.github.tbgardner.fitness.acceptance.e2e.support.restTimeLeftSeconds
import io.github.tbgardner.fitness.acceptance.e2e.support.seeRestOverWithin
import io.github.tbgardner.fitness.acceptance.e2e.support.sleepUntil
import io.github.tbgardner.fitness.acceptance.e2e.support.startRest
import io.github.tbgardner.fitness.acceptance.e2e.support.stayInOtherTab
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Coming back to the web app during a rest (TST-006 level: e2e, the full web app against dev, on the browser's real clock):
 * the browser row of TC-3.6.2 (CP-006/US-3.AC-6) and TC-5.5.1 (CP-006/US-5.AC-5). Each test uses a fixed account with the rest timer
 * on, set through the API, and no sign-up (FLC-046). Back Squat has a rest time of 3:00 in the catalogue; the rests of 1:00 and 0:15 are
 * its own rest times, set through the API. The web has no rest alert, so the notification permission is never given.
 */
class RestComeBackE2eTest {
    private val password = "Lift2026"
    private val exercise = "Back Squat"

    private fun assertAbout(expected: Int, tolerance: Int, left: Int, what: String) =
        assertTrue(left in (expected - tolerance)..(expected + tolerance), "$what: $left s left instead of $expected ± $tolerance")

    @Test
    fun `tst_006_tc_3_6_2 after the tab is closed 10 seconds into the rest and opened 20 seconds later the rest runs with 2 30 left`() =
        e2eTest("TC-3.6.2") { accounts, newVisitor ->
            // Given a current workout with a rest of 3:00 in the web app
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-3.6.2-web")
            visitor.logInWithRestTimerOn(accounts, email, password)
            val start = visitor.startRest(exercise, 5, "100")
            visitor.restTimeLeftSeconds() // the rest row is shown
            visitor.screenshot("rest-started")

            // When the user closes it 10 seconds after the rest started and opens the workout again 20 seconds later
            sleepUntil(start + CLOSE_AFTER_MS)
            visitor.closeTab()
            sleepUntil(start + OPEN_AT_MS)
            visitor.openAppInNewTab() // the login is remembered: the app opens signed in
            visitor.seeSignedIn()
            visitor.continueWorkout()

            // Then the rest is running with 2:30 left (± 5 seconds for the run)
            assertAbout(150, 5, visitor.restTimeLeftSeconds(), "the rest after the workout was opened again")
            visitor.screenshot("rest-running")
        }

    private fun otherTabCase(restSeconds: Int, rest: String, checkCountdown: (Visitor) -> Unit) =
        e2eTest("TC-5.5.1") { accounts, newVisitor ->
            // Given the web app in a browser with a rest of the time shown running
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-5.5.1-${rest.replace(':', '-')}")
            val record = visitor.recordNotifications()
            visitor.logInWithRestTimerOn(accounts, email, password, restSeconds)
            val start = visitor.startRest(exercise, 5, "100")
            visitor.restTimeLeftSeconds()
            visitor.screenshot("rest-running")

            // When the user turns to another tab for 20 seconds and returns (counted from the start of the rest, as the steps above take time)
            visitor.stayInOtherTab((start + AWAY_MS - System.currentTimeMillis()).coerceAtLeast(0))

            // Then no notification was asked for or shown, and the countdown is as shown (± 3 seconds for the run)
            assertEquals(0, record.permissionRequests(), "no notification was asked for")
            assertEquals(emptyList(), record.shownTitles(), "no notification was shown")
            checkCountdown(visitor)
            visitor.screenshot("back-from-other-tab")
        }

    @Test
    fun `tst_006_tc_5_5_1 after another tab for 20 seconds a rest of 1 00 shows 0 40 left and no notification was asked for or shown`() =
        otherTabCase(60, "1:00") { visitor -> assertAbout(40, 3, visitor.restTimeLeftSeconds(), "the rest of 1:00") }

    @Test
    fun `tst_006_tc_5_5_1 after another tab for 20 seconds a rest of 0 15 shows Rest over and no notification was asked for or shown`() =
        otherTabCase(15, "0:15") { visitor -> visitor.seeRestOverWithin(3_000) }

    private companion object {
        const val AWAY_MS = 20_000L

        /** The tab is closed 10 s into the rest, and opened 20 s after that, less the 5 s that opening, logging in and the workout take. */
        const val CLOSE_AFTER_MS = 10_000L
        const val OPEN_AT_MS = 25_000L
    }
}

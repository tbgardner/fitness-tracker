package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarMonth
import org.junit.Test

/**
 * Smoke test of the close-and-come-back steps of the browser e2e harness (PLAN-005/TASK-7, no case id): the tab is closed, the web
 * app is opened in a new tab, the user logs in again to the same fixed account (the session ends with the tab, ARCH-005 D-5) and
 * finds the calendar. It asserts no product behaviour of a case.
 */
class DraftHarnessSmokeE2eTest {
    @Test
    fun `smoke the browser harness closes the tab, logs in again to the same account and finds the calendar`() =
        e2eTest("draft-harness-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("draft-harness-smoke")
            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeCalendarMonth()

            visitor.closeTabAndLogInAgain(email, "Lift2026")

            visitor.seeCalendarMonth()
            visitor.screenshot("calendar-after-reopen")
        }
}

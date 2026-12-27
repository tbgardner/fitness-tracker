package io.github.tbgardner.fitness.acceptance.e2e.android

import org.junit.Rule
import org.junit.Test

/**
 * Smoke test of the close-and-come-back steps of the Android e2e harness (PLAN-005/TASK-7, no case id): the app is closed and
 * opened again, and the calendar is found. The app keeps its session in a private file, so no new log-in is needed. It asserts no
 * product behaviour of a case.
 */
class DraftHarnessSmokeE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    @Test
    fun smoke_theAndroidHarnessClosesAndOpensTheAppAndFindsTheCalendar() {
        TestAccount.fixed("smoke@example.com", "Lift2026", "DraftHarnessSmokeE2eTest.smoke").use { account ->
            AndroidApp(rule).use { app ->
                app.open()
                app.assertLoginScreenShown()
                app.logIn(account.email, account.password)
                app.assertLoggedIn()
                app.seeCalendarMonth()

                app.closeAndOpen()

                app.assertLoggedIn()
                app.seeCalendarMonth()
                app.screenshot("draft-harness-smoke", "android-calendar-after-reopen")
            }
        }
    }
}

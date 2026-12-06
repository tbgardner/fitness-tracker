package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import org.junit.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * TC-1.6.2, the Android row "the OS ends the app in the background and the user opens it again" (TST-001 level: e2e). The
 * test runs in its own process, so it can end the app's process and keep running (FLC-002, PLAN-001/TASK-16 Q-TASK-16-3).
 */
class VerifyYourEmailBlackboxE2eTest {
    @Test
    fun tc_1_6_2_verifyYourEmailAfterTheOsEndsTheAppInTheBackgroundVerifiesAndTheUserLogsIn() {
        TestAccount("restart.user@example.com", "Lift2026").use { account ->
            val app = BlackboxApp()
            // Given a visitor who signed up in the app as restart.user@example.com with password Lift2026, followed by
            // the app restart: the OS ends the app in the background and the user opens it again
            app.openFromLauncher()
            app.signUp(account.email, account.password)
            val code = account.awaitNewestCode(null)
            val pidBefore = assertNotNull(app.pid(), "the app is running before")
            app.sendToBackgroundAndEndProcess()
            app.openFromLauncher()
            assertNotEquals(pidBefore, assertNotNull(app.pid(), "the app is running after"), "the app's process id differs")

            account.assertStatus(AccountStatus.PENDING, "before: the account is pending")

            // When on the login screen they choose "Verify your email" and enter the email and the 6-digit code sent to it
            app.assertLoginScreenShown()
            app.chooseVerifyYourEmail()
            app.enterEmailAndCode(account.email, code.code)

            // Then the login screen is shown with the text and accessibility label of auth_info_verified_log_in,
            app.assertMessage(app.message("auth_info_verified_log_in"))
            app.screenshot("TC-1.6.2", "android-os-ends-app")
            // the user is not logged in,
            app.assertLoginScreenShown()
            app.assertNotLoggedIn()
            account.assertStatus(AccountStatus.VERIFIED, "the account is verified")
            // and logging in with restart.user@example.com and Lift2026 then works
            app.logIn(account.email, account.password)
            app.assertLoggedIn()
        }
    }
}

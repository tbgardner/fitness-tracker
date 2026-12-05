package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import org.junit.Rule
import org.junit.Test

/** The Android client's rows of TC-1.6.2 and TC-1.13.2 (TST-001 levels: e2e), the full app on the emulator against dev. */
class VerifyYourEmailE2eTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    // The row "Android: the OS ends the app in the background and the user opens it again" is not in this test: ending the
    // process (with its saved state restored on the next start) can't be done from inside the instrumented process, and an
    // activity destroyed in the same process is not that row. See PLAN-001/TASK-16 Q-TASK-16-3.
    private enum class Restart(val label: String) {
        CloseAndOpen("the user closes the app and opens it again"),
    }

    @Test
    fun tc_1_6_2_verifyYourEmailAfterAnAppRestartVerifiesAndTheUserLogsIn() {
        Restart.entries.forEach { restart ->
            TestAccount("restart.user@example.com", "Lift2026").use { account ->
                AndroidApp(rule).use { app ->
                    // Given a visitor who signed up in the app as restart.user@example.com with password Lift2026, followed by
                    // the app restart in the table
                    app.open()
                    app.signUp(account.email, account.password)
                    val code = account.awaitNewestCode(null)
                    when (restart) {
                        Restart.CloseAndOpen -> app.closeAndOpen()
                    }

                    account.assertStatus(AccountStatus.PENDING, "before: the account is pending")

                    // When on the login screen they choose "Verify your email" and enter the email and the 6-digit code sent to it
                    app.assertLoginScreenShown()
                    app.chooseVerifyYourEmail()
                    app.enterEmailAndCode(account.email, code.code)

                    // Then the login screen is shown with the text and accessibility label of auth_info_verified_log_in,
                    app.assertMessage(Messages.verifiedLogIn)
                    app.screenshot("TC-1.6.2", "android-" + restart.name)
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
    }

    @Test
    fun tc_1_13_2_newestCodeAfterANewCodeVerifiesAndLogsTheUserIn() {
        TestAccount("again.user@example.com", "Lift2026").use { account ->
            AndroidApp(rule).use { app ->
                // Given a visitor who has just signed up in the app as again.user@example.com with password Lift2026, no app
                // restart since sign-up, and who chose auth_action_send_new_code on the code entry shown after sign-up
                app.open()
                app.signUp(account.email, account.password)
                val first = account.awaitNewestCode(null)
                app.press(Messages.sendNewCode)

                account.assertStatus(AccountStatus.PENDING, "before: the account is pending")

                // When they enter the newest 6-digit code sent to again.user@example.com on that code entry
                val newest = account.awaitNewestCode(first)
                app.enterCode(newest.code)

                // Then the account is verified and the user is logged in
                app.assertLoggedIn()
                account.assertStatus(AccountStatus.VERIFIED, "the account is verified")
                app.screenshot("TC-1.13.2", "android")
            }
        }
    }
}

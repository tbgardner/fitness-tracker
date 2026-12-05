@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_info_verified_log_in
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** The iOS client's rows of TC-1.6.2 and TC-1.13.2 (TST-001 levels: e2e), the full app on the iOS simulator against dev (nightly). */
class VerifyYourEmailE2eTest {
    @Test
    fun tc_1_6_2_verifyYourEmailAfterAnAppRestartVerifiesAndTheUserLogsIn() = runComposeUiTest {
        // The row "iOS: the user closes the app and opens it again"
        withAccount("restart.user@example.com", "Lift2026") { account ->
            // Given a visitor who signed up in the app as restart.user@example.com with password Lift2026, followed by the
            // user closing the app and opening it again
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            val code = account.awaitNewestCode(null)
            app.open()

            account.assertStatus(AccountStatus.PENDING, "before: the account is pending")

            // When on the login screen they choose "Verify your email" and enter the email and the 6-digit code sent to it
            app.assertLoginScreenShown()
            app.chooseVerifyYourEmail()
            app.enterEmailAndCode(account.email, code.code)

            // Then the login screen is shown with the text and accessibility label of auth_info_verified_log_in,
            app.assertMessage(getString(Res.string.auth_info_verified_log_in))
            app.screenshot("TC-1.6.2", "ios-close-and-open")
            // the user is not logged in,
            app.assertLoginScreenShown()
            app.assertNotLoggedIn()
            account.assertStatus(AccountStatus.VERIFIED, "the account is verified")
            // and logging in with restart.user@example.com and Lift2026 then works
            app.logIn(account.email, account.password)
            app.assertLoggedIn()
        }
    }

    @Test
    fun tc_1_13_2_newestCodeAfterANewCodeVerifiesAndLogsTheUserIn() = runComposeUiTest {
        withAccount("again.user@example.com", "Lift2026") { account ->
            // Given a visitor who has just signed up in the app as again.user@example.com with password Lift2026, no app
            // restart since sign-up, and who chose auth_action_send_new_code on the code entry shown after sign-up
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            val first = account.awaitNewestCode(null)
            app.press(getString(Res.string.auth_action_send_new_code))

            account.assertStatus(AccountStatus.PENDING, "before: the account is pending")

            // When they enter the newest 6-digit code sent to again.user@example.com on that code entry
            val newest = account.awaitNewestCode(first)
            app.enterCode(newest.code)

            // Then the account is verified and the user is logged in
            app.assertLoggedIn()
            account.assertStatus(AccountStatus.VERIFIED, "the account is verified")
            app.screenshot("TC-1.13.2", "ios")
        }
    }
}

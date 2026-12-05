@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.verify

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AppHost
import io.github.tbgardner.fitness.acceptance.ui.support.ScreenText
import io.github.tbgardner.fitness.acceptance.ui.support.ScriptedCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotLoggedIn
import io.github.tbgardner.fitness.acceptance.ui.support.chooseVerifyYourEmail
import io.github.tbgardner.fitness.acceptance.ui.support.enterCode
import io.github.tbgardner.fitness.acceptance.ui.support.enterEmailAndCode
import io.github.tbgardner.fitness.acceptance.ui.support.press
import io.github.tbgardner.fitness.acceptance.ui.support.signUpAndOpenCodeEntry
import io.github.tbgardner.fitness.acceptance.ui.support.type
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMessage
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_error_too_many_attempts
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** TC-1.11.4: too many attempts on the code entry after sign-up and in "Verify your email" (SPEC-001/US-1.AC-11), ui level. */
class TooManyAttemptsUiTest {
    private val busy = "busy.user@example.com"

    private enum class Row(val screen: String, val action: String) {
        SignUpEnter("code entry shown after sign-up", "enters a code"),
        SignUpNew("code entry shown after sign-up", "asks for a new code"),
        VerifyEnter("\"Verify your email\"", "enters the email and a code"),
        VerifyNew("\"Verify your email\"", "asks for a new code"),
    }

    @Test
    fun tc_1_11_4_tooManyAttemptsShowsTheTooManyAttemptsError() = runComposeUiTest {
        val host = AppHost(this)
        val tooMany = getString(Res.string.auth_error_too_many_attempts)
        val sendNewCode = getString(Res.string.auth_action_send_new_code)

        Row.entries.forEach { row ->
            // Given the screen in the table, with busy.user@example.com
            val fake =
                ScriptedCognitoClient().apply {
                    onSignUp = { AuthResult.Success(AuthSuccess.PendingVerification) }
                    onConfirmSignUpAndSignIn = { AuthResult.Failure(AuthError.TooManyAttempts) }
                    onConfirmSignUp = { AuthResult.Failure(AuthError.TooManyAttempts) }
                    onResendCode = { AuthResult.Failure(AuthError.TooManyAttempts) }
                }
            host.start(fake)
            if (row.screen.startsWith("code entry")) signUpAndOpenCodeEntry(busy, "Lift2026") else chooseVerifyYourEmail()

            // When the user does the action in the table and it is refused for too many attempts
            when (row) {
                Row.SignUpEnter -> enterCode("123456")
                Row.VerifyEnter -> enterEmailAndCode(busy, "123456")
                Row.SignUpNew, Row.VerifyNew -> {
                    if (row == Row.VerifyNew) {
                        type(ScreenText.EMAIL_FIELD, busy)
                    }
                    press(sendNewCode)
                }
            }

            // Then the text and accessibility label of auth_error_too_many_attempts are shown, and the user is not logged in
            waitForMessage(tooMany)
            assertNotLoggedIn(fake)
        }
    }
}

package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoSignedInScreen
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.startApp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_too_many_attempts
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals

/** The password-reset screens refused for too many attempts (SPEC-001/US-2.AC-8), with faked clients (TST-001 levels: ui). */
@OptIn(ExperimentalTestApi::class)
class PasswordResetUiTest {
    // TC-2.8.3 has two example rows: one test per row, each named after the case (a row is a fresh app).
    @Test
    fun `tc_2_8_3 asking for a reset code is refused for too many attempts`() = resetRow(askForCode = true)

    @Test
    fun `tc_2_8_3 entering a reset code with the new password is refused for too many attempts`() = resetRow(askForCode = false)

    private fun resetRow(askForCode: Boolean) = runComposeUiTest {
        // Given the password-reset screens with verified.user@example.com
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        click(AuthTexts.FORGOT_PASSWORD)
        enter(AuthTexts.EMAIL, "verified.user@example.com")

        // When the user does the action of the row and it is refused for too many attempts
        if (askForCode) {
            cognito.startPasswordResetResult = AuthResult.Failure(AuthError.TooManyAttempts)
            click(AuthTexts.SEND_RESET_CODE)
            assertEquals(1, cognito.callsOf("startPasswordReset").size, "asks for a reset code")
        } else {
            click(AuthTexts.SEND_RESET_CODE)
            cognito.confirmPasswordResetResult = AuthResult.Failure(AuthError.TooManyAttempts)
            enter(AuthTexts.CODE, "123456")
            enter(AuthTexts.NEW_PASSWORD, "Squat2027")
            click(AuthTexts.CHANGE_PASSWORD)
            assertEquals(1, cognito.callsOf("confirmPasswordReset").size, "enters a reset code with the new password")
            assertEquals("Squat2027", cognito.callsOf("confirmPasswordReset").single().password, "the new password Squat2027")
        }

        // Then auth_error_too_many_attempts is shown as text and accessibility label, and the visitor is not logged in
        assertMessageShown(Res.string.auth_error_too_many_attempts)
        assertEquals(SessionState.SignedOut, cognito.session.value, "the visitor is not logged in")
        assertNoSignedInScreen()
        api.close()
    }
}

package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageNotShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoSignedInScreen
import io.github.tbgardner.fitness.acceptance.ui.support.button
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.startApp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_invalid_credentials
import io.github.tbgardner.fitness.app.resources.auth_error_too_many_attempts
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals

/** Refused logins (SPEC-001/US-2.AC-2, AC-6, AC-7), on the shared screens with faked clients (TST-001 levels: ui). */
@OptIn(ExperimentalTestApi::class)
class LoginUiTest {
    @Test
    fun `tc_2_2_2 refused login shows the one generic error`() = runComposeUiTest {
        // Given the login screen with user@example.com and a password entered
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        enter(AuthTexts.EMAIL, "user@example.com")
        enter(AuthTexts.PASSWORD, "Lift2026")

        // When the login is refused with the generic login error
        cognito.signInResult = AuthResult.Failure(AuthError.InvalidCredentials)
        click(AuthTexts.LOG_IN)

        // Then auth_error_invalid_credentials is shown as text and accessibility label, and the user is not logged in
        assertEquals(1, cognito.callsOf("signIn").size, "the login was tried")
        assertMessageShown(Res.string.auth_error_invalid_credentials)
        assertEquals(SessionState.SignedOut, cognito.session.value, "the user is not logged in")
        button(AuthTexts.LOG_IN).assertExists("the login screen is still shown")
        assertNoSignedInScreen()
        api.close()
    }

    @Test
    fun `tc_2_7_3 login refused for too many attempts shows the too-many-attempts error`() = runComposeUiTest {
        // Given the login screen with verified.user@example.com and a password entered
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        enter(AuthTexts.EMAIL, "verified.user@example.com")
        enter(AuthTexts.PASSWORD, "Lift2026")

        // When the login is refused for too many attempts
        cognito.signInResult = AuthResult.Failure(AuthError.TooManyAttempts)
        click(AuthTexts.LOG_IN)

        // Then auth_error_too_many_attempts is shown (not auth_error_invalid_credentials) and the visitor is not logged in
        assertEquals(1, cognito.callsOf("signIn").size, "the login was tried")
        assertMessageShown(Res.string.auth_error_too_many_attempts)
        assertMessageNotShown(Res.string.auth_error_invalid_credentials)
        assertEquals(SessionState.SignedOut, cognito.session.value, "the visitor is not logged in")
        button(AuthTexts.LOG_IN).assertExists("the login screen is still shown")
        assertNoSignedInScreen()
        api.close()
    }
}

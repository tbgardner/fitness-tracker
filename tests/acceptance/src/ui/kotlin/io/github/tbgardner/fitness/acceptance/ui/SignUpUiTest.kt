package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageNotShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertPrivacyCheckboxHighlighted
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.fillSignUp
import io.github.tbgardner.fitness.acceptance.ui.support.startApp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_password_rule
import kotlin.test.Test
import kotlin.test.assertEquals

/** The sign-up form (SPEC-001/US-1.AC-2, AC-4), on the shared screens with faked clients (TST-001 levels: ui). */
@OptIn(ExperimentalTestApi::class)
class SignUpUiTest {
    @Test
    fun `tc_1_2_1 sign-up without the privacy notice is blocked and the checkbox is highlighted`() = runComposeUiTest {
        // Given the sign-up form filled with a valid email and password
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        fillSignUp("new.user@example.com", "Lift2026", acceptPrivacyNotice = false)

        // When the visitor submits without ticking the privacy notice
        click(AuthTexts.SIGN_UP)

        // Then sign-up is blocked, the checkbox is highlighted and no account is created
        assertEquals(0, cognito.callsOf("signUp").size, "no account is created")
        assertPrivacyCheckboxHighlighted()
        api.close()
    }

    // TC-1.4.1 has four example rows: one test per row, each named after the case (a row is a fresh app).
    @Test
    fun `tc_1_4_1 password Lift202 is blocked (7 characters)`() = passwordRow("Lift202", accepted = false)

    @Test
    fun `tc_1_4_1 password Lift2026 is accepted (8 characters, letter and digit)`() = passwordRow("Lift2026", accepted = true)

    @Test
    fun `tc_1_4_1 password liftingg is blocked (no digit)`() = passwordRow("liftingg", accepted = false)

    @Test
    fun `tc_1_4_1 password 12345678 is blocked (no letter)`() = passwordRow("12345678", accepted = false)

    private fun passwordRow(password: String, accepted: Boolean) = runComposeUiTest {
        // Given the sign-up form
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        fillSignUp("new.user@example.com", password, acceptPrivacyNotice = true)

        // When the visitor submits the password
        click(AuthTexts.SIGN_UP)

        // Then the outcome matches the table; when blocked, the text and accessibility label of auth_error_password_rule are shown
        if (accepted) {
            assertEquals(1, cognito.callsOf("signUp").size, "accepted")
            assertEquals(password, cognito.callsOf("signUp").single().password, "accepted")
            assertMessageNotShown(Res.string.auth_error_password_rule)
        } else {
            assertEquals(0, cognito.callsOf("signUp").size, "blocked")
            assertMessageShown(Res.string.auth_error_password_rule)
        }
        api.close()
    }
}

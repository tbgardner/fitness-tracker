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

    @Test
    fun `tc_1_4_1 password rule boundary`() {
        // The examples of TC-1.4.1: each password in a fresh app.
        listOf(
            Triple("Lift202", false, "7 characters"),
            Triple("Lift2026", true, "8 characters, letter and digit"),
            Triple("liftingg", false, "no digit"),
            Triple("12345678", false, "no letter"),
        ).forEach { (password, accepted, why) -> passwordRow(password, accepted, why) }
    }

    private fun passwordRow(password: String, accepted: Boolean, why: String) = runComposeUiTest {
        // Given the sign-up form
        val cognito = FakeCognitoClient()
        val api = startApp(cognito)
        fillSignUp("new.user@example.com", password, acceptPrivacyNotice = true)

        // When the visitor submits the password
        click(AuthTexts.SIGN_UP)

        // Then the outcome matches the table; when blocked, the text and accessibility label of auth_error_password_rule are shown
        if (accepted) {
            assertEquals(1, cognito.callsOf("signUp").size, "accepted ($why)")
            assertEquals(password, cognito.callsOf("signUp").single().password, "accepted ($why)")
            assertMessageNotShown(Res.string.auth_error_password_rule)
        } else {
            assertEquals(0, cognito.callsOf("signUp").size, "blocked ($why)")
            assertMessageShown(Res.string.auth_error_password_rule)
        }
        api.close()
    }
}

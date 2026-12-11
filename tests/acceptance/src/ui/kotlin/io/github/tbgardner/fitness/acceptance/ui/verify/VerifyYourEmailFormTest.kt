@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.verify

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AppHost
import io.github.tbgardner.fitness.acceptance.ui.support.ScreenText
import io.github.tbgardner.fitness.acceptance.ui.support.ScriptedCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.assertFormOpen
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoMessage
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotLoggedIn
import io.github.tbgardner.fitness.acceptance.ui.support.chooseVerifyYourEmail
import io.github.tbgardner.fitness.acceptance.ui.support.enterEmailAndCode
import io.github.tbgardner.fitness.acceptance.ui.support.press
import io.github.tbgardner.fitness.acceptance.ui.support.type
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMessage
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_error_invalid_code
import io.github.tbgardner.fitness.app.resources.auth_info_code_sent
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The "Verify your email" form on the login screen (SPEC-001/US-1.AC-7 … AC-10), on the app root with the COMP-1 Cognito client
 * faked by its public results (TST-001 levels: ui). Messages are checked by the value of their string resource (DES-001 §3.1).
 */
class VerifyYourEmailFormTest {
    @Test
    fun tc_1_7_1_verifyYourEmailAsksForEmailAndCodeAndOffersANewCode() = runComposeUiTest {
        // Given the login screen
        val app = AppHost(this)
        app.start(ScriptedCognitoClient())
        val sendNewCode = getString(Res.string.auth_action_send_new_code)

        // When the user chooses "Verify your email"
        chooseVerifyYourEmail()

        // Then a form asks for the email and the 6-digit code
        onNode(hasSetTextAction() and hasText(ScreenText.EMAIL_FIELD)).assertExists()
        onNode(hasSetTextAction() and hasText(ScreenText.CODE_FIELD)).assertExists()
        // and offers to send a new code with the text and accessibility label of auth_action_send_new_code
        waitForMessage(sendNewCode)
    }

    @Test
    fun tc_1_8_4_everyNewCodeRequestShowsTheSameConfirmation() = runComposeUiTest {
        val host = AppHost(this)
        val codeSent = getString(Res.string.auth_info_code_sent)
        val sendNewCode = getString(Res.string.auth_action_send_new_code)

        // When the user asks for a new code for pending.user@example.com, then for verified.user@example.com, then for
        // nobody@example.com, and each request is accepted
        listOf("pending.user@example.com", "verified.user@example.com", "nobody@example.com").forEach { email ->
            // Given the "Verify your email" form (a fresh form for each email, so that a confirmation left on screen by an
            // earlier request can't stand for this one)
            val fake = ScriptedCognitoClient().apply { onResendCode = { AuthResult.Success(AuthSuccess.CodeSent) } }
            host.start(fake)
            chooseVerifyYourEmail()
            assertNoMessage(codeSent)
            type(ScreenText.EMAIL_FIELD, email)
            press(sendNewCode)
            assertEquals(email, fake.lastEmail("resendCode"), "$email: the request was made for the entered email")

            // Then each time the confirmation shown has the text and accessibility label of auth_info_code_sent
            waitForMessage(codeSent)
        }
    }

    @Test
    fun tc_1_9_2_wrongCodeShowsTheWrongCodeErrorAndKeepsTheFormOpen() = runComposeUiTest {
        // Given the "Verify your email" form with pending.user@example.com and code 000000 entered
        val fake = ScriptedCognitoClient().apply { onConfirmSignUp = { AuthResult.Failure(AuthError.InvalidCode) } }
        AppHost(this).start(fake)
        val invalidCode = getString(Res.string.auth_error_invalid_code)
        chooseVerifyYourEmail()

        // When the code is rejected as wrong
        enterEmailAndCode("pending.user@example.com", "000000")

        // Then the text and accessibility label of auth_error_invalid_code are shown,
        waitForMessage(invalidCode)
        // the form stays open
        assertFormOpen(ScreenText.EMAIL_FIELD, ScreenText.CODE_FIELD)
        // and the user is not logged in
        assertNotLoggedIn(fake)
    }

    @Test
    fun tc_1_10_2_expiredCodeShowsTheWrongOrExpiredErrorWithTheOfferAndANewCodeIsConfirmed() = runComposeUiTest {
        // Given the "Verify your email" form with expired.user@example.com and a code entered
        val fake =
            ScriptedCognitoClient().apply {
                // The Cognito client answers an expired code with InvalidCode (TC-1.10.1, FLC-014)
                onConfirmSignUp = { AuthResult.Failure(AuthError.InvalidCode) }
                onResendCode = { AuthResult.Success(AuthSuccess.CodeSent) }
            }
        AppHost(this).start(fake)
        val wrongOrExpiredCode = getString(Res.string.auth_error_invalid_code)
        val sendNewCode = getString(Res.string.auth_action_send_new_code)
        val codeSent = getString(Res.string.auth_info_code_sent)
        chooseVerifyYourEmail()

        // When the code is rejected as expired
        enterEmailAndCode("expired.user@example.com", "123456")

        // Then first the text and accessibility label of auth_error_invalid_code (the code is wrong or has expired) are shown with
        // the offer auth_action_send_new_code, and the user is not logged in
        waitForMessage(wrongOrExpiredCode)
        waitForMessage(sendNewCode)
        assertNotLoggedIn(fake)
        assertNoMessage(codeSent)

        // and the user then takes the offer to send a new code
        press(sendNewCode)

        // then the confirmation auth_info_code_sent of US-1.AC-8 is shown
        assertEquals("expired.user@example.com", fake.lastEmail("resendCode"), "a new code was asked for the entered email")
        waitForMessage(codeSent)
    }
}

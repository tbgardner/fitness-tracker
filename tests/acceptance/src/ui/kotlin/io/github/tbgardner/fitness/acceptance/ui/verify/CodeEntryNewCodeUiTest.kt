@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.verify

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AppHost
import io.github.tbgardner.fitness.acceptance.ui.support.ScreenText
import io.github.tbgardner.fitness.acceptance.ui.support.ScriptedCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.press
import io.github.tbgardner.fitness.acceptance.ui.support.signUpAndOpenCodeEntry
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMessage
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_info_code_sent
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** TC-1.12.2: a new code on the code entry shown after sign-up (SPEC-001/US-1.AC-12), ui level. */
class CodeEntryNewCodeUiTest {
    @Test
    fun tc_1_12_2_newCodeOnTheCodeEntryAfterSignUpIsConfirmedAndTheEntryStaysOpen() = runComposeUiTest {
        // Given the code entry shown after sign-up for again.user@example.com
        val fake =
            ScriptedCognitoClient().apply {
                onSignUp = { AuthResult.Success(AuthSuccess.PendingVerification) }
                onResendCode = { AuthResult.Success(AuthSuccess.CodeSent) }
            }
        AppHost(this).start(fake)
        val sendNewCode = getString(Res.string.auth_action_send_new_code)
        val codeSent = getString(Res.string.auth_info_code_sent)
        signUpAndOpenCodeEntry("again.user@example.com", "Lift2026")

        // When the user chooses the offer auth_action_send_new_code and the request is accepted
        press(sendNewCode)

        // Then the text and accessibility label of auth_info_code_sent are shown
        assertEquals("again.user@example.com", fake.lastEmail("resendCode"), "a new code was asked for the account's email")
        waitForMessage(codeSent)
        // and the code entry stays open
        onNode(hasSetTextAction() and hasText(ScreenText.CODE_FIELD)).assertExists()
    }
}

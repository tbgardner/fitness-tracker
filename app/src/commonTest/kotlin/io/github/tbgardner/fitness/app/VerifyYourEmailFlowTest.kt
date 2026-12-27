package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.auth_info_verified_log_in
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What "Verify your email" passes to the Cognito client and where its results lead (DES-001 §3.1), beyond the acceptance
 * cases.
 */
@OptIn(ExperimentalTestApi::class)
class VerifyYourEmailFlowTest {
    @Test
    fun aVerifiedEmailLeadsToTheLoginScreenWithoutASignIn() = runComposeUiTest {
        val client = VerifyingClient()
        openForm(client)
        val verified = getString(Res.string.auth_info_verified_log_in)

        // With the spaces a keyboard's suggestion leaves behind.
        enter("Email", "restart.user@example.com ")
        enter("Code", "123456 ")
        press("Verify")

        waitUntil { onAllNodes(hasText(verified)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Sign up").assertExists()
        // Only confirmSignUp: the default fake fails every other operation, signIn included.
        assertEquals(listOf("confirm restart.user@example.com 123456"), client.calls)
    }

    @Test
    fun aMalformedEmailIsNeverSentToCognito() = runComposeUiTest {
        val client = VerifyingClient()
        openForm(client)
        val unexpected = getString(Res.string.auth_error_unexpected)
        val sendNewCode = getString(Res.string.auth_action_send_new_code)

        enter("Email", "restart.user")
        enter("Code", "123456")
        press("Verify")
        press(sendNewCode)

        waitUntil { onAllNodes(hasText(unexpected)).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasSetTextAction() and hasText("Code")).assertExists()
        assertEquals(emptyList(), client.calls)
    }

    @Test
    fun backLeadsToTheLoginScreen() = runComposeUiTest {
        openForm(VerifyingClient())

        press("Back")

        onNodeWithText("Sign up").assertExists()
        onNode(hasSetTextAction() and hasText("Code")).assertDoesNotExist()
    }

    private fun ComposeUiTest.openForm(client: CognitoClient) {
        setContent { App(cognitoClient = client, draftStore = InMemoryDraftStore()) }
        press("Verify your email")
    }

    private fun ComposeUiTest.enter(label: String, value: String) {
        onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }
}

private class VerifyingClient : CognitoClient by FakeCognitoClient() {
    val calls = mutableListOf<String>()

    override suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified> {
        calls += "confirm $email $code"
        return AuthResult.Success(AuthSuccess.Verified)
    }
}

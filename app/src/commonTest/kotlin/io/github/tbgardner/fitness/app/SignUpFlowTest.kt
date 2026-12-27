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
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the sign-up screens pass to the Cognito client and where its results lead (DES-001 §3.1), beyond the acceptance
 * cases. Messages are checked by the acceptance tests, which serve the string resources.
 */
@OptIn(ExperimentalTestApi::class)
class SignUpFlowTest {
    @Test
    fun theCodeEntryConfirmsAndSignsInWithTheEmailAndPasswordOfSignUp() = runComposeUiTest {
        val client = RecordingClient()
        openCodeEntry(client)

        enter("Code", "123456")
        press("Verify")

        assertEquals(listOf("signUp new.user@example.com Lift2026", "confirm new.user@example.com 123456 Lift2026"), client.calls)
        onNodeWithText("Profile").assertExists()
    }

    @Test
    fun verifiedWithoutASignInLeadsToTheLoginScreen() = runComposeUiTest {
        val client = RecordingClient(confirmation = AuthResult.Success(AuthSuccess.Verified))
        openCodeEntry(client)

        enter("Code", "123456")
        press("Verify")

        onNodeWithText("Sign up").assertExists()
        onNodeWithText("Profile").assertDoesNotExist()
        onNode(hasSetTextAction() and hasText("Code")).assertDoesNotExist()
    }

    @Test
    fun aRefusedCodeKeepsTheCodeEntryOpen() = runComposeUiTest {
        val client = RecordingClient(confirmation = AuthResult.Failure(AuthError.TooManyAttempts))
        openCodeEntry(client)

        enter("Code", "123456")
        press("Verify")

        onNode(hasSetTextAction() and hasText("Code")).assertExists()
        onNodeWithText("Profile").assertDoesNotExist()
    }

    @Test
    fun logOutLeadsBackToTheLoginScreen() = runComposeUiTest {
        val client = RecordingClient()
        openCodeEntry(client)
        enter("Code", "123456")
        press("Verify")

        press("Profile")
        press("Log out")

        onNodeWithText("Sign up").assertExists()
    }

    private fun ComposeUiTest.openCodeEntry(client: CognitoClient) {
        setContent { App(cognitoClient = client, draftStore = InMemoryDraftStore()) }
        press("Sign up")
        // With the space a keyboard's suggestion leaves behind.
        enter("Email", "new.user@example.com ")
        enter("Password", "Lift2026")
        onNodeWithText("privacy notice", substring = true).performClick()
        press("Sign up")
    }

    private fun ComposeUiTest.enter(label: String, value: String) {
        onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }
}

/** A faked client that records what the screens pass on; a successful confirmation with sign-in turns the session on. */
private class RecordingClient(
    private val confirmation: AuthResult<AuthSuccess.SignUpConfirmation> = AuthResult.Success(AuthSuccess.SignedIn),
    private val state: MutableStateFlow<SessionState> = MutableStateFlow(SessionState.SignedOut),
) : CognitoClient by FakeCognitoClient() {
    val calls = mutableListOf<String>()
    override val session = state

    override suspend fun signUp(email: String, password: String, privacyNoticeVersion: String) =
        AuthResult.Success(AuthSuccess.PendingVerification).also { calls += "signUp $email $password" }

    override suspend fun confirmSignUpAndSignIn(email: String, code: String, password: String): AuthResult<AuthSuccess.SignUpConfirmation> {
        calls += "confirm $email $code $password"
        if (confirmation == AuthResult.Success(AuthSuccess.SignedIn)) state.value = SessionState.SignedIn("user-1", email)
        return confirmation
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> {
        state.value = SessionState.SignedOut
        return AuthResult.Success(AuthSuccess.SignedOut)
    }
}

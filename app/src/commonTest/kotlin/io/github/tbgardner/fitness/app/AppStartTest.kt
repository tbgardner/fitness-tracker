package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test

/** PLAN-001/TASK-6 DoD: App() starts with a faked Cognito client and API client, and with the real ones by default. */
@OptIn(ExperimentalTestApi::class)
class AppStartTest {
    @Test
    fun appStartsWithFakedCognitoClientAndApiClient() = runComposeUiTest {
        val apiClient =
            FitnessApiClient(
                baseUrl = "https://api.example.com",
                tokenProvider = AccessTokenProvider { "fake-access-token" },
                engine =
                MockEngine {
                    respond("[]", headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
                },
            )
        setContent { App(cognitoClient = FakeCognitoClient(), apiClient = apiClient) }

        // The root screen of App() is shown (placeholder text until the first UI task replaces it).
        onNodeWithText("Fitness tracker", substring = true).assertExists()
        apiClient.close()
    }

    @Test
    fun appStartsWithTheRealClientsByDefault() = runComposeUiTest {
        setContent { App() }

        // The root screen of App() is shown (placeholder text until the first UI task replaces it).
        onNodeWithText("Fitness tracker", substring = true).assertExists()
    }
}

/** A Cognito client faked by its public results (DES-001 §3.1), as the ui acceptance tests use it. */
private class FakeCognitoClient : CognitoClient {
    override val session: StateFlow<SessionState> = MutableStateFlow(SessionState.SignedOut)

    override suspend fun signUp(email: String, password: String, privacyNoticeVersion: String) =
        AuthResult.Success(AuthSuccess.PendingVerification)

    override suspend fun confirmSignUpAndSignIn(email: String, code: String, password: String): AuthResult<AuthSuccess.SignUpConfirmation> =
        AuthResult.Success(AuthSuccess.SignedIn)

    override suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified> =
        AuthResult.Failure(AuthError.InvalidCode)

    override suspend fun resendCode(email: String) = AuthResult.Success(AuthSuccess.CodeSent)

    override suspend fun signIn(email: String, password: String) = AuthResult.Success(AuthSuccess.SignedIn)

    override suspend fun signOut() = AuthResult.Success(AuthSuccess.SignedOut)

    override suspend fun startPasswordReset(email: String) = AuthResult.Success(AuthSuccess.CodeSent)

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String) =
        AuthResult.Success(AuthSuccess.PasswordChanged)

    override suspend fun accessToken() = AuthResult.Success(AccessToken("fake-access-token"))
}

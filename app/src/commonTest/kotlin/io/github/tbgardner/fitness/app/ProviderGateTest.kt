package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.auth.ProviderSignInLauncher
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** The gate after a provider sign-in (PLAN-004/TASK-20) when getProfile fails for another reason than the notice. */
@OptIn(ExperimentalTestApi::class)
class ProviderGateTest {
    @Test
    fun aFailedProfileCallEndsTheSessionAndReturnsToTheScreenTheSignInStartedFrom() = runComposeUiTest {
        val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
        val client = object : CognitoClient by FakeCognitoClient() {
            override val session = state

            override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> {
                state.value = SessionState.SignedOut
                return AuthResult.Success(AuthSuccess.SignedOut)
            }
        }
        val api = FitnessApiClient(
            "https://api.example.com",
            AccessTokenProvider { "token" },
            MockEngine(
                MockEngineConfig().apply {
                    // Answers on the calling coroutine: the test and the app share one thread.
                    dispatcher = Dispatchers.Unconfined
                    addHandler { respondError(HttpStatusCode.InternalServerError) }
                },
            ),
        )
        val launcher = ProviderSignInLauncher {
            state.value = SessionState.SignedIn("user-1", "provider.user@example.com")
            AuthResult.Success(AuthSuccess.SignedIn)
        }
        setContent { App(cognitoClient = client, apiClient = api, providerSignIn = launcher) }
        onNode(hasText("Sign up") and hasClickAction()).performClick()
        waitForIdle()

        onNode(hasText("Continue with Google") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 5_000) { state.value == SessionState.SignedOut }
        waitForIdle()

        assertEquals(SessionState.SignedOut, state.value)
        onNodeWithText("Create your account").assertExists()
    }
}

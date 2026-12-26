package io.github.tbgardner.fitness.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_error_expired_code
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_password_rule
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.auth_info_password_changed
import io.github.tbgardner.fitness.app.resources.auth_info_session_expired
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Where the login, the password reset, the navigation shell and the profile screen lead (DES-001 §3.1, §3.2, §9), beyond
 * the acceptance cases.
 */
@OptIn(ExperimentalTestApi::class)
class LoginAndProfileTest {
    @Test
    fun aLoginLeadsToTheCalendarAndALogoutBackToAnEmptyLoginForm() = runComposeUiTest {
        val client = SessionClient()
        setContent { App(cognitoClient = client, apiClient = profileApi { profile() }, draftStore = InMemoryDraftStore()) }

        logIn()

        assertEquals(listOf("signIn user@example.com Lift2026"), client.calls)
        onNode(hasText("Calendar")).assertIsSelected()
        listOf("PRs", "Profile").forEach { onNode(hasText(it) and hasClickAction()).assertExists() }

        press("Profile")
        press("Log out")

        onNode(hasText("Log in") and hasClickAction()).assertExists()
        listOf("Calendar", "PRs", "Profile", "Log out", "user@example.com").forEach { onNode(hasText(it)).assertDoesNotExist() }
    }

    @Test
    fun theProfileScreenShowsTheProfileOfGetProfile() = runComposeUiTest {
        setContent { App(cognitoClient = SessionClient(), apiClient = profileApi { profile() }, draftStore = InMemoryDraftStore()) }
        logIn()

        press("Profile")

        waitForNode(hasText("user@example.com"))
    }

    @Test
    fun logOutKeepsItsPlaceWhenTheProfileArrives() = runComposeUiTest {
        val gate = CompletableDeferred<Unit>()
        val api = profileApi {
            gate.await()
            profile()
        }
        setContent { App(cognitoClient = SessionClient(), apiClient = api, draftStore = InMemoryDraftStore()) }
        logIn()
        press("Profile")
        val before = onNode(hasText("Log out")).getBoundsInRoot()
        onNode(hasText("user@example.com")).assertDoesNotExist()

        gate.complete(Unit)
        waitForNode(hasText("user@example.com"))

        assertEquals(before, onNode(hasText("Log out")).getBoundsInRoot())
    }

    @Test
    fun aProfileThatIsNotFoundSignsOutWithoutSayingTheSessionExpired() = runComposeUiTest {
        val client = SessionClient()
        val api = profileApi { respond("""{"code":"NOT_FOUND","message":"gone"}""", HttpStatusCode.NotFound, jsonHeaders) }
        setContent { App(cognitoClient = client, apiClient = api, draftStore = InMemoryDraftStore()) }
        logIn()

        press("Profile")

        waitForNode(hasText("Log in") and hasClickAction())
        assertEquals(1, client.signOuts)
        // The message resources load asynchronously; the login screen has no message node at all.
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertDoesNotExist()
    }

    @Test
    fun anotherAnswerOfGetProfileIsShownAndKeepsTheUserSignedIn() = profileFailure(Res.string.auth_error_unexpected) {
        respond("", HttpStatusCode.InternalServerError)
    }

    @Test
    fun anUnreachableApiIsShownAndKeepsTheUserSignedIn() = profileFailure(Res.string.auth_error_network) {
        throw IllegalStateException("unreachable")
    }

    @Test
    fun aSessionThatEndsByItselfIsSaidOnTheLoginScreen() = runComposeUiTest {
        val client = SessionClient()
        setContent { App(cognitoClient = client, apiClient = profileApi { profile() }, draftStore = InMemoryDraftStore()) }
        logIn()

        client.state.value = SessionState.SignedOut

        waitForMessage(Res.string.auth_info_session_expired)
    }

    @Test
    fun aChangedPasswordLeadsToTheLoginScreen() = runComposeUiTest {
        val client = SessionClient()
        openCodeStep(client)

        enter("Code", "123456 ")
        enter("New password", "Squat2027")
        press("Change password")

        waitForMessage(Res.string.auth_info_password_changed)
        onNode(hasText("Log in") and hasClickAction()).assertExists()
        assertEquals(listOf("start user@example.com", "confirm user@example.com 123456 Squat2027"), client.calls)
    }

    @Test
    fun aNewPasswordThatBreaksTheRuleIsNotSent() = runComposeUiTest {
        val client = SessionClient()
        openCodeStep(client)

        enter("Code", "123456")
        enter("New password", "squats")
        press("Change password")

        waitForMessage(Res.string.auth_error_password_rule)
        assertEquals(listOf("start user@example.com"), client.calls)
    }

    @Test
    fun anExpiredResetCodeOffersANewOne() = runComposeUiTest {
        val client = SessionClient(confirmation = AuthResult.Failure(AuthError.ExpiredCode))
        openCodeStep(client)

        enter("Code", "123456")
        enter("New password", "Squat2027")
        press("Change password")
        waitForMessage(Res.string.auth_error_expired_code)
        press(getString(Res.string.auth_action_send_new_code))

        assertEquals("start user@example.com", client.calls.last())
    }

    private fun profileFailure(message: StringResource, answer: MockRequestHandleScope.() -> HttpResponseData) = runComposeUiTest {
        val client = SessionClient()
        setContent { App(cognitoClient = client, apiClient = profileApi(answer), draftStore = InMemoryDraftStore()) }
        logIn()

        press("Profile")

        waitForMessage(message)
        onNode(hasText("Log out")).assertExists()
        assertEquals(0, client.signOuts)
    }

    private fun ComposeUiTest.openCodeStep(client: CognitoClient) {
        setContent { App(cognitoClient = client, apiClient = profileApi { profile() }, draftStore = InMemoryDraftStore()) }
        press("Forgot password")
        enter("Email", "user@example.com ")
        press("Send reset code")
    }

    private fun ComposeUiTest.logIn() {
        enter("Email", "user@example.com ")
        enter("Password", "Lift2026")
        press("Log in")
    }

    private fun ComposeUiTest.enter(label: String, value: String) {
        onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private suspend fun ComposeUiTest.waitForMessage(message: StringResource) = waitForNode(hasText(getString(message)))

    /**
     * Waits for the node, letting other coroutines run in between: on the web the test and the mock API share one thread, and
     * `waitUntil` would never let the answer arrive.
     */
    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

private fun MockRequestHandleScope.profile() = respond(
    """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
    headers = jsonHeaders,
)

private fun profileApi(answer: suspend MockRequestHandleScope.() -> HttpResponseData) = FitnessApiClient(
    baseUrl = "https://api.example.com",
    tokenProvider = AccessTokenProvider { "fake-access-token" },
    engine = MockEngine { answer() },
)

/** A faked client whose sign-in and sign-out change the session, and that records what the screens pass on. */
private class SessionClient(
    private val confirmation: AuthResult<AuthSuccess.PasswordChanged> = AuthResult.Success(AuthSuccess.PasswordChanged),
    val state: MutableStateFlow<SessionState> = MutableStateFlow(SessionState.SignedOut),
) : CognitoClient by FakeCognitoClient() {
    val calls = mutableListOf<String>()
    var signOuts = 0
    override val session = state

    override suspend fun signIn(email: String, password: String): AuthResult.Success<AuthSuccess.SignedIn> {
        calls += "signIn $email $password"
        state.value = SessionState.SignedIn("user-1", email)
        return AuthResult.Success(AuthSuccess.SignedIn)
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> {
        signOuts++
        state.value = SessionState.SignedOut
        return AuthResult.Success(AuthSuccess.SignedOut)
    }

    override suspend fun startPasswordReset(email: String): AuthResult.Success<AuthSuccess.CodeSent> {
        calls += "start $email"
        return AuthResult.Success(AuthSuccess.CodeSent)
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): AuthResult<AuthSuccess.PasswordChanged> {
        calls += "confirm $email $code $newPassword"
        return confirmation
    }
}

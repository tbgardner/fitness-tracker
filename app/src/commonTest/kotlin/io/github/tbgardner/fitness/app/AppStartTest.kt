@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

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
        setContent { App(cognitoClient = FakeCognitoClient(), apiClient = apiClient, draftStore = InMemoryDraftStore()) }

        // The first screen of App() is shown: the wordmark replaces the heading "Fitness tracker" (TC-8.2.1).
        onNodeWithContentDescription("Fiare").assertExists()
        apiClient.close()
    }

    @Test
    fun appStartsWithTheRealClientsByDefault() = runComposeUiTest {
        setContent { App() }

        // The first screen of App() is shown: the wordmark replaces the heading "Fitness tracker" (TC-8.2.1).
        onNodeWithContentDescription("Fiare").assertExists()
    }

    /** FLC-003: App takes a clock and a time zone, for ui tests that fix the current time (TC-4.2.1). */
    @Test
    fun appStartsWithAFixedClockAndTimeZone() = runComposeUiTest {
        setContent { App(clock = fixedClock, timeZone = utcPlus2, draftStore = InMemoryDraftStore()) }

        onNodeWithContentDescription("Fiare").assertExists()
    }

    /** FLC-003: the clock and time zone given to App reach the screens as LocalClock and LocalTimeZone. */
    @Test
    fun screensReadTheProvidedClockAndTimeZone() = runComposeUiTest {
        var clock: Clock? = null
        var timeZone: TimeZone? = null
        setContent {
            ProvideAppTime(fixedClock, utcPlus2) {
                ReadAppTime { c, z ->
                    clock = c
                    timeZone = z
                }
            }
        }

        waitForIdle()
        assertSame(fixedClock, clock)
        assertEquals(utcPlus2, timeZone)
    }
}

@Composable
private fun ReadAppTime(read: (Clock, TimeZone) -> Unit) = read(LocalClock.current, LocalTimeZone.current)

/** 18:30 in UTC+2 on 19 November 2026, as in TC-4.2.1. */
private val fixedClock = object : Clock {
    override fun now(): Instant = Instant.parse("2026-11-19T16:30:00Z")
}
private val utcPlus2 = TimeZone.of("UTC+02:00")

/** A Cognito client faked by its public results (DES-001 §3.1), as the ui acceptance tests use it. */
internal class FakeCognitoClient : CognitoClient {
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

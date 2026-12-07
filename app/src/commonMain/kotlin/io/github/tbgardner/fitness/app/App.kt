@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.app.auth.AuthFlow
import io.github.tbgardner.fitness.app.auth.SignedInScreen
import io.github.tbgardner.fitness.app.ui.ScreenFrame
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Root composable shared by Android, iOS and web. While the session is signed out it shows the auth screens ([AuthFlow]);
 * the signed-in screen is shown only while the session is signed in (DES-001 §3.1 "Session").
 *
 * The apps start it with the real clients (the defaults). ui tests start it with a faked [cognitoClient] (DES-001 §3.1: faked
 * by its public results) and an [apiClient] whose HTTP engine answers from DES-001.openapi.yaml (PLAN-001/TASK-6).
 * [clock] and [timeZone] are the current time and zone for every screen, provided as [LocalClock] and [LocalTimeZone]:
 * the system's in the apps, fixed ones in ui tests (FLC-003, TC-4.2.1).
 */
@Composable
fun App(
    cognitoClient: CognitoClient = rememberDefaultCognitoClient(),
    apiClient: FitnessApiClient = rememberDefaultApiClient(cognitoClient),
    clock: Clock = Clock.System,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
) {
    ProvideAppTime(clock, timeZone) {
        val session by cognitoClient.session.collectAsState()
        ScreenFrame {
            // AuthFlow leaves the composition on sign-in, which drops its state, the password typed at sign-up included.
            when (session) {
                SessionState.SignedOut -> AuthFlow(cognitoClient)
                is SessionState.SignedIn -> SignedInScreen(cognitoClient)
            }
        }
    }
}

/**
 * The build configuration (DES-001 §3.1 "Construction", PLAN-001/TASK-11): the region, user pool id, app client id and API
 * address come from the fitness.* Gradle properties of the build (the dev or prod CDK stack outputs; the web build uses the web
 * app client, the Android and iOS builds the mobile app client). A build without them has the region eu-central-1
 * (DES-001 §1) and empty values.
 */
private object BuildConfiguration {
    val cognito =
        CognitoConfig(
            region = BuildConfigurationValues.REGION,
            userPoolId = BuildConfigurationValues.USER_POOL_ID,
            appClientId = BuildConfigurationValues.APP_CLIENT_ID,
        )
    const val API_BASE_URL = BuildConfigurationValues.API_BASE_URL
}

/**
 * The real Cognito client (DES-001 §3.1), created once per composition, with the platform's secure token storage of D-11
 * (PLAN-001/TASK-27), so that a signed-in session survives an app restart.
 */
@Composable
private fun rememberDefaultCognitoClient(): CognitoClient {
    val tokenStorage = rememberSecureTokenStorage()
    return remember(tokenStorage) { CognitoClient(BuildConfiguration.cognito, tokenStorage) }
}

/** The real API client, sending the access token of [cognitoClient]; closed when it leaves the composition. */
@Composable
private fun rememberDefaultApiClient(cognitoClient: CognitoClient): FitnessApiClient {
    val client =
        remember(cognitoClient) {
            FitnessApiClient(
                baseUrl = BuildConfiguration.API_BASE_URL,
                tokenProvider = AccessTokenProvider { (cognitoClient.accessToken() as? AuthResult.Success)?.value?.value },
            )
        }
    DisposableEffect(client) { onDispose { client.close() } }
    return client
}

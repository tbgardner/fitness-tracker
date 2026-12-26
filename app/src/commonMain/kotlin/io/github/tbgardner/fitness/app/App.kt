@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.github.tbgardner.fitness.app.auth.AuthFlow
import io.github.tbgardner.fitness.app.home.SignedInShell
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_info_session_expired
import io.github.tbgardner.fitness.app.ui.ScreenFrame
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.app.workouts.WorkoutKeeper
import io.github.tbgardner.fitness.app.workouts.asWorkoutServer
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.DraftStore
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Root composable shared by Android, iOS and web. While the session is signed out it shows the auth screens ([AuthFlow]);
 * the signed-in screens ([SignedInShell]) are shown only while the session is signed in (DES-001 §3.1 "Session").
 *
 * The apps start it with the real clients (the defaults). ui tests start it with a faked [cognitoClient] (DES-001 §3.1: faked
 * by its public results) and an [apiClient] whose HTTP engine answers from DES-001.openapi.yaml (PLAN-001/TASK-6).
 * [clock] and [timeZone] are the current time and zone for every screen, provided as [LocalClock] and [LocalTimeZone]:
 * the system's in the apps, fixed ones in ui tests (FLC-003, TC-4.2.1). [allowWide] is set only by the web entry point: it
 * lets the signed-in shell use the wide layout in a window of 1024 dp or more (DES-002 D-4). [draftStore] keeps the drafts of
 * workouts (ARCH-005 D-5), the platform's by default, provided as [LocalDraftStore]; the workout keeper writes the unfinished workout to it (PLAN-005/TASK-29).
 */
@Composable
fun App(
    cognitoClient: CognitoClient = rememberDefaultCognitoClient(),
    apiClient: FitnessApiClient = rememberDefaultApiClient(cognitoClient),
    clock: Clock = Clock.System,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    allowWide: Boolean = false,
    draftStore: DraftStore = rememberDeviceDraftStore(),
) {
    CompositionLocalProvider(LocalDraftStore provides draftStore) {
        ProvideAppTheme {
            ProvideAppTime(clock, timeZone) {
                val session by cognitoClient.session.collectAsState()
                val sessionEnd = remember(cognitoClient) { SessionEnd() }
                // Outlives the signed-in screens: a sign-out that has started is never cancelled by leaving them.
                val scope = rememberCoroutineScope()
                // AuthFlow leaves the composition on sign-in, which drops its state, the password typed at sign-up included.
                when (val current = session) {
                    SessionState.SignedOut -> ScreenFrame { AuthFlow(cognitoClient, firstNotice = remember { sessionEnd.notice() }) }
                    is SessionState.SignedIn -> {
                        // The keeper of the unfinished workout lives above the screens, one per signed-in user (ARCH-005 D-6).
                        val keeper =
                            remember(current.userId, draftStore) { WorkoutKeeper(current.userId, draftStore, apiClient.asWorkoutServer()) }
                        DisposableEffect(keeper) { onDispose { keeper.close() } }
                        DisposableEffect(sessionEnd) {
                            sessionEnd.started()
                            onDispose {}
                        }
                        // The shell has its own frame, so that its navigation stays outside the scrolling area.
                        SignedInShell(
                            apiClient = apiClient,
                            allowWide = allowWide,
                            keeper = keeper,
                            onSignOut = {
                                sessionEnd.askedByApp()
                                scope.launch { cognitoClient.signOut() }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * How the last signed-in session ended. A session that ends without the app asking for it has expired: the refresh was
 * rejected, and the login screen says so (DES-001 §3.1, SessionExpired).
 */
private class SessionEnd {
    private var expired = false

    fun started() {
        expired = true
    }

    fun askedByApp() {
        expired = false
    }

    /** The message of the login screen that follows. */
    fun notice(): StringResource? = Res.string.auth_info_session_expired.takeIf { expired }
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

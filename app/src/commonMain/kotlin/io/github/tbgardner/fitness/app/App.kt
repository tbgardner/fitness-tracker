@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.tbgardner.fitness.app.auth.AuthFlow
import io.github.tbgardner.fitness.app.auth.LocalNoticeRequired
import io.github.tbgardner.fitness.app.auth.NoticeStep
import io.github.tbgardner.fitness.app.auth.ProviderSignInLauncher
import io.github.tbgardner.fitness.app.auth.ProviderStart
import io.github.tbgardner.fitness.app.auth.SigningInScreen
import io.github.tbgardner.fitness.app.auth.isNoticeRequired
import io.github.tbgardner.fitness.app.home.SignedInShell
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_info_session_expired
import io.github.tbgardner.fitness.app.rest.LocalOpenWorkoutRequest
import io.github.tbgardner.fitness.app.rest.LocalRestAlert
import io.github.tbgardner.fitness.app.rest.LocalRestKeeper
import io.github.tbgardner.fitness.app.rest.LocalTimerStore
import io.github.tbgardner.fitness.app.rest.OnAppResume
import io.github.tbgardner.fitness.app.rest.OpenWorkoutRequest
import io.github.tbgardner.fitness.app.rest.RestAlert
import io.github.tbgardner.fitness.app.rest.RestEndWatcher
import io.github.tbgardner.fitness.app.rest.RestKeeper
import io.github.tbgardner.fitness.app.rest.UnavailableRestAlert
import io.github.tbgardner.fitness.app.rest.asRestServer
import io.github.tbgardner.fitness.app.rest.rememberDeviceTimerStore
import io.github.tbgardner.fitness.app.ui.AlertPresenter
import io.github.tbgardner.fitness.app.ui.DrawnAlert
import io.github.tbgardner.fitness.app.ui.DrawnTopBar
import io.github.tbgardner.fitness.app.ui.LocalAlertPresenter
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.app.ui.LocalOpenMenus
import io.github.tbgardner.fitness.app.ui.LocalTopBar
import io.github.tbgardner.fitness.app.ui.OpenMenus
import io.github.tbgardner.fitness.app.ui.ScreenFrame
import io.github.tbgardner.fitness.app.ui.TopBar
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.app.workouts.OnAppBackground
import io.github.tbgardner.fitness.app.workouts.WorkoutKeeper
import io.github.tbgardner.fitness.app.workouts.asWorkoutServer
import io.github.tbgardner.fitness.app.workouts.reporting
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.auth.StorageChange
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.hint.HintStore
import io.github.tbgardner.fitness.shared.rest.TimerStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException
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
 * lets the signed-in shell use the wide layout in a window of 1024 dp or more (DES-002 D-4). [providerSignIn] is the
 * platform's call behind the Apple and Google buttons (PLAN-004/TASK-19); the platform tasks pass theirs. After a provider
 * sign-in the app shows "Signing you in" and calls getProfile; 403 PRIVACY_NOTICE_REQUIRED shows the notice step, any other
 * answer the shell (PLAN-004/TASK-20, ARCH-004 D-4). The web entry point starts with a [providerCallback] when the page was
 * opened by the return of the provider sheet (ARCH-004 D-7): the app shows "Signing you in" while it completes the sign-in, then
 * goes on as after any provider sign-in. [onProviderStart] tells the platform which screen a provider sign-in starts from, so
 * that a page that leaves can be brought back to it. [draftStore] keeps the drafts of workouts (ARCH-005 D-5), the platform's by
 * default, provided as [LocalDraftStore]; the workout keeper writes the unfinished workout to it (PLAN-005/TASK-29). The web entry
 * point emits on [storageChanges] when another tab may have changed the remembered login (ARCH-007 D-4): the client reads it
 * again; a login that is gone ends the session as it is, and another user's login calls [onOtherUserLogin] (the page loads again).
 * [timerStore] keeps the rest timer's data beside the drafts (ARCH-006 §3.1) and [restAlert] alerts when a rest ends while the app
 * is closed; the defaults are the platform's store and an alert that is not available. They are provided as [LocalTimerStore] and
 * [LocalRestAlert]; the rest keeper of the session uses the store ([RestKeeper]). [openWorkoutRequest] is the platform's tap on a rest alert:
 * the shell opens the unfinished workout when it is pending (CP-006/US-5.AC-2). [hintStore], [topBar], [alert] and [keyboardHeight]
 * are the parts the platforms hand in (ARCH-010 §3.1): the device's hint store, the bar and the alert the app draws itself, and the
 * keyboard's height from the window's insets are the defaults. No screen uses them yet.
 */
@Composable
fun App(
    cognitoClient: CognitoClient = rememberDefaultCognitoClient(),
    apiClient: FitnessApiClient = rememberDefaultApiClient(cognitoClient),
    clock: Clock = Clock.System,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    allowWide: Boolean = false,
    providerSignIn: ProviderSignInLauncher = ProviderSignInLauncher.Unavailable,
    providerCallback: ProviderCallback? = null,
    onProviderStart: (fromSignUp: Boolean) -> Unit = {},
    draftStore: DraftStore = rememberDeviceDraftStore(),
    timerStore: TimerStore = rememberDeviceTimerStore(),
    restAlert: RestAlert = UnavailableRestAlert,
    openWorkoutRequest: OpenWorkoutRequest? = null,
    storageChanges: Flow<Unit> = emptyFlow(),
    onOtherUserLogin: () -> Unit = {},
    hintStore: HintStore = rememberDeviceHintStore(),
    topBar: TopBar = DrawnTopBar,
    alert: AlertPresenter = DrawnAlert,
    keyboardHeight: (() -> Dp)? = null,
) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val keyboard = keyboardHeight ?: remember(density, ime) { { with(density) { ime.getBottom(density).toDp() } } }
    CompositionLocalProvider(
        LocalDraftStore provides draftStore,
        LocalTimerStore provides timerStore,
        LocalRestAlert provides restAlert,
        LocalHintStore provides hintStore,
        LocalOpenMenus provides remember { OpenMenus() },
        LocalTopBar provides topBar,
        LocalAlertPresenter provides alert,
        LocalKeyboardHeight provides keyboard,
    ) {
        ProvideAppTheme {
            ProvideAppTime(clock, timeZone) {
                val session by cognitoClient.session.collectAsState()
                val sessionEnd =
                    remember(cognitoClient) {
                        SessionEnd().also {
                            if (providerCallback?.startedFromSignUp == true) it.providerStarted(ProviderStart.SignUp)
                        }
                    }
                val keeperOfSession = remember(cognitoClient) { KeeperOfSession() }
                LaunchedEffect(cognitoClient, storageChanges) {
                    storageChanges.collect {
                        // Set in the same step that ends the session, so that it is known when the signed-in screens are left.
                        when (cognitoClient.storageChanged()) {
                            // Before any screen is left: a screen that is disposed writes its draft at once, and that other
                            // tab's log-out has removed the drafts of the user.
                            StorageChange.SignedOut -> keeperOfSession.keeper?.closeWithoutWriting()
                            StorageChange.OtherUser -> onOtherUserLogin()
                            StorageChange.Unchanged -> Unit
                        }
                    }
                }
                // Outlives the signed-in screens: a sign-out that has started is never cancelled by leaving them.
                val scope = rememberCoroutineScope()
                val firstGate = if (providerCallback != null) ProviderGate.Completing else ProviderGate.None
                var gate by remember(cognitoClient) { mutableStateOf(firstGate) }
                // True when the app starts with a login already stored: that login is checked before the signed-in screens.
                var restoring by remember(cognitoClient) { mutableStateOf(cognitoClient.session.value is SessionState.SignedIn) }
                // Set before the sign-in starts, so that the session turning signed in never shows the shell first.
                val gatedSignIn =
                    remember(providerSignIn) {
                        ProviderSignInLauncher { provider ->
                            gate = ProviderGate.Checking
                            try {
                                providerSignIn.signIn(provider).also { if (it is AuthResult.Failure) gate = ProviderGate.None }
                            } catch (e: CancellationException) {
                                // The sign-in screen leaves the composition when the session turns signed in: the gate stays then.
                                if (cognitoClient.session.value == SessionState.SignedOut) gate = ProviderGate.None
                                throw e
                            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                                gate = ProviderGate.None
                                throw e
                            }
                        }
                    }
                // AuthFlow leaves the composition on sign-in, which drops its state, the password typed at sign-up included.
                when {
                    session == SessionState.SignedOut && gate == ProviderGate.Completing -> {
                        ScreenFrame { SigningInScreen() }
                        // On the app's scope: the session turning signed in leaves this branch before the result is read.
                        LaunchedEffect(Unit) {
                            scope.launch {
                                val result = providerCallback?.complete?.invoke()
                                if (result is AuthResult.Failure) {
                                    sessionEnd.failed(result.error)
                                    gate = ProviderGate.None
                                }
                            }
                        }
                    }
                    session == SessionState.SignedOut -> {
                        LaunchedEffect(Unit) { gate = ProviderGate.None }
                        ScreenFrame {
                            AuthFlow(
                                cognitoClient,
                                firstNotice = remember { sessionEnd.notice() },
                                providerSignIn = gatedSignIn,
                                failedStart = remember { sessionEnd.takeFailedStart() },
                                failedError = remember { sessionEnd.failedError },
                                appleNote = remember { sessionEnd.takeAppleNote() },
                                onProviderStart = {
                                    sessionEnd.providerStarted(it)
                                    onProviderStart(it == ProviderStart.SignUp)
                                },
                            )
                        }
                    }
                    restoring -> {
                        // A login remembered by the browser is checked before any screen of the account is drawn or any data is
                        // asked for: a refused refresh ends the session first (CP-007/US-4.AC-5).
                        ScreenFrame { SigningInScreen() }
                        LaunchedEffect(cognitoClient) {
                            // The session that ends from here on, without the app asking for it, has expired.
                            sessionEnd.started()
                            try {
                                cognitoClient.accessToken()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                                // A client that can't answer: the screens ask again, as they always have.
                            } finally {
                                restoring = false
                            }
                        }
                    }
                    gate == ProviderGate.Checking || gate == ProviderGate.Completing -> {
                        ScreenFrame { SigningInScreen() }
                        LaunchedEffect(session) {
                            try {
                                apiClient.getProfile()
                                gate = ProviderGate.None
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: ApiException) {
                                if (e.isNoticeRequired()) {
                                    gate = ProviderGate.NoticeRequired
                                } else {
                                    // On the app's scope: the session ending leaves this effect.
                                    scope.launch {
                                        gateFailed(sessionEnd, cognitoClient) { gate = ProviderGate.None }
                                    }
                                }
                            } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                                // Not only exceptions: the web's engine reports a failed request as an Error.
                                scope.launch {
                                    gateFailed(sessionEnd, cognitoClient) { gate = ProviderGate.None }
                                }
                            }
                        }
                    }
                    gate == ProviderGate.NoticeRequired ->
                        ScreenFrame {
                            NoticeStep(
                                apiClient = apiClient,
                                onAccepted = { gate = ProviderGate.None },
                                onLeave = {
                                    sessionEnd.askedByApp()
                                    scope.launch { cognitoClient.signOut() }
                                },
                            )
                        }
                    else -> {
                        val userId = (session as SessionState.SignedIn).userId
                        // The keeper of the unfinished workout lives above the screens, one per signed-in user (ARCH-005 D-6).
                        // Any request of the signed-in screens answered 403 PRIVACY_NOTICE_REQUIRED puts the notice step in their
                        // place, also after a start with a remembered login (ARCH-007 D-5, CP-007/US-4.AC-6).
                        val noticeRequired: (Throwable) -> Unit = { if (it.isNoticeRequired()) gate = ProviderGate.NoticeRequired }
                        val keeper =
                            remember(userId, draftStore) {
                                WorkoutKeeper(userId, draftStore, apiClient.asWorkoutServer().reporting { noticeRequired(it) })
                            }
                        DisposableEffect(keeper) {
                            keeperOfSession.keeper = keeper
                            onDispose {
                                keeperOfSession.keeper = null
                                keeper.close()
                            }
                        }
                        // The rest keeper of the session, next to it (ARCH-006 §3.1): the rest timer's settings.
                        val restKeeper =
                            remember(userId, timerStore, restAlert) {
                                RestKeeper(userId, timerStore, apiClient.asRestServer(), clock, scope, restAlert)
                            }
                        LaunchedEffect(restKeeper) { restKeeper.load() }
                        DisposableEffect(restKeeper) {
                            onDispose {
                                restKeeper.close()
                                // The session ended by itself (it expired): the rest ends without a flash, its alert with it
                                // (ARCH-006 D-1). Closing the app keeps the session, so a rest then goes on.
                                if (cognitoClient.session.value !is SessionState.SignedIn) restKeeper.sessionEnded()
                            }
                        }
                        // A rest of a workout that the device no longer keeps is dropped, once both keepers have read the device.
                        LaunchedEffect(restKeeper, keeper) {
                            snapshotFlow { restKeeper.ready && keeper.ready }.first { it }
                            restKeeper.dropIfNotKept(setOfNotNull(keeper.keptWorkoutId))
                        }
                        OnAppResume { restKeeper.returned() }
                        RestEndWatcher(restKeeper)
                        OnAppBackground { restKeeper.flush() }
                        DisposableEffect(sessionEnd) {
                            sessionEnd.started()
                            onDispose {}
                        }
                        // The shell has its own frame, so that its navigation stays outside the scrolling area.
                        CompositionLocalProvider(
                            LocalNoticeRequired provides noticeRequired,
                            LocalRestKeeper provides restKeeper,
                            LocalOpenWorkoutRequest provides openWorkoutRequest,
                        ) {
                            SignedInShell(
                                apiClient = apiClient,
                                allowWide = allowWide,
                                keeper = keeper,
                                onSignOut = {
                                    sessionEnd.askedByApp()
                                    scope.launch { cognitoClient.signOut() }
                                },
                                // The deletion has ended the account: log out, and say on Log in what Apple still holds (UXD-004 §3).
                                onAccountDeleted = { appleAccessRemoved ->
                                    sessionEnd.askedByApp()
                                    if (!appleAccessRemoved) sessionEnd.appleNoteDue()
                                    scope.launch { cognitoClient.signOut() }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The workout keeper of the signed-in screens that are shown now, for the step that ends the session (ARCH-007 D-4). */
private class KeeperOfSession {
    var keeper: WorkoutKeeper? = null
}

/** Where a provider sign-in stands once the session is signed in (ARCH-004 D-4). */
private enum class ProviderGate { None, Completing, Checking, NoticeRequired }

/**
 * The page was opened by the return of the provider sheet (web, ARCH-004 D-7). [complete] finishes the sign-in with the address
 * of the page; [startedFromSignUp] is the screen the sign-in started from, where a failure is shown.
 */
class ProviderCallback(val startedFromSignUp: Boolean, val complete: suspend () -> AuthResult<AuthSuccess.SignedIn>)

/**
 * getProfile failed for another reason than the notice: nobody is left signed in on a screen with no way on, so the session
 * ends and the screen the sign-in started from shows the failed message (CP-004/US-4.AC-4).
 */
private suspend fun gateFailed(sessionEnd: SessionEnd, cognitoClient: CognitoClient, done: () -> Unit) {
    sessionEnd.askedByApp()
    sessionEnd.failed()
    cognitoClient.signOut()
    done()
}

/**
 * How the last signed-in session ended. A session that ends without the app asking for it has expired: the refresh was
 * rejected, and the login screen says so (DES-001 §3.1, SessionExpired).
 */
private class SessionEnd {
    private var expired = false
    private var startedFrom = ProviderStart.Login
    private var failedFrom: ProviderStart? = null

    /** The error of the last failed provider sign-in: cancelled or failed. */
    var failedError: AuthError = AuthError.ProviderFailed
        private set

    fun providerStarted(from: ProviderStart) {
        startedFrom = from
    }

    /** The provider sign-in that started on [startedFrom] could not be completed. */
    fun failed(error: AuthError = AuthError.ProviderFailed) {
        failedError = if (error == AuthError.ProviderCancelled) error else AuthError.ProviderFailed
        failedFrom = startedFrom
    }

    /** The screen to return to with the failed message, once. */
    fun takeFailedStart(): ProviderStart? = failedFrom.also { failedFrom = null }

    private var appleNote = false

    /** A deletion that Apple did not accept: the next Log in says how to remove Fiare from the Apple account. */
    fun appleNoteDue() {
        appleNote = true
    }

    fun takeAppleNote(): Boolean = appleNote.also { appleNote = false }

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

package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.account_info_remove_apple_access
import io.github.tbgardner.fitness.app.resources.logo_apple
import io.github.tbgardner.fitness.app.resources.logo_google
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.OrDivider
import io.github.tbgardner.fitness.app.ui.ProviderButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The platform-neutral call behind the two provider buttons (CP-004/US-4, ARCH-004 §3.1). The platform fills it in: it calls
 * `beginProviderSignIn`, opens the browser sheet (or, on the web, leaves the page) and completes the sign-in. A success has
 * made the session signed in, so the app leaves the screen; a failure is [AuthError.ProviderCancelled], [AuthError.ProviderFailed]
 * or any other error, which the screen shows as a failed sign-in.
 */
fun interface ProviderSignInLauncher {
    suspend fun signIn(provider: SignInProvider): AuthResult<AuthSuccess.SignedIn>

    companion object {
        /**
         * Until a platform task supplies the call (PLAN-004/TASK-21 web, the Android and iOS tasks): a press ends as a failed
         * sign-in, which the screen shows with its message.
         */
        val Unavailable = ProviderSignInLauncher { AuthResult.Failure(AuthError.ProviderFailed) }
    }
}

/**
 * What the two provider buttons of a screen show: [busy] from the press until the launcher returns, and the one [outcome]
 * message, cancelled or failed, until the next press on a provider button or on the form's main button (UXD-004 §5).
 */
internal class ProviderSignInState(
    private val launcher: ProviderSignInLauncher,
    private val scope: CoroutineScope,
    initialOutcome: AuthError? = null,
    initialAppleNote: Boolean = false,
) {
    var busy by mutableStateOf(false)
        private set
    var outcome by mutableStateOf(initialOutcome)
        private set

    /** The note after a deletion that Apple didn't accept (UXD-004 §3): where the cancelled message stands, until the next press. */
    var appleNote by mutableStateOf(initialAppleNote)
        private set

    fun clear() {
        outcome = null
        appleNote = false
    }

    fun start(provider: SignInProvider, beforeStart: () -> Unit) {
        if (busy) return
        beforeStart()
        outcome = null
        appleNote = false
        busy = true
        scope.launch {
            val result = try {
                launcher.signIn(provider)
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                AuthResult.Failure(AuthError.ProviderFailed)
            }
            if (result is AuthResult.Failure) {
                outcome = if (result.error == AuthError.ProviderCancelled) AuthError.ProviderCancelled else AuthError.ProviderFailed
            }
            busy = false
        }
    }
}

@Composable
internal fun rememberProviderSignInState(
    launcher: ProviderSignInLauncher,
    initialOutcome: AuthError? = null,
    initialAppleNote: Boolean = false,
): ProviderSignInState {
    val scope = rememberCoroutineScope()
    return remember(launcher) { ProviderSignInState(launcher, scope, initialOutcome, initialAppleNote) }
}

/**
 * The two provider buttons, the message of the last sign-in and "or", for the top of the login and sign-up screens
 * (UXD-004 §3). [locked] disables the buttons while the screen is busy; [beforeStart] clears the screen's own message.
 */
@Composable
internal fun ProviderSignInSection(state: ProviderSignInState, locked: Boolean, beforeStart: () -> Unit) {
    ProviderButton(
        text = ScreenLabels.CONTINUE_WITH_APPLE,
        logo = Res.drawable.logo_apple,
        titleColour = AppTheme.appleTitle,
        stroke = null,
        enabled = !locked,
    ) { state.start(SignInProvider.Apple, beforeStart) }
    ProviderButton(
        text = ScreenLabels.CONTINUE_WITH_GOOGLE,
        logo = Res.drawable.logo_google,
        titleColour = AppTheme.googleTitle,
        stroke = AppTheme.googleStroke,
        enabled = !locked,
    ) { state.start(SignInProvider.Google, beforeStart) }
    when (state.outcome) {
        // Cancelling is no error: plain text. A failure is on the error card (UXD-004 §3).
        AuthError.ProviderCancelled -> Message(AuthError.ProviderCancelled.message, isError = false, centered = true)
        null -> if (state.appleNote) Message(Res.string.account_info_remove_apple_access, isError = false, centered = true)
        else -> ErrorCard(AuthError.ProviderFailed.message)
    }
    OrDivider(ScreenLabels.OR)
}

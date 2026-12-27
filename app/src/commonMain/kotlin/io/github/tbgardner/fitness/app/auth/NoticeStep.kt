package io.github.tbgardner.fitness.app.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.tbgardner.fitness.app.BuildConfigurationValues
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.sign_up_privacy_required
import io.github.tbgardner.fitness.app.ui.LabelledCheckbox
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.api.AcceptPrivacyNoticeRequestDto
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.validation.DELETION_CONFIRMATION_WORD
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * "Signing you in" (UXD-004 §3, §5): the heading alone, shown from the end of a provider sign-in until the profile call has
 * said whether the notice step follows. Nothing to press and no spinner; the heading is announced to screen readers.
 */
@Composable
internal fun SigningInScreen() {
    Wordmark()
    // Announced when it appears (UXD-004 §5 Loading).
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Title(ScreenLabels.SIGNING_YOU_IN) }
}

/**
 * The notice step (CP-004/US-5, ARCH-004 D-4): shown when getProfile answered 403 PRIVACY_NOTICE_REQUIRED after a provider
 * sign-in. "Continue" with the box ticked calls acceptPrivacyNotice with [PRIVACY_NOTICE_VERSION] and then [onAccepted]; without
 * the tick it calls nothing and highlights the checkbox. [onLeave] leaves for the login screen without accepting: the link
 * "Already have an account? Log in with your email" and the phone's back action. There is no back button (UXD-004 §3).
 *
 * The link first sends requestAccountDeletion with the confirmation word itself, with no dialog (CP-004/US-5.AC-5, ARCH-004 D-5):
 * the account on this step has no accepted version and holds no data, and leaving would otherwise keep an account the user never
 * agreed to. It is never sent once this step has recorded an acceptance. If the call fails the step stays, with the network or
 * unexpected-error message (UXD-004 §5), so that the user can try again.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NoticeStep(apiClient: FitnessApiClient, onAccepted: () -> Unit, onLeave: () -> Unit) {
    var accepted by remember { mutableStateOf(false) }
    var privacyMissing by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Set once acceptPrivacyNotice has succeeded: from then on the account has accepted and is never removed from here.
    var acceptanceRecorded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun leave() {
        if (busy) return
        failure = null
        // The screen leaves with the session, so nothing is reset: the buttons stay disabled until it is gone.
        busy = true
        onLeave()
    }

    fun continueStep() {
        failure = null
        privacyMissing = !accepted
        if (privacyMissing) return
        busy = true
        scope.launch {
            try {
                apiClient.acceptPrivacyNotice(AcceptPrivacyNoticeRequestDto(PRIVACY_NOTICE_VERSION))
                acceptanceRecorded = true
                onAccepted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                failure = Res.string.auth_error_unexpected
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                failure = Res.string.auth_error_network
            }
            busy = false
        }
    }

    fun logInWithEmail() {
        if (busy) return
        if (acceptanceRecorded) {
            leave()
            return
        }
        failure = null
        busy = true
        scope.launch {
            try {
                apiClient.requestAccountDeletion(AccountDeletionRequestDto(DELETION_CONFIRMATION_WORD))
                // The screen leaves with the session, so nothing is reset (as in leave()).
                onLeave()
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                failure = Res.string.auth_error_unexpected
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                failure = Res.string.auth_error_network
            }
            busy = false
        }
    }

    // The phone's back action leaves for Log in without accepting; the web has no such action.
    BackHandler(enabled = !busy) { leave() }
    Wordmark()
    Title(ScreenLabels.ONE_MORE_STEP)
    val privacyRequired = stringResource(Res.string.sign_up_privacy_required)
    LabelledCheckbox(
        label = ScreenLabels.PRIVACY_NOTICE_CHECKBOX,
        checked = accepted,
        onCheckedChange = {
            accepted = it
            if (it) privacyMissing = false
        },
        errorMessage = privacyRequired.takeIf { privacyMissing },
        enabled = !busy,
    )
    if (privacyMissing) Message(Res.string.sign_up_privacy_required, isError = true)
    privacyNoticeUrl(BuildConfigurationValues.WEB_APP_URL)?.let { url ->
        val uriHandler = LocalUriHandler.current
        TextButton(ScreenLabels.READ_THE_NOTICE, enabled = !busy) { uriHandler.openUri(url) }
    }
    PrimaryButton(ScreenLabels.CONTINUE, enabled = !busy, onClick = ::continueStep)
    TextButton(ScreenLabels.LOG_IN_WITH_YOUR_EMAIL, enabled = !busy, onClick = ::logInWithEmail)
    failure?.let { Message(it, isError = true) }
}

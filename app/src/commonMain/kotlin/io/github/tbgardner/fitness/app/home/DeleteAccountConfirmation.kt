package io.github.tbgardner.fitness.app.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.validation.isDeletionConfirmed
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * The confirmation of account deletion (CP-004/BR-6, ARCH-004 D-5): "Confirm deletion" can be pressed only once the user has typed
 * the word DELETE in any capitalisation, checked by the validator of COMP-1 that requestAccountDeletion uses too, and the text is
 * sent as typed. [accountEmail] is only shown. [onDeleted] is called when the API has accepted the
 * deletion. While the request runs it can't be left, so that its answer is not lost; after a failure the user can try again
 * (DES-001 §9 "Failed account deletions": a repeated request is accepted). [onRequested] is called when the user confirms,
 * before the request is sent: the drafts of the account are removed from the device then (CP-005/US-1.AC-8).
 *
 * [warning] is the text of the warning, already loaded by the shell: on the web a text is fetched when first read, and a
 * warning that arrives after the screen moves the fields below it (FLC-042).
 *
 * The shell shows it alone, in place of its screens, so that nothing else can be pressed. It is not a Compose `Dialog`: on
 * the web (Compose Multiplatform 1.10.3) the accessibility tree keeps a closed dialog and never shows the screen again.
 */
@Composable
internal fun DeleteAccountConfirmation(
    apiClient: FitnessApiClient,
    accountEmail: String,
    warning: String,
    onDeleted: () -> Unit,
    onCancel: () -> Unit,
    onRequested: () -> Unit = {},
) {
    var typed by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val confirmed = isDeletionConfirmed(typed)

    fun delete() {
        failure = null
        deleting = true
        // The user has confirmed: what the device kept for the account goes now (CP-005/US-1.AC-8).
        onRequested()
        scope.launch {
            try {
                apiClient.requestAccountDeletion(AccountDeletionRequestDto(typed))
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                failure = Res.string.auth_error_unexpected
                deleting = false
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                failure = Res.string.auth_error_network
                deleting = false
            }
        }
    }

    Title(ScreenLabels.DELETE_YOUR_ACCOUNT)
    Message(warning, isError = false)
    Line(accountEmail)
    LabelledField(ScreenLabels.TYPE_DELETE_TO_CONFIRM, typed, { typed = it }, KeyboardType.Text)
    PrimaryButton(ScreenLabels.CONFIRM_DELETION, enabled = confirmed && !deleting, onClick = ::delete)
    TextButton(ScreenLabels.CANCEL, enabled = !deleting, onClick = onCancel)
    failure?.let { Message(it, isError = true) }
}

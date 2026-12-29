package io.github.tbgardner.fitness.app.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.DestructiveTextButton
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

private const val NOT_FOUND = 404

/**
 * The profile of the signed-in user, read with getProfile each time the screen is shown. A 404 means the account is being
 * deleted: [onAccountGone] signs out (DES-001 §9 "Deleted accounts"). Once the profile is shown, "Delete account" calls
 * [onDeleteAccount] with the account's email. "Log out" is shown here and on no other screen (DES-002 D-5): [onLogOut].
 */
@Composable
internal fun ProfileScreen(
    apiClient: FitnessApiClient,
    onLogOut: () -> Unit,
    onDeleteAccount: (email: String) -> Unit,
    onAccountGone: () -> Unit,
) {
    var email by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    val accountGone by rememberUpdatedState(onAccountGone)

    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(apiClient) {
        try {
            email = apiClient.getProfile().email
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            noticeRequired(e)
            if (e.status == NOT_FOUND) accountGone() else failure = Res.string.auth_error_unexpected
        } catch (e: Throwable) {
            // Not only exceptions: the web's engine reports a failed request as an Error.
            failure = Res.string.auth_error_network
        }
    }

    failure?.let { ErrorCard(it) }
    // The email line keeps its place from the first frame, so "Log out" does not move down when the profile arrives (FLC-041).
    // Until then it is an empty line that a screen reader skips.
    Line(email.orEmpty(), if (email == null) Modifier.clearAndSetSemantics {} else Modifier, centered = true)
    TextButton(ScreenLabels.LOG_OUT, onClick = onLogOut)
    // "Delete account" at the bottom, in the error colour (UXD-002 §3).
    email?.let { accountEmail -> DestructiveTextButton(ScreenLabels.DELETE_ACCOUNT) { onDeleteAccount(accountEmail) } }
}

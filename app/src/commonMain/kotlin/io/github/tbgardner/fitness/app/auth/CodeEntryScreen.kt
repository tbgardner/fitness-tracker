package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_action_send_new_code
import io.github.tbgardner.fitness.app.resources.auth_info_code_sent
import io.github.tbgardner.fitness.app.resources.code_entry_hint
import io.github.tbgardner.fitness.app.ui.Hint
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The code entry shown after sign-up (SPEC-001/US-1.AC-3, AC-11, AC-12, AC-13): confirms the code and signs in with the
 * [password] typed at sign-up, and offers to send a new code. When the sign-in succeeds the session turns signed in and
 * the app leaves this screen; when only the confirmation does, [onVerifiedWithoutSignIn] (DES-001 §3.1).
 */
@Composable
internal fun CodeEntryScreen(cognitoClient: CognitoClient, email: String, password: String, onVerifiedWithoutSignIn: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun show(resource: StringResource, isError: Boolean) {
        message = resource
        messageIsError = isError
    }

    /** Runs one request at a time, without the last request's message. */
    fun request(block: suspend () -> Unit) {
        message = null
        busy = true
        scope.launch {
            block()
            busy = false
        }
    }

    fun verify() = request {
        when (val result = cognitoClient.confirmSignUpAndSignIn(email, code.trim(), password)) {
            is AuthResult.Success -> if (result.value == AuthSuccess.Verified) onVerifiedWithoutSignIn()
            is AuthResult.Failure -> show(result.error.message, isError = true)
        }
    }

    fun sendNewCode() = request {
        when (val result = cognitoClient.resendCode(email)) {
            is AuthResult.Success -> show(Res.string.auth_info_code_sent, isError = false)
            is AuthResult.Failure -> show(result.error.message, isError = true)
        }
    }

    Wordmark()
    Title("Check your email")
    Hint(Res.string.code_entry_hint)
    LabelledField(ScreenLabels.CODE, code, { code = it }, KeyboardType.Number)
    PrimaryButton(ScreenLabels.VERIFY, enabled = !busy, onClick = ::verify)
    TextButton(stringResource(Res.string.auth_action_send_new_code), enabled = !busy, onClick = ::sendNewCode)
    // Below the buttons: a message that arrives never moves a button away from under the user's pointer.
    message?.let { Message(it, messageIsError, centered = true) }
}

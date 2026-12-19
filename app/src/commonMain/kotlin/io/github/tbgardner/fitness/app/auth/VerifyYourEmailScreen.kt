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
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Verify your email", reached from the login screen (SPEC-001/US-1.AC-6 to AC-11): the email and the 6-digit code, and the
 * offer to send a new code, which is also the one next to the expired-code error. It uses only resendCode and confirmSignUp
 * and never signs in (DES-001 §3.1): after [onVerified] the user logs in. What it shows depends only on the client's result,
 * which is the same whether or not the email has an account.
 */
@Composable
internal fun VerifyYourEmailScreen(cognitoClient: CognitoClient, onVerified: () -> Unit, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun show(resource: StringResource, isError: Boolean) {
        message = resource
        messageIsError = isError
    }

    /** Runs one request at a time for the entered email, if it has the form of one, without the last request's message. */
    fun request(block: suspend (address: String) -> Unit) {
        // A space that a keyboard's suggestion leaves around the address is not part of it.
        val address = email.trim()
        if (!hasEmailFormat(address)) {
            // The Design gives a malformed email no message of its own: the catch-all one (SA-2, Q-TASK-35-1).
            show(AuthError.Unexpected.message, isError = true)
            return
        }
        message = null
        busy = true
        scope.launch {
            block(address)
            busy = false
        }
    }

    fun verify() = request { address ->
        when (val result = cognitoClient.confirmSignUp(address, code.trim())) {
            is AuthResult.Success -> onVerified()
            is AuthResult.Failure -> show(result.error.message, isError = true)
        }
    }

    fun sendNewCode() = request { address ->
        when (val result = cognitoClient.resendCode(address)) {
            is AuthResult.Success -> show(Res.string.auth_info_code_sent, isError = false)
            is AuthResult.Failure -> show(result.error.message, isError = true)
        }
    }

    Wordmark()
    Title(ScreenLabels.VERIFY_YOUR_EMAIL)
    LabelledField(ScreenLabels.EMAIL, email, { email = it }, KeyboardType.Email)
    LabelledField(ScreenLabels.CODE, code, { code = it }, KeyboardType.Number)
    PrimaryButton(ScreenLabels.VERIFY, enabled = !busy, onClick = ::verify)
    val sendNewCodeOffer = stringResource(Res.string.auth_action_send_new_code)
    TextButton(sendNewCodeOffer, enabled = !busy, accessibilityLabel = sendNewCodeOffer, onClick = ::sendNewCode)
    TextButton(ScreenLabels.BACK, enabled = !busy, onClick = onBack)
    // Below the buttons: a message that arrives never moves a button away from under the user's pointer.
    message?.let { Message(it, messageIsError, centered = true) }
}

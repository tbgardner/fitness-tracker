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
import io.github.tbgardner.fitness.shared.validation.isValidPassword
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The password reset behind "Forgot password" (SPEC-001/US-2.AC-5, AC-8), in two steps: the email, to which a code is sent,
 * then the code with the new password. The new password meets the rule before Cognito is asked (DES-001 §3.1). It never
 * signs in: after [onPasswordChanged] the user logs in with the new password.
 */
@Composable
internal fun ForgotPasswordScreen(cognitoClient: CognitoClient, onPasswordChanged: () -> Unit, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<StringResource?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var codeExpired by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun show(resource: StringResource, isError: Boolean) {
        message = resource
        messageIsError = isError
    }

    fun showError(error: AuthError) {
        codeExpired = error == AuthError.ExpiredCode
        show(error.message, isError = true)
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

    // A space that a keyboard's suggestion leaves around the address is not part of it.
    fun sendCode() = request {
        when (val result = cognitoClient.startPasswordReset(email.trim())) {
            is AuthResult.Success -> {
                codeSent = true
                codeExpired = false
                show(Res.string.auth_info_code_sent, isError = false)
            }
            is AuthResult.Failure -> showError(result.error)
        }
    }

    fun changePassword() {
        if (!isValidPassword(newPassword)) {
            showError(AuthError.PasswordRule)
            return
        }
        request {
            when (val result = cognitoClient.confirmPasswordReset(email.trim(), code.trim(), newPassword)) {
                is AuthResult.Success -> onPasswordChanged()
                is AuthResult.Failure -> showError(result.error)
            }
        }
    }

    Wordmark()
    Title(ScreenLabels.FORGOT_PASSWORD)
    if (codeSent) {
        // The email is no longer editable: the code belongs to it.
        LabelledField(ScreenLabels.CODE, code, { code = it }, KeyboardType.Number)
        LabelledField(ScreenLabels.NEW_PASSWORD, newPassword, { newPassword = it }, KeyboardType.Password)
        PrimaryButton(ScreenLabels.CHANGE_PASSWORD, enabled = !busy, onClick = ::changePassword)
        if (codeExpired) {
            TextButton(stringResource(Res.string.auth_action_send_new_code), enabled = !busy, onClick = ::sendCode)
        }
    } else {
        LabelledField(ScreenLabels.EMAIL, email, { email = it }, KeyboardType.Email)
        PrimaryButton(ScreenLabels.SEND_RESET_CODE, enabled = !busy, onClick = ::sendCode)
    }
    TextButton(ScreenLabels.BACK, enabled = !busy, onClick = onBack)
    // Below the buttons: a message that arrives never moves a button away from under the user's pointer.
    message?.let { Message(it, messageIsError, centered = true) }
}

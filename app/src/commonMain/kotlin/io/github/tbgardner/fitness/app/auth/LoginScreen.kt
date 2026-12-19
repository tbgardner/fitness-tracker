package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * The first screen of a signed-out user (SPEC-001/US-2.AC-1, AC-2, AC-6, AC-7). When the sign-in succeeds the session turns
 * signed in and the app leaves this screen. [notice] says what led here, for example that the password has been changed.
 */
@Composable
internal fun LoginScreen(
    cognitoClient: CognitoClient,
    notice: StringResource?,
    onSignUp: () -> Unit,
    onForgotPassword: () -> Unit,
    onVerifyYourEmail: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf(notice) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun logIn() {
        message = null
        busy = true
        // A space that a keyboard's suggestion leaves around the address is not part of it.
        val address = email.trim()
        val chosen = password
        scope.launch {
            val result = cognitoClient.signIn(address, chosen)
            if (result is AuthResult.Failure) {
                message = result.error.message
                messageIsError = true
            }
            busy = false
        }
    }

    Wordmark()
    LabelledField(ScreenLabels.EMAIL, email, { email = it }, KeyboardType.Email)
    LabelledField(ScreenLabels.PASSWORD, password, { password = it }, KeyboardType.Password)
    PrimaryButton(ScreenLabels.LOG_IN, enabled = !busy, onClick = ::logIn)
    TextButton(ScreenLabels.FORGOT_PASSWORD, enabled = !busy, onClick = onForgotPassword)
    TextButton(ScreenLabels.VERIFY_YOUR_EMAIL, enabled = !busy, onClick = onVerifyYourEmail)
    TextButton(ScreenLabels.SIGN_UP, enabled = !busy, onClick = onSignUp)
    // Below the fields and buttons: a message never moves a button, and its words ("email", "password") never come before
    // those of the fields.
    message?.let { Message(it, messageIsError, centered = true) }
}

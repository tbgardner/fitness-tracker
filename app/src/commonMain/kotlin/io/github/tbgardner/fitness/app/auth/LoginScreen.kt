package io.github.tbgardner.fitness.app.auth

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.auth.AuthError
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
    providerSignIn: ProviderSignInLauncher = ProviderSignInLauncher.Unavailable,
    providerOutcome: AuthError? = null,
    appleNote: Boolean = false,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf(notice) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val provider = rememberProviderSignInState(providerSignIn, providerOutcome, appleNote)
    val locked = busy || provider.busy

    fun logIn() {
        message = null
        provider.clear()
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
    // 24 dp between the wordmark and the first button, 12 dp elsewhere (UXD-004 §3).
    Spacer(Modifier.height(12.dp))
    ProviderSignInSection(provider, locked) { message = null }
    LabelledField(ScreenLabels.EMAIL, email, { email = it }, KeyboardType.Email, enabled = !locked)
    LabelledField(ScreenLabels.PASSWORD, password, { password = it }, KeyboardType.Password, enabled = !locked)
    PrimaryButton(ScreenLabels.LOG_IN, enabled = !locked, onClick = ::logIn)
    TextButton(ScreenLabels.FORGOT_PASSWORD, enabled = !locked, onClick = onForgotPassword)
    TextButton(ScreenLabels.VERIFY_YOUR_EMAIL, enabled = !locked, onClick = onVerifyYourEmail)
    TextButton(ScreenLabels.SIGN_UP, enabled = !locked, onClick = onSignUp)
    // Below the fields and buttons: a message never moves a button, and its words ("email", "password") never come before
    // those of the fields.
    message?.let { Message(it, messageIsError, centered = true) }
}

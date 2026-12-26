package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.BuildConfigurationValues
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_password_rule
import io.github.tbgardner.fitness.app.resources.sign_up_password_hint
import io.github.tbgardner.fitness.app.resources.sign_up_privacy_required
import io.github.tbgardner.fitness.app.ui.Hint
import io.github.tbgardner.fitness.app.ui.LabelledCheckbox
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
import org.jetbrains.compose.resources.stringResource

/**
 * The privacy-notice version sent with a sign-up (D-7): the version of the notice PLAN-001/TASK-33 publishes at /privacy
 * (FLC-009, Q-TASK-33-3). A new notice version changes it here.
 */
internal const val PRIVACY_NOTICE_VERSION = "2026-12-26"

/** The published notice for a web app address, or null without one (FLC-009, Q-TASK-33-4). */
internal fun privacyNoticeUrl(webAppUrl: String): String? = webAppUrl.trim().trimEnd('/').takeIf { it.isNotEmpty() }?.plus("/privacy")

/**
 * The sign-up form (SPEC-001/US-1.AC-1, AC-2, AC-4, AC-5). It calls Cognito only with the privacy notice accepted and a
 * password that meets the rule.
 */
@Composable
internal fun SignUpScreen(
    cognitoClient: CognitoClient,
    onSignedUp: (email: String, password: String) -> Unit,
    onLogIn: () -> Unit,
    onForgotPassword: () -> Unit,
    providerSignIn: ProviderSignInLauncher = ProviderSignInLauncher.Unavailable,
    providerOutcome: AuthError? = null,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var privacyMissing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AuthError?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val provider = rememberProviderSignInState(providerSignIn, providerOutcome)
    val locked = busy || provider.busy

    fun submit() {
        provider.clear()
        privacyMissing = !accepted
        error = if (isValidPassword(password)) null else AuthError.PasswordRule
        if (privacyMissing || error != null) return
        // A space that a keyboard's suggestion leaves around the address is not part of it.
        val address = email.trim()
        val chosen = password
        busy = true
        scope.launch {
            when (val result = cognitoClient.signUp(address, chosen, PRIVACY_NOTICE_VERSION)) {
                is AuthResult.Success -> onSignedUp(address, chosen)
                is AuthResult.Failure -> error = result.error
            }
            busy = false
        }
    }

    Wordmark()
    Title("Create your account")
    // The two buttons work without the privacy-notice checkbox: their users accept on the notice step (UXD-004 §3).
    ProviderSignInSection(provider, locked) {
        error = null
        privacyMissing = false
    }
    LabelledField(ScreenLabels.EMAIL, email, { email = it }, KeyboardType.Email, enabled = !locked)
    LabelledField(ScreenLabels.PASSWORD, password, { password = it }, KeyboardType.Password, enabled = !locked)
    if (error == AuthError.PasswordRule) {
        Message(Res.string.auth_error_password_rule, isError = true)
    } else {
        Hint(Res.string.sign_up_password_hint)
    }
    val privacyRequired = stringResource(Res.string.sign_up_privacy_required)
    LabelledCheckbox(
        label = ScreenLabels.PRIVACY_NOTICE_CHECKBOX,
        checked = accepted,
        onCheckedChange = {
            accepted = it
            if (it) privacyMissing = false
        },
        errorMessage = privacyRequired.takeIf { privacyMissing },
        enabled = !locked,
    )
    if (privacyMissing) Message(Res.string.sign_up_privacy_required, isError = true)
    privacyNoticeUrl(BuildConfigurationValues.WEB_APP_URL)?.let { url ->
        val uriHandler = LocalUriHandler.current
        TextButton(ScreenLabels.READ_THE_NOTICE, enabled = !locked) { uriHandler.openUri(url) }
    }
    error?.takeIf { it != AuthError.PasswordRule }?.let { Message(it.message, isError = true, centered = true) }
    if (error == AuthError.AccountExists) {
        TextButton(ScreenLabels.LOG_IN, enabled = !locked, onClick = onLogIn)
        TextButton(ScreenLabels.FORGOT_PASSWORD, enabled = !locked, onClick = onForgotPassword)
    }
    PrimaryButton(ScreenLabels.SIGN_UP, enabled = !locked, onClick = ::submit)
    // With an existing account the two offers above are the ways on.
    if (error != AuthError.AccountExists) TextButton(ScreenLabels.BACK, enabled = !locked, onClick = onLogIn)
}

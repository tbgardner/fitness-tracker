package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_info_password_changed
import io.github.tbgardner.fitness.app.resources.auth_info_verified_log_in
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import org.jetbrains.compose.resources.StringResource

/** The screens of a signed-out user. */
private sealed interface AuthScreen {
    data class Login(val notice: StringResource? = null) : AuthScreen

    data object SignUp : AuthScreen

    /** Not a data class: its `toString` must never show the password (SPEC-001/NFR-8). */
    class CodeEntry(val email: String, val password: String) : AuthScreen

    data object VerifyYourEmail : AuthScreen

    data object ForgotPassword : AuthScreen
}

/**
 * Which auth screen is shown. The state, and with it the password typed at sign-up, is kept with `remember` only: it is in
 * memory, never in storage or saved instance state, so an app restart always loses it (DES-001 §3.1, confirmSignUpAndSignIn).
 */
@Composable
internal fun AuthFlow(
    cognitoClient: CognitoClient,
    firstNotice: StringResource? = null,
    providerSignIn: ProviderSignInLauncher = ProviderSignInLauncher.Unavailable,
) {
    var screen by remember { mutableStateOf<AuthScreen>(AuthScreen.Login(firstNotice)) }
    when (val current = screen) {
        is AuthScreen.Login -> LoginScreen(
            cognitoClient = cognitoClient,
            notice = current.notice,
            onSignUp = { screen = AuthScreen.SignUp },
            onForgotPassword = { screen = AuthScreen.ForgotPassword },
            onVerifyYourEmail = { screen = AuthScreen.VerifyYourEmail },
            providerSignIn = providerSignIn,
        )
        AuthScreen.SignUp -> SignUpScreen(
            cognitoClient = cognitoClient,
            onSignedUp = { email, password -> screen = AuthScreen.CodeEntry(email, password) },
            onLogIn = { screen = AuthScreen.Login() },
            onForgotPassword = { screen = AuthScreen.ForgotPassword },
            providerSignIn = providerSignIn,
        )
        is AuthScreen.CodeEntry -> CodeEntryScreen(
            cognitoClient = cognitoClient,
            email = current.email,
            password = current.password,
            onVerifiedWithoutSignIn = { screen = AuthScreen.Login(Res.string.auth_info_verified_log_in) },
        )
        AuthScreen.VerifyYourEmail -> VerifyYourEmailScreen(
            cognitoClient = cognitoClient,
            onVerified = { screen = AuthScreen.Login(Res.string.auth_info_verified_log_in) },
            onBack = { screen = AuthScreen.Login() },
        )
        AuthScreen.ForgotPassword -> ForgotPasswordScreen(
            cognitoClient = cognitoClient,
            onPasswordChanged = { screen = AuthScreen.Login(Res.string.auth_info_password_changed) },
            onBack = { screen = AuthScreen.Login() },
        )
    }
}

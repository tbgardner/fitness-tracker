package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

// The screens that sign-up leads to and PLAN-001/TASK-30 builds (login, password reset, the signed-in screens). Here they
// have only what the sign-up journeys need.

/** The first screen of a signed-out user; the login form comes with PLAN-001/TASK-30. */
@Composable
internal fun LoginScreen(notice: StringResource?, onSignUp: () -> Unit) {
    Title("Fitness tracker")
    notice?.let { Message(it, isError = false) }
    PrimaryButton(ScreenLabels.SIGN_UP, enabled = true, onClick = onSignUp)
}

/** Where the offer "Forgot password" leads; the password reset comes with PLAN-001/TASK-30. */
@Composable
internal fun ForgotPasswordScreen(onBack: () -> Unit) {
    Title(ScreenLabels.FORGOT_PASSWORD)
    TextButton(ScreenLabels.BACK, onClick = onBack)
}

/** The screen of a signed-in user; the navigation shell comes with PLAN-001/TASK-30. */
@Composable
internal fun SignedInScreen(cognitoClient: CognitoClient) {
    val scope = rememberCoroutineScope()
    Title("Fitness tracker")
    TextButton(ScreenLabels.LOG_OUT) { scope.launch { cognitoClient.signOut() } }
}

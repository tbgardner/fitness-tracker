package io.github.tbgardner.fitness.acceptance.ui.support

import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The COMP-1 Cognito client faked by its public results (TST-001 ui level, DES-001 §3.1): each operation returns the result the
 * test scripted, and the call is recorded. An operation the test did not script fails with [AuthError.Unexpected], so a screen that
 * calls it by mistake shows a clear failure. The session stays signed out: this fake never issues tokens.
 */
class ScriptedCognitoClient : CognitoClient {
    private val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val session: StateFlow<SessionState> = state

    /** The operations called so far, in order, each as `name(email)`; codes and passwords are never recorded. */
    val calls = mutableListOf<String>()

    var onSignUp: () -> AuthResult<AuthSuccess.PendingVerification> = { AuthResult.Failure(AuthError.Unexpected) }
    var onConfirmSignUpAndSignIn: () -> AuthResult<AuthSuccess.SignUpConfirmation> = { AuthResult.Failure(AuthError.Unexpected) }
    var onConfirmSignUp: () -> AuthResult<AuthSuccess.Verified> = { AuthResult.Failure(AuthError.Unexpected) }
    var onResendCode: () -> AuthResult<AuthSuccess.CodeSent> = { AuthResult.Failure(AuthError.Unexpected) }

    /** The email of the last call of [operation], or null when it was not called. */
    fun lastEmail(operation: String): String? = calls.lastOrNull { it.startsWith("$operation(") }?.substringAfter('(')?.dropLast(1)

    fun called(operation: String): Boolean = calls.any { it.startsWith("$operation(") }

    override suspend fun signUp(
        email: String,
        password: String,
        privacyNoticeVersion: String,
    ): AuthResult<AuthSuccess.PendingVerification> {
        calls += "signUp($email)"
        return onSignUp()
    }

    override suspend fun confirmSignUpAndSignIn(email: String, code: String, password: String): AuthResult<AuthSuccess.SignUpConfirmation> {
        calls += "confirmSignUpAndSignIn($email)"
        return onConfirmSignUpAndSignIn()
    }

    override suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified> {
        calls += "confirmSignUp($email)"
        return onConfirmSignUp()
    }

    override suspend fun resendCode(email: String): AuthResult<AuthSuccess.CodeSent> {
        calls += "resendCode($email)"
        return onResendCode()
    }

    override suspend fun signIn(email: String, password: String): AuthResult<AuthSuccess.SignedIn> {
        calls += "signIn($email)"
        return AuthResult.Failure(AuthError.Unexpected)
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> = AuthResult.Success(AuthSuccess.SignedOut)

    override suspend fun startPasswordReset(email: String): AuthResult<AuthSuccess.CodeSent> {
        calls += "startPasswordReset($email)"
        return AuthResult.Failure(AuthError.Unexpected)
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): AuthResult<AuthSuccess.PasswordChanged> {
        calls += "confirmPasswordReset($email)"
        return AuthResult.Failure(AuthError.Unexpected)
    }

    override suspend fun accessToken(): AuthResult<AccessToken> = AuthResult.Failure(AuthError.SessionExpired)
}

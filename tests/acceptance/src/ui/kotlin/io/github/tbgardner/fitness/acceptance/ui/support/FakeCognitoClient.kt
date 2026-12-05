package io.github.tbgardner.fitness.acceptance.ui.support

import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One call the app made on the faked client. Passwords and codes are test data from the cases, never real ones. */
data class Call(val operation: String, val email: String? = null, val password: String? = null, val code: String? = null)

/**
 * The COMP-1 Cognito client faked by its public results (DES-001 §3.1, TST-001 levels: ui): each operation returns the result
 * the test set, and every call is recorded. The session stays signed out until a test lets a sign-in succeed.
 */
class FakeCognitoClient : CognitoClient {
    private val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val session: StateFlow<SessionState> = state

    val calls = mutableListOf<Call>()

    var signUpResult: AuthResult<AuthSuccess.PendingVerification> = AuthResult.Success(AuthSuccess.PendingVerification)
    var signInResult: AuthResult<AuthSuccess.SignedIn> = AuthResult.Success(AuthSuccess.SignedIn)
    var startPasswordResetResult: AuthResult<AuthSuccess.CodeSent> = AuthResult.Success(AuthSuccess.CodeSent)
    var confirmPasswordResetResult: AuthResult<AuthSuccess.PasswordChanged> = AuthResult.Success(AuthSuccess.PasswordChanged)

    /** The calls of one operation. */
    fun callsOf(operation: String): List<Call> = calls.filter { it.operation == operation }

    override suspend fun signUp(
        email: String,
        password: String,
        privacyNoticeVersion: String,
    ): AuthResult<AuthSuccess.PendingVerification> {
        calls += Call("signUp", email, password)
        return signUpResult
    }

    override suspend fun confirmSignUpAndSignIn(
        email: String,
        code: String,
        password: String,
    ): AuthResult<AuthSuccess.SignUpConfirmation> {
        calls += Call("confirmSignUpAndSignIn", email, password, code)
        return AuthResult.Failure(AuthError.InvalidCode)
    }

    override suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified> {
        calls += Call("confirmSignUp", email, code = code)
        return AuthResult.Failure(AuthError.InvalidCode)
    }

    override suspend fun resendCode(email: String): AuthResult<AuthSuccess.CodeSent> {
        calls += Call("resendCode", email)
        return AuthResult.Success(AuthSuccess.CodeSent)
    }

    override suspend fun signIn(email: String, password: String): AuthResult<AuthSuccess.SignedIn> {
        calls += Call("signIn", email, password)
        if (signInResult is AuthResult.Success) state.value = SessionState.SignedIn("user-1", email)
        return signInResult
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> {
        calls += Call("signOut")
        state.value = SessionState.SignedOut
        return AuthResult.Success(AuthSuccess.SignedOut)
    }

    override suspend fun startPasswordReset(email: String): AuthResult<AuthSuccess.CodeSent> {
        calls += Call("startPasswordReset", email)
        return startPasswordResetResult
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): AuthResult<AuthSuccess.PasswordChanged> {
        calls += Call("confirmPasswordReset", email, newPassword, code)
        return confirmPasswordResetResult
    }

    override suspend fun accessToken(): AuthResult<AccessToken> = if (state.value is SessionState.SignedIn) {
        AuthResult.Success(
            AccessToken("fake-access-token"),
        )
    } else {
        AuthResult.Failure(AuthError.SessionExpired)
    }
}

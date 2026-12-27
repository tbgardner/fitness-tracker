package io.github.tbgardner.fitness.acceptance.ui.support

import io.github.tbgardner.fitness.app.auth.ProviderSignInLauncher
import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One call the app made on the faked client. Passwords and codes are test data from the cases, never real ones. */
data class Call(
    val operation: String,
    val email: String? = null,
    val password: String? = null,
    val code: String? = null,
    val privacyNoticeVersion: String? = null,
)

/**
 * The COMP-1 Cognito client faked by its public results (DES-001 §3.1, TST-001 levels: ui): each operation returns the result
 * the test set, and every call is recorded. The session stays signed out until a test lets a sign-in succeed.
 */
class FakeCognitoClient : CognitoClient {
    private val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val session: StateFlow<SessionState> = state

    val calls = mutableListOf<Call>()

    /**
     * The user id of the session an email gets (PLAN-005/TASK-5: two users on one device). An email without an entry gets
     * "user-1", as before. The app keys the drafts of a user by this id (ARCH-005 §3.1).
     */
    val userIds = mutableMapOf<String, String>()

    private fun userIdOf(email: String) = userIds[email] ?: "user-1"

    /** The privacy-notice version each account has stored (the sign-up's `custom:privacy_version`), by email (PLAN-003/TASK-3). */
    private val storedVersions = mutableMapOf<String, String>()

    /** Sets the version a verified account stored when it signed up, for a case that logs in with an older one (TC-3.5.1). */
    fun setStoredPrivacyNoticeVersion(email: String, version: String) {
        storedVersions[email] = version
    }

    /** The version stored for [email]: the one set, or the one its sign-up sent; null for an unknown account. */
    fun storedPrivacyNoticeVersion(email: String): String? = storedVersions[email]

    /** The versions the sign-ups sent, in order. */
    fun privacyNoticeVersionsSent(): List<String> = callsOf("signUp").mapNotNull { it.privacyNoticeVersion }

    /**
     * The result the shared provider client (beginProviderSignIn, completeProviderSignIn) gives next (PLAN-004/TASK-7). The app
     * root reads it through [providerSignIn], which [setAppContent] passes as the platform's call (PLAN-004/TASK-20, SA-6).
     */
    var providerOutcome: ProviderOutcome = ProviderOutcome.Success

    /**
     * The platform's provider call as the faked outcome gives it: a success (also [ProviderOutcome.NoticeRequired], which the
     * API fake turns into the 403 of the notice step) signs the user in, as the shared client does; the other outcomes fail.
     */
    val providerSignIn = ProviderSignInLauncher {
        calls += Call("providerSignIn")
        when (providerOutcome) {
            ProviderOutcome.Success, ProviderOutcome.NoticeRequired -> {
                state.value = SessionState.SignedIn("user-1", "provider.user@example.com")
                AuthResult.Success(AuthSuccess.SignedIn)
            }
            ProviderOutcome.Cancelled -> AuthResult.Failure(AuthError.ProviderCancelled)
            ProviderOutcome.Failed, ProviderOutcome.AccountExists -> AuthResult.Failure(AuthError.ProviderFailed)
        }
    }

    var signUpResult: AuthResult<AuthSuccess.PendingVerification> = AuthResult.Success(AuthSuccess.PendingVerification)

    /** The result of the code entry after a sign-up; a failure by default, as before; a success signs the user in (TC-4.2.1). */
    var confirmSignUpAndSignInResult: AuthResult<AuthSuccess.SignUpConfirmation> = AuthResult.Failure(AuthError.InvalidCode)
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
        calls += Call("signUp", email, password, privacyNoticeVersion = privacyNoticeVersion)
        if (signUpResult is AuthResult.Success) storedVersions[email] = privacyNoticeVersion
        return signUpResult
    }

    override suspend fun confirmSignUpAndSignIn(
        email: String,
        code: String,
        password: String,
    ): AuthResult<AuthSuccess.SignUpConfirmation> {
        calls += Call("confirmSignUpAndSignIn", email, password, code)
        if ((confirmSignUpAndSignInResult as? AuthResult.Success)?.value is AuthSuccess.SignedIn) {
            state.value =
                SessionState.SignedIn(userIdOf(email), email)
        }
        return confirmSignUpAndSignInResult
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
        if (signInResult is AuthResult.Success) state.value = SessionState.SignedIn(userIdOf(email), email)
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

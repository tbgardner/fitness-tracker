package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.flow.StateFlow

/**
 * The Cognito configuration a [CognitoClient] is created with (DES-001 §3.1 "Construction"). Each app build passes the dev or
 * prod values from its build configuration; acceptance tests pass the dev pool's values. The values come from the CDK stack
 * outputs and are not secrets: the app client is a public client without a client secret.
 */
data class CognitoConfig(val region: String, val userPoolId: String, val appClientId: String)

/**
 * The COMP-1 Cognito client (DES-001 §3.1, D-11): the only way the apps and the acceptance tests reach Cognito (COMP-4).
 * Every operation returns an [AuthResult]: success with the value named in DES-001 §3.1, or failure with one [AuthError].
 * SRP maths, HTTPS calls and token refresh are internal.
 */
interface CognitoClient {
    /** The session state, published and updated on every change (DES-001 §3.1 "Session"). */
    val session: StateFlow<SessionState>

    /** Creates the Cognito user with the accepted privacy-notice version (D-7); Cognito emails the 6-digit code. */
    suspend fun signUp(email: String, password: String, privacyNoticeVersion: String): AuthResult<AuthSuccess.PendingVerification>

    /**
     * Confirms the code, then signs in with SRP, for the code entry shown right after sign-up while the password is still in
     * memory. If the code is confirmed but the sign-in step fails, the result is [AuthSuccess.Verified], never a sign-in error.
     */
    suspend fun confirmSignUpAndSignIn(email: String, code: String, password: String): AuthResult<AuthSuccess.SignUpConfirmation>

    /** Confirms the code without any sign-in attempt ("Verify your email"); the user is not logged in. */
    suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified>

    /** Asks Cognito to send a new sign-up code; [AuthSuccess.CodeSent] whether the email has a pending account, a verified account or none. */
    suspend fun resendCode(email: String): AuthResult<AuthSuccess.CodeSent>

    /** SRP sign-in (D-11); stores the tokens. */
    suspend fun signIn(email: String, password: String): AuthResult<AuthSuccess.SignedIn>

    /** Revokes the refresh token, deletes the stored tokens and sets the session to signed out; succeeds even if revocation fails. */
    suspend fun signOut(): AuthResult<AuthSuccess.SignedOut>

    /** Cognito emails a reset code; the result never reveals whether the email has an account. */
    suspend fun startPasswordReset(email: String): AuthResult<AuthSuccess.CodeSent>

    /** Sets the new password; the user then signs in with [signIn]. */
    suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): AuthResult<AuthSuccess.PasswordChanged>

    /**
     * Returns the stored access token, refreshing it first when it has expired or expires within 60 seconds. If the refresh is
     * rejected, the stored tokens are deleted, the session becomes signed out and the result is [AuthError.SessionExpired].
     */
    suspend fun accessToken(): AuthResult<AccessToken>

    /**
     * Reads the token storage again after another tab changed it (ARCH-007 D-4). A login that is gone signs this client out at
     * once, without a request; another user's login is reported and left to the caller; anything else changes nothing. A client
     * whose storage nobody else writes has nothing to read: it answers [StorageChange.Unchanged].
     */
    suspend fun storageChanged(): StorageChange = StorageChange.Unchanged
}

/** What [CognitoClient.storageChanged] found (ARCH-007 D-4). */
enum class StorageChange {
    /** Nothing that this client must act on: the same user's login (perhaps a newer one), or a client that is signed out. */
    Unchanged,

    /** The login is gone: the session is signed out now. */
    SignedOut,

    /** Another user's login is stored while this client is signed in: the page must load itself again (CP-007/BR-3). */
    OtherUser,
}

/** Creates the Cognito client with its [config] and [tokenStorage]; nothing is built into it (DES-001 §3.1 "Construction"). */
fun CognitoClient(config: CognitoConfig, tokenStorage: TokenStorage): CognitoClient = DefaultCognitoClient(config, tokenStorage)

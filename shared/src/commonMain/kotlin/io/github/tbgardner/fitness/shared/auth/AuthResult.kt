package io.github.tbgardner.fitness.shared.auth

/** The result of a [CognitoClient] operation: success with a value, or failure with one auth error (DES-001 §3.1). */
sealed interface AuthResult<out T> {
    data class Success<out T>(val value: T) : AuthResult<T>

    data class Failure(val error: AuthError) : AuthResult<Nothing>
}

/** The auth error cases of DES-001 §3.1 "Auth errors": one closed set; screens choose the text for each case. */
enum class AuthError {
    /** The one generic login error: wrong password, unknown email, or an unverified account (signIn only). */
    InvalidCredentials,

    /** Sign-up with an email that already has an account. */
    AccountExists,

    /** The password breaks the password rule (a safety net behind the COMP-1 validators). */
    PasswordRule,

    /** Wrong verification or reset code, or a code for an email with no pending account or no account. */
    InvalidCode,

    /** The code has expired; a new one is needed. */
    ExpiredCode,

    /** Too many attempts; the same for every email. */
    TooManyAttempts,

    /** The refresh token is no longer valid; the session is now signed out. */
    SessionExpired,

    /** Cognito could not be reached. */
    Network,

    /** Any other Cognito answer. */
    Unexpected,

    /**
     * The user closed the provider's sheet or page, or the callback has error=access_denied or user_cancelled_authorize
     * (ARCH-004 §3.1).
     */
    ProviderCancelled,

    /**
     * The provider sign-in failed: the sheet can't open, no network, another state, the token call failed, or any other callback error
     * (ARCH-004 §3.1, D-3).
     */
    ProviderFailed,
}

/**
 * The success values of the operations (DES-001 §3.1 "Operations"). They carry no tokens. They are nested, so that
 * [AuthSuccess.SignedIn] and [AuthSuccess.SignedOut] are never mixed up with [SessionState.SignedIn] and [SessionState.SignedOut].
 */
object AuthSuccess {
    /** signUp: the account is created and waits for its code. */
    data object PendingVerification

    /** The success values of confirmSignUpAndSignIn: [SignedIn], or [Verified] when the sign-in step after the confirmation fails. */
    sealed interface SignUpConfirmation

    /** signIn and confirmSignUpAndSignIn: the user is logged in. */
    data object SignedIn : SignUpConfirmation

    /** confirmSignUp, and confirmSignUpAndSignIn when its sign-in step fails: the account is verified and nobody is signed in. */
    data object Verified : SignUpConfirmation

    /** resendCode and startPasswordReset: a code was asked for. */
    data object CodeSent

    /** signOut: the session is signed out. */
    data object SignedOut

    /** confirmPasswordReset: the new password is set. */
    data object PasswordChanged
}

/** accessToken: a valid access token for the `Authorization` header. Its [toString] never shows the token (SPEC-001/NFR-8). */
class AccessToken(val value: String) {
    override fun equals(other: Any?): Boolean = other is AccessToken && other.value == value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = "AccessToken(***)"
}

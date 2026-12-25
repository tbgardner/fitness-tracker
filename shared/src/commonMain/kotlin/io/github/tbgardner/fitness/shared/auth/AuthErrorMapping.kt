package io.github.tbgardner.fitness.shared.auth

/*
 * The mapping of Cognito's answers to the auth error cases (DES-001 §3.1 "Auth errors", "No account enumeration", "Too many
 * attempts"). It never depends on anything but the operation, the exception name and, for the sign-in lockout, its message.
 */

/** The operations that have their own mapping rules. */
internal enum class CognitoOperation {
    SignUp,

    /** ConfirmSignUp, also as the confirm step of confirmSignUpAndSignIn. */
    ConfirmSignUp,
    ResendCode,
    SignIn,
    StartPasswordReset,
    ConfirmPasswordReset,

    /** The refresh in accessToken. */
    TokenRefresh,
}

private const val LOCKOUT_MESSAGE = "Password attempts exceeded"

private const val NOT_AUTHORIZED = "NotAuthorizedException"
private const val USER_NOT_FOUND = "UserNotFoundException"
private const val INVALID_PARAMETER = "InvalidParameterException"
private const val EXPIRED_CODE = "ExpiredCodeException"
private const val LAMBDA_VALIDATION = "UserLambdaValidationException"

/** The message the pre-sign-up trigger refuses a password sign-up with when the email has a provider account (ARCH-004 D-3). */
private const val ACCOUNT_EXISTS_MESSAGE = "ACCOUNT_EXISTS"

/**
 * True when resendCode or startPasswordReset must answer *code sent*, so that the result never reveals whether the email has an
 * account (SPEC-001/US-1.AC-8; DES-001 §3.1 "Operations").
 */
internal fun meansCodeSent(operation: CognitoOperation, code: String): Boolean =
    (operation == CognitoOperation.ResendCode || operation == CognitoOperation.StartPasswordReset) &&
        (code == USER_NOT_FOUND || code == NOT_AUTHORIZED || code == INVALID_PARAMETER)

/** The auth error of a Cognito exception [code] in [operation]. */
internal fun authErrorOf(operation: CognitoOperation, code: String, message: String = ""): AuthError {
    when (operation) {
        CognitoOperation.SignUp ->
            if (code == LAMBDA_VALIDATION && ACCOUNT_EXISTS_MESSAGE in message) return AuthError.AccountExists
        CognitoOperation.SignIn ->
            when (code) {
                NOT_AUTHORIZED ->
                    return if (LOCKOUT_MESSAGE in message) AuthError.TooManyAttempts else AuthError.InvalidCredentials
                USER_NOT_FOUND, "UserNotConfirmedException", "PasswordResetRequiredException" -> return AuthError.InvalidCredentials
            }
        // ExpiredCodeException too: the dev pool answers it for a verified and an unknown email, the same as for an expired code,
        // so an expired code shows the one wrong-or-expired error (SPEC-001/US-1.AC-9, US-1.AC-10; FLC-014).
        CognitoOperation.ConfirmSignUp ->
            if (code == USER_NOT_FOUND || code == NOT_AUTHORIZED || code == INVALID_PARAMETER || code == EXPIRED_CODE) {
                return AuthError.InvalidCode
            }
        CognitoOperation.ConfirmPasswordReset ->
            if (code == USER_NOT_FOUND || code == NOT_AUTHORIZED) return AuthError.InvalidCode
        else -> Unit
    }
    return when (code) {
        "UsernameExistsException" -> AuthError.AccountExists
        "InvalidPasswordException" -> AuthError.PasswordRule
        "CodeMismatchException" -> AuthError.InvalidCode
        EXPIRED_CODE -> AuthError.ExpiredCode
        "LimitExceededException", "TooManyRequestsException", "TooManyFailedAttemptsException" -> AuthError.TooManyAttempts
        else -> AuthError.Unexpected
    }
}

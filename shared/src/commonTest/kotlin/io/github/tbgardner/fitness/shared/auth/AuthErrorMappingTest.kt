package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every Cognito exception of the DES-001 §3.1 tables, through the client's operations, with faked answers. */
class AuthErrorMappingTest {
    private enum class Operation(val call: suspend CognitoClient.() -> AuthResult<*>) {
        SignUp({ signUp(EMAIL, PASSWORD, "2026-11-01") }),
        ConfirmSignUpAndSignIn({ confirmSignUpAndSignIn(EMAIL, "000000", PASSWORD) }),
        ConfirmSignUp({ confirmSignUp(EMAIL, "000000") }),
        ResendCode({ resendCode(EMAIL) }),
        SignIn({ signIn(EMAIL, PASSWORD) }),
        StartPasswordReset({ startPasswordReset(EMAIL) }),
        ConfirmPasswordReset({ confirmPasswordReset(EMAIL, "000000", "Squat2027") }),
    }

    private val confirmations = listOf(Operation.ConfirmSignUp, Operation.ConfirmSignUpAndSignIn)

    private suspend fun result(operation: Operation, answer: Answer): AuthResult<*> = operation.call(FakeCognito { answer }.client())

    private suspend fun assertError(expected: AuthError, operations: List<Operation>, code: String, message: String = "") {
        for (operation in operations) {
            assertEquals(AuthResult.Failure(expected), result(operation, Answer.Error(code, message)), "$operation, $code")
        }
    }

    @Test
    fun exceptionsThatMeanTheSameInEveryOperation() = runTest {
        val all = Operation.entries
        assertError(AuthError.AccountExists, all, "UsernameExistsException")
        assertError(AuthError.PasswordRule, all, "InvalidPasswordException")
        assertError(AuthError.InvalidCode, all, "CodeMismatchException")
        // Except in the confirmations of a sign-up code: there it is the one wrong-or-expired error (FLC-014, TC-1.10.1)
        assertError(AuthError.ExpiredCode, all - confirmations, "ExpiredCodeException")
        assertError(AuthError.InvalidCode, confirmations, "ExpiredCodeException")
        assertError(AuthError.TooManyAttempts, all, "LimitExceededException")
        assertError(AuthError.TooManyAttempts, all, "TooManyRequestsException")
        assertError(AuthError.TooManyAttempts, all, "TooManyFailedAttemptsException")
        assertError(AuthError.Unexpected, all, "InternalErrorException")
        assertError(AuthError.TooManyAttempts, all, "com.amazonaws.cognito#TooManyRequestsException")
    }

    /** ARCH-004 D-3: the pre-sign-up trigger's refusal for an email that has a provider account is AccountExists, in sign-up only. */
    @Test
    fun theTriggersAccountExistsRefusalOfASignUpIsAccountExists() = runTest {
        val message = "PreSignUp failed with error ACCOUNT_EXISTS."
        assertError(AuthError.AccountExists, listOf(Operation.SignUp), "UserLambdaValidationException", message)
        assertError(AuthError.Unexpected, listOf(Operation.SignUp), "UserLambdaValidationException", "PreSignUp failed with error NOTICE.")
        assertError(AuthError.Unexpected, listOf(Operation.SignUp), "InternalErrorException", message)
        assertError(AuthError.Unexpected, listOf(Operation.ResendCode), "UserLambdaValidationException", message)
    }

    @Test
    fun signInGivesOneGenericErrorAndTellsTheLockoutByItsMessage() = runTest {
        val signIn = listOf(Operation.SignIn)
        assertError(AuthError.InvalidCredentials, signIn, "NotAuthorizedException", "Incorrect username or password.")
        assertError(AuthError.InvalidCredentials, signIn, "UserNotFoundException")
        assertError(AuthError.InvalidCredentials, signIn, "UserNotConfirmedException")
        assertError(AuthError.InvalidCredentials, signIn, "PasswordResetRequiredException")
        assertError(AuthError.TooManyAttempts, signIn, "NotAuthorizedException", "Password attempts exceeded")
        // The lockout message matters in sign-in only.
        assertError(AuthError.InvalidCode, confirmations, "NotAuthorizedException", "Password attempts exceeded")
    }

    @Test
    fun verifyYourEmailHidesWhetherTheEmailHasAnAccount() = runTest {
        for (code in listOf("UserNotFoundException", "NotAuthorizedException", "InvalidParameterException")) {
            assertError(AuthError.InvalidCode, confirmations, code)
            assertEquals(AuthResult.Success(AuthSuccess.CodeSent), result(Operation.ResendCode, Answer.Error(code)), code)
        }
        assertEquals(AuthResult.Success(AuthSuccess.CodeSent), result(Operation.ResendCode, Answer.Ok()))
    }

    @Test
    fun passwordResetHidesWhetherTheEmailHasAnAccount() = runTest {
        for (code in listOf("UserNotFoundException", "NotAuthorizedException", "InvalidParameterException")) {
            assertEquals(AuthResult.Success(AuthSuccess.CodeSent), result(Operation.StartPasswordReset, Answer.Error(code)), code)
        }
        assertError(AuthError.InvalidCode, listOf(Operation.ConfirmPasswordReset), "UserNotFoundException")
        assertError(AuthError.InvalidCode, listOf(Operation.ConfirmPasswordReset), "NotAuthorizedException")
        assertError(AuthError.Unexpected, listOf(Operation.ConfirmPasswordReset), "InvalidParameterException")
    }

    @Test
    fun noAnswerIsANetworkError() = runTest {
        for (operation in Operation.entries) {
            assertEquals(AuthResult.Failure(AuthError.Network), result(operation, Answer.Unreachable), "$operation")
        }
    }

    @Test
    fun anUnexpectedErrorIsLoggedWithItsCodeOnly() = runTest {
        val cognito = FakeCognito { Answer.Error("InternalErrorException", "something about $EMAIL and 000000") }
        cognito.client().confirmSignUp(EMAIL, "000000")
        assertEquals(listOf("Cognito client: unexpected error InternalErrorException"), cognito.logged)
    }

    @Test
    fun anErrorWithItsOwnCaseIsNotLogged() = runTest {
        val cognito = FakeCognito { Answer.Error("ExpiredCodeException") }
        cognito.client().confirmSignUp(EMAIL, "000000")
        assertTrue(cognito.logged.isEmpty())
    }

    /**
     * TC-1.10.1: an expired code is the one wrong-or-expired error, never ExpiredCode, and nothing is verified, stored or signed
     * in (US-1.AC-10, SPEC-001 v6; FLC-014).
     */
    @Test
    fun tc_1_10_1_expiredCodeInVerifyYourEmailGivesTheWrongOrExpiredCodeError() = runTest {
        val cognito = FakeCognito { Answer.Error("ExpiredCodeException", "Invalid code provided, please request a code again.") }
        val storage = InMemoryTokenStorage()
        val client = cognito.client(storage)

        val result = client.confirmSignUp("expired.user@example.com", "123456")

        assertEquals(AuthResult.Failure(AuthError.InvalidCode), result)
        assertEquals(listOf("ConfirmSignUp"), cognito.actions)
        assertNull(storage.read())
        assertEquals(SessionState.SignedOut, client.session.value)
    }
}

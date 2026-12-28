package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.CODE_NOT_SENT
import io.github.tbgardner.fitness.acceptance.support.CodeCatcher
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertSignedInAs
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.repeatUntilTooManyAttempts
import io.github.tbgardner.fitness.acceptance.support.requireNotSent
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.acceptance.support.wrongCode
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The code entry shown after sign-up (SPEC-001/US-1.AC-3, AC-11, AC-12, AC-13), driven through the COMP-1 Cognito client against
 * the dev user pool (TST-001 levels: integration). "No app restart since sign-up" is the client instance that ran signUp, with the
 * password still in memory: confirmSignUpAndSignIn and resendCode on that instance (DES-001 §3.1).
 */
class CodeEntryAfterSignUpTest {
    @Test
    fun tc_1_3_2_wrongVerificationCodeLeavesTheAccountUnverified() = signUpTest {
        // Given a pending account for wrong.code@example.com with password Lift2026, with no app restart since sign-up
        val account = fixedPendingAccount("wrong.code@example.com", "Lift2026")
        requireNotSent(CODE_NOT_SENT, CodeCatcher.newestVerifyCode(account.email))
        assertStatus(AccountStatus.PENDING, account.email, "before: the account is pending")

        // When the user enters a code that was not sent to it (000000) on the code entry shown after sign-up
        val result = account.app.client.confirmSignUpAndSignIn(account.email, CODE_NOT_SENT, account.password)

        // Then the account stays unverified and the user is not logged in
        assertIs<AuthResult.Failure>(result, "the action is rejected")
        assertStatus(AccountStatus.PENDING, account.email, "the account stays unverified")
        assertNoTokensAndSignedOut(account.app)
    }

    @Test
    fun tc_1_11_1_correctCodeAfterTooManyAttemptsOnTheCodeEntryAfterSignUp() = signUpTest {
        // Given a pending account for busy.user@example.com with password Lift2026, no app restart since sign-up,
        // and wrong codes entered on the code entry shown after sign-up until too many attempts
        val account = fixedPendingAccount("busy.user@example.com", "Lift2026")
        val client = account.app.client
        val newest = account.signUpCode
        repeatUntilTooManyAttempts("wrong codes on the code entry after sign-up") {
            client.confirmSignUpAndSignIn(account.email, wrongCode(newest), account.password)
        }
        assertStatus(AccountStatus.PENDING, account.email, "before: the account is pending")

        // When the user enters the correct 6-digit code sent to busy.user@example.com on that code entry
        val result = client.confirmSignUpAndSignIn(account.email, newest.code, account.password)

        // Then the error is too many attempts, the account stays unverified and the user is not logged in
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the error is too many attempts")
        assertStatus(AccountStatus.PENDING, account.email, "the account stays unverified")
        assertNoTokensAndSignedOut(account.app)
    }

    @Test
    fun tc_1_12_1_newCodeOnTheCodeEntryAfterSignUpIsEmailed() = signUpTest {
        // Given a pending account for again.user@example.com with password Lift2026, on the code entry shown after sign-up
        // (no app restart)
        val account = fixedPendingAccount("again.user@example.com", "Lift2026", FixedAccounts.timeBlock())

        // When the user asks for a new code
        val result = account.app.client.resendCode(account.email)

        // Then the request is accepted and a new 6-digit verification code is emailed to again.user@example.com
        assertEquals(AuthResult.Success(AuthSuccess.CodeSent), result, "the request is accepted")
        val newCode = CodeCatcher.awaitNewVerifyCode(account.email, account.signUpCode, "a new code is emailed")
        assertTrue(SIX_DIGITS.matches(newCode.code), "the new code has 6 digits")
    }

    @Test
    fun tc_1_13_1_newestCodeOnTheCodeEntryAfterSignUpVerifiesAndLogsIn() = signUpTest {
        // Given a pending account for again.user@example.com with password Lift2026, no app restart since sign-up,
        // and a new code asked for on the code entry shown after sign-up
        val account = pendingAccount("again.user@example.com", "Lift2026")
        val client = account.app.client
        assertEquals(AuthResult.Success(AuthSuccess.CodeSent), client.resendCode(account.email), "given: a new code is asked for")
        val newest = CodeCatcher.awaitNewVerifyCode(account.email, account.signUpCode, "given: the new code")
        assertStatus(AccountStatus.PENDING, account.email, "before: the account is pending")

        // When the user enters the newest 6-digit code on that code entry
        val result = client.confirmSignUpAndSignIn(account.email, newest.code, account.password)

        // Then the account is verified and the user is logged in
        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), result, "the user is logged in")
        assertStatus(AccountStatus.VERIFIED, account.email, "the account is verified")
        assertSignedInAs(account.app, account.email)
    }

    private companion object {
        val SIX_DIGITS = Regex("\\d{6}")
    }
}

package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.CodeCatcher
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * "Verify your email" (SPEC-001/US-1.AC-6, AC-8), driven through the COMP-1 Cognito client against the dev user pool (TST-001
 * levels: integration). The form uses only resendCode and confirmSignUp (DES-001 §3.1), on a client instance that never ran
 * signUp ("an app restart").
 */
class VerifyYourEmailTest {
    @Test
    fun tc_1_6_1_codeInVerifyYourEmailAfterAnAppRestartVerifiesWithoutLogin() = signUpTest {
        // Given a pending account for restart.user@example.com with password Lift2026, and an app restart after sign-up
        val account = pendingAccount("restart.user@example.com", "Lift2026")
        val app = account.app.restart()
        assertStatus(AccountStatus.PENDING, account.email, "before: the account is pending")

        // When the user enters restart.user@example.com and the 6-digit code sent to it in "Verify your email"
        val result = app.client.confirmSignUp(account.email, account.signUpCode.code)

        // Then the account is verified and the user is not logged in
        assertEquals(AuthResult.Success(AuthSuccess.Verified), result, "the result is verified, without sign-in")
        assertStatus(AccountStatus.VERIFIED, account.email, "the account is verified")
        assertNoTokensAndSignedOut(app)
    }

    @Test
    fun tc_1_8_2_newCodeInVerifyYourEmailIsEmailedAndVerifies() = signUpTest {
        // Given a pending account for pending.user@example.com whose sign-up code has been captured
        val account = pendingAccount("pending.user@example.com")
        val app = account.app.restart()

        // When the user asks for a new code for pending.user@example.com in "Verify your email"
        app.client.resendCode(account.email)

        // Then a new 6-digit code is emailed to pending.user@example.com,
        val newCode = CodeCatcher.awaitNewVerifyCode(account.email, account.signUpCode, "a new code is emailed")
        assertTrue(Regex("\\d{6}").matches(newCode.code), "the new code has 6 digits")
        // and entering it in "Verify your email" verifies the account
        assertEquals(
            AuthResult.Success(AuthSuccess.Verified),
            app.client.confirmSignUp(account.email, newCode.code),
            "entering the new code verifies the account",
        )
        assertStatus(AccountStatus.VERIFIED, account.email, "the account is verified")
    }
}

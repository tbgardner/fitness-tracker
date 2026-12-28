package io.github.tbgardner.fitness.acceptance.login

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CASE_PASSWORD
import io.github.tbgardner.fitness.acceptance.support.CODE_NOT_SENT
import io.github.tbgardner.fitness.acceptance.support.ResetCodeCatcher
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.repeatUntilTooManyAttempts
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.acceptance.support.wrongCode
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val NEW_PASSWORD = "Squat2027"

/**
 * Reset codes asked for after too many attempts (SPEC-001/US-2.AC-8): one run per row of TC-2.8.1. New-code requests are repeated
 * without pause until the client returns TooManyAttempts, then the case's own request at once (TST-001 test_data).
 */
@RunWith(Parameterized::class)
class TooManyResetCodeRequestsTest(private val row: Row) {
    class Row(val email: String, val account: Account) {
        override fun toString(): String = "$email, $account"
    }

    @Test
    fun tc_2_8_1_resetCodeRequestAfterTooManyAttemptsGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table, and reset codes asked for its email until too many attempts
        val given = rowAccount(row.email, row.account)
        val app = App()
        repeatUntilTooManyAttempts("reset code requests") { app.client.startPasswordReset(given.email) }

        // When a reset code is asked for the email again
        val result = app.client.startPasswordReset(given.email)

        // Then every row gives the same too-many-attempts error, no password is changed and the visitor is not logged in
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the same too-many-attempts error for every row")
        assertNoTokensAndSignedOut(app)
        assertStatus(given.status, given.email, "the account's status is unchanged")
        if (row.account == Account.VERIFIED) {
            // no password is changed: the account's own password still works (on another client, so this app stays signed out)
            assertEquals(
                AuthResult.Success(AuthSuccess.SignedIn),
                App().client.signIn(given.email, CASE_PASSWORD),
                "the password is not changed",
            )
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("verified.user@example.com", Account.VERIFIED),
            Row("pending.user@example.com", Account.PENDING),
            Row("nobody@example.com", Account.NONE),
        )
    }
}

/**
 * Reset codes entered after too many attempts (SPEC-001/US-2.AC-8): one run per row of TC-2.8.2. Wrong codes are entered with the
 * new password without pause until the client returns TooManyAttempts, then the row's code at once (TST-001 test_data).
 */
@RunWith(Parameterized::class)
class TooManyResetCodeAttemptsTest(private val row: Row) {
    /** [code] is null for "the correct reset code sent to it", else the code written in the row. */
    class Row(val email: String, val account: Account, val code: String?) {
        override fun toString(): String = "$email, $account, ${code ?: "the correct reset code sent to it"}"
    }

    @Test
    fun tc_2_8_2_resetCodeAfterTooManyAttemptsGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table, a reset code asked for its email, and wrong reset codes entered with the new
        // password Squat2027 until too many attempts
        // (a brand-new one when a reset code must reach it: Cognito sends no more for a while after an earlier run's attempts)
        val given = if (row.account == Account.VERIFIED) newVerifiedRowAccount(row.email) else rowAccount(row.email, row.account)
        val app = App()
        val asked = app.client.startPasswordReset(given.email)
        val sent = if (row.account == Account.VERIFIED) {
            assertEquals(AuthResult.Success(AuthSuccess.CodeSent), asked, "given: the reset code is asked for")
            ResetCodeCatcher.awaitNewResetCode(given.email, previous = null, what = "given: the reset code")
        } else {
            null
        }
        repeatUntilTooManyAttempts("wrong reset codes") {
            app.client.confirmPasswordReset(given.email, wrongCode(sent), NEW_PASSWORD)
        }

        // When the reset code of the row is entered with the new password Squat2027
        val code = row.code ?: sent?.code ?: error("given: no reset code was sent to it")
        val result = app.client.confirmPasswordReset(given.email, code, NEW_PASSWORD)

        // Then every row gives the same too-many-attempts error and the visitor is not logged in
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the same too-many-attempts error for every row")
        assertNoTokensAndSignedOut(app)
        assertStatus(given.status, given.email, "the account's status is unchanged")

        // for verified.user@example.com logging in with Lift2026 still works and with Squat2027 doesn't
        if (row.account == Account.VERIFIED) {
            assertIs<AuthResult.Failure>(App().client.signIn(given.email, NEW_PASSWORD), "logging in with Squat2027 doesn't work")
            assertEquals(
                AuthResult.Success(AuthSuccess.SignedIn),
                App().client.signIn(given.email, CASE_PASSWORD),
                "logging in with Lift2026 still works",
            )
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("verified.user@example.com", Account.VERIFIED, null),
            Row("pending.user@example.com", Account.PENDING, CODE_NOT_SENT),
            Row("nobody@example.com", Account.NONE, CODE_NOT_SENT),
        )
    }
}

package io.github.tbgardner.fitness.acceptance.login

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CASE_PASSWORD
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.failLoginsUntilTooManyAttempts
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.acceptance.support.wrongPassword
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Logins after too many attempts give the same too-many-attempts error for every email (SPEC-001/US-2.AC-7): one run per row of
 * TC-2.7.1. Failed logins are made in a row, at least 6, until the client returns TooManyAttempts, then the row's own attempt at
 * once, while the lockout lasts (TST-001 test_data: Too many attempts).
 */
@RunWith(Parameterized::class)
class TooManyLoginAttemptsTest(private val row: Row) {
    class Row(val email: String, val account: Account, val password: String) {
        override fun toString(): String = "$email, $account, $password"
    }

    @Test
    fun tc_2_7_1_loginAfterTooManyAttemptsGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table, and logins with its email and wrong passwords in a row until too many attempts
        val given = rowAccount(row.email, row.account)
        val app = App()
        failLoginsUntilTooManyAttempts(app.client, given.email)

        // When a login is attempted at once with the email and password of the row
        val result = app.client.signIn(given.email, row.password)

        // Then every row gives the same too-many-attempts error, the visitor is not logged in and the account's status is unchanged
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the same too-many-attempts error for every row")
        assertNoTokensAndSignedOut(app)
        assertStatus(given.status, given.email, "the account's status is unchanged")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("verified.user@example.com", Account.VERIFIED, CASE_PASSWORD),
            Row("pending.user@example.com", Account.PENDING, CASE_PASSWORD),
            Row("nobody@example.com", Account.NONE, CASE_PASSWORD),
        )
    }
}

/** The lockout threshold: 5 wrong passwords give the generic error, not the too-many-attempts error (SPEC-001/US-2.AC-7). */
class LoginLockoutThresholdTest {
    @Test
    fun tc_2_7_2_fiveWrongPasswordsGiveTheGenericLoginErrorNotTheTooManyAttemptsError() = signUpTest {
        // Given a verified user verified.user@example.com with password Lift2026 and no failed logins
        val user = verifiedAccount("verified.user@example.com", CASE_PASSWORD)
        val app = App()

        // When logins with the wrong passwords Wrong001 to Wrong005 are attempted in a row (5 attempts)
        val results = (1..5).map { app.client.signIn(user.email, wrongPassword(it)) }

        // Then each of the 5 attempts fails with the generic login error of TC-2.2.1, not the too-many-attempts error,
        // and the user is not logged in
        results.forEachIndexed { i, result ->
            assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), result, "attempt ${i + 1} gives the generic login error")
        }
        assertNoTokensAndSignedOut(app)
        assertStatus(AccountStatus.VERIFIED, user.email, "the account's status is unchanged")
    }
}

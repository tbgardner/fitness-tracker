package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.repeatUntilTooManyAttempts
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A new code asked for in "Verify your email" after too many requests gives the same too-many-attempts error for every email
 * (SPEC-001/US-1.AC-11): one run per row of TC-1.11.3. New codes are asked for without pause until the client returns
 * TooManyAttempts, then once more at once (TST-001 test_data: Too many attempts).
 */
@RunWith(Parameterized::class)
class TooManyNewCodeRequestsTest(private val row: Row) {
    class Row(val email: String, val account: Account) {
        override fun toString(): String = "$email, $account"
    }

    @Test
    fun tc_1_11_3_newCodeAfterTooManyRequestsInVerifyYourEmailGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table, and new codes asked for its email in "Verify your email" until too many attempts
        val given = rowAccount(row.email, row.account)
        val app = App()
        repeatUntilTooManyAttempts("new-code requests in \"Verify your email\"") { app.client.resendCode(given.email) }
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user asks for a new code for the email again
        val result = app.client.resendCode(given.email)

        // Then every row gives the same too-many-attempts error, no account is verified and the user is not logged in
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the same too-many-attempts error for every row")
        assertStatus(given.status, given.email, "no account is verified")
        assertNoTokensAndSignedOut(app)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("pending.user@example.com", Account.PENDING),
            Row("verified.user@example.com", Account.VERIFIED),
            Row("nobody@example.com", Account.NONE),
        )
    }
}

package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.repeatUntilTooManyAttempts
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.acceptance.support.wrongCode
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Codes entered in "Verify your email" after too many attempts give the same too-many-attempts error for every email
 * (SPEC-001/US-1.AC-11): one run per row of TC-1.11.2. Wrong codes are entered without pause until the client returns
 * TooManyAttempts, then the row's code at once (TST-001 test_data: Too many attempts).
 */
@RunWith(Parameterized::class)
class TooManyCodeAttemptsTest(private val row: Row) {
    class Row(val email: String, val account: Account, val code: RowCode) {
        override fun toString(): String = "$email, $account, $code"
    }

    @Test
    fun tc_1_11_2_codeAfterTooManyAttemptsInVerifyYourEmailGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table, and wrong codes entered for its email in "Verify your email" until too many attempts
        val given = rowAccount(row.email, row.account)
        val app = App()
        repeatUntilTooManyAttempts("wrong codes in \"Verify your email\"") {
            app.client.confirmSignUp(given.email, wrongCode(given.newestCode))
        }
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user enters the email and the code of the row
        val result = app.client.confirmSignUp(given.email, row.code.resolve(given))

        // Then every row gives the same too-many-attempts error, no account is verified and the user is not logged in
        assertEquals(AuthResult.Failure(AuthError.TooManyAttempts), result, "the same too-many-attempts error for every row")
        assertStatus(given.status, given.email, "no account is verified")
        assertNoTokensAndSignedOut(app)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("pending.user@example.com", Account.PENDING, RowCode.CorrectCodeSentToIt),
            Row("verified.user@example.com", Account.VERIFIED, RowCode.Written("000000")),
            Row("nobody@example.com", Account.NONE, RowCode.Written("000000")),
        )
    }
}

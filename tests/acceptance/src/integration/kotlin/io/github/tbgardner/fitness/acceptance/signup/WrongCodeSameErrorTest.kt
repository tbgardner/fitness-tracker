package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.requireNotSent
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A code in "Verify your email" that verifies nothing gives the same wrong-code error for every email (SPEC-001/US-1.AC-9): one run
 * per row of TC-1.9.1. "The same error" is the same auth error case, InvalidCode (DES-001 §3.1; TST-001 levels: integration).
 */
@RunWith(Parameterized::class)
class WrongCodeSameErrorTest(private val row: Row) {
    class Row(val email: String, val account: Account, val code: RowCode) {
        override fun toString(): String = "$email, $account, $code"
    }

    @Test
    fun tc_1_9_1_wrongCodeInVerifyYourEmailGivesTheSameErrorForEveryEmail() = signUpTest {
        // Given the account in the table
        val given =
            if (row.code == RowCode.CodeThatVerifiedIt) {
                newVerifiedRowAccount(row.email)
            } else {
                rowAccount(row.email, row.account, FixedAccounts.timeBlock())
            }
        val code = row.code.resolve(given)
        if (row.account == Account.PENDING) requireNotSent(code, given.newestCode)
        val app = App()
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user enters the email and code of the row in "Verify your email"
        val result = app.client.confirmSignUp(given.email, code)

        // Then no account is verified, the user is not logged in, and every row gives the same wrong-code error
        assertEquals(AuthResult.Failure(AuthError.InvalidCode), result, "the same wrong-code error for every row")
        assertStatus(given.status, given.email, "no account is verified")
        assertNoTokensAndSignedOut(app)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("pending.user@example.com", Account.PENDING, RowCode.Written("000000", "not sent to it")),
            Row("verified.user@example.com", Account.VERIFIED, RowCode.Written("000000")),
            Row("verified.user@example.com", Account.VERIFIED, RowCode.CodeThatVerifiedIt),
            Row("nobody@example.com", Account.NONE, RowCode.Written("000000")),
            Row("nobody@example.com", Account.NONE, RowCode.Written("123456")),
        )
    }
}

package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A new code asked for in "Verify your email" gives the same confirmation for every email (SPEC-001/US-1.AC-8): one run per row of
 * TC-1.8.1. "The same confirmation" is the same success value, *code sent* (DES-001 §3.1; TST-001 levels: integration).
 */
@RunWith(Parameterized::class)
class NewCodeSameConfirmationTest(private val row: Row) {
    class Row(val email: String, val account: Account) {
        override fun toString(): String = "$email, $account"
    }

    @Test
    fun tc_1_8_1_newCodeRequestGivesTheSameConfirmationForEveryEmail() = signUpTest {
        // Given the email in the table
        val given = rowAccount(row.email, row.account, FixedAccounts.timeBlock())
        val app = App()
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user enters it in "Verify your email" and asks for a new code
        val result = app.client.resendCode(given.email)

        // Then the request gives the same confirmation for every row
        assertEquals(AuthResult.Success(AuthSuccess.CodeSent), result, "the same confirmation (code sent) for every row")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            // pending: signed up with Lift2026, never verified
            Row("pending.user@example.com", Account.PENDING),
            Row("verified.user@example.com", Account.VERIFIED),
            Row("nobody@example.com", Account.NONE),
        )
    }
}

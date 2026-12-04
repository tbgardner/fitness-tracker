package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CodeCatcher
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A new code asked for in "Verify your email" is emailed only to a pending account (SPEC-001/US-1.AC-8): one run per row of
 * TC-1.8.3. "No code is emailed" is no new code stored for the email, checked after a new code for a pending account in the same
 * test has been stored, so no fixed wait is needed (TST-001 test_data: Codes).
 */
@RunWith(Parameterized::class)
class NewCodeOnlyForPendingTest(private val row: Row) {
    class Row(val email: String, val account: Account) {
        override fun toString(): String = "$email, $account"
    }

    @Test
    fun tc_1_8_3_noNewCodeIsEmailedToAVerifiedOrUnknownEmail() = signUpTest {
        // Given the email in the table
        val given = rowAccount(row.email, row.account)
        // (the pending account whose new code marks when the row's code would have been stored)
        val marker = pendingAccount("pending.user@example.com")
        val app = App()
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user asks for a new code for it in "Verify your email"
        app.client.resendCode(given.email)

        // Then no code is emailed to it
        assertEquals(
            AuthResult.Success(AuthSuccess.CodeSent),
            app.client.resendCode(marker.email),
            "check: a new code is asked for the pending account",
        )
        CodeCatcher.awaitNewVerifyCode(marker.email, marker.signUpCode, "check: the pending account's new code")
        assertFalse(CodeCatcher.hasNewVerifyCode(given.email, given.newestCode), "no code is emailed to it")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Row> = listOf(
            Row("verified.user@example.com", Account.VERIFIED),
            Row("nobody@example.com", Account.NONE),
        )
    }
}

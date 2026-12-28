package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.Account
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CodeCatcher
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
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
 * A new code asked for in "Verify your email" changes nothing for a verified account or an email without one
 * (SPEC-001/US-1.AC-8, v7): one run per row of TC-1.8.3. Cognito may email a code to the verified account (FLC-017); it must stay
 * verified. An email without an account gets no code: no new code stored for it, checked after a new code for a pending account
 * in the same test has been stored, so no fixed wait is needed (TST-001 test_data: Codes).
 */
@RunWith(Parameterized::class)
class NewCodeOnlyForPendingTest(private val row: Row) {
    class Row(val email: String, val account: Account) {
        override fun toString(): String = "$email, $account"
    }

    @Test
    fun tc_1_8_3_aNewCodeChangesNothingForAVerifiedOrUnknownEmail() = signUpTest {
        // Given the email in the table
        val given = rowAccount(row.email, row.account)
        // (the pending account whose new code marks when the row's code would have been stored)
        val marker = fixedPendingAccount("pending.user@example.com", label = "marker of ${row.account}, ${FixedAccounts.timeBlock()}")
        val app = App()
        assertStatus(given.status, given.email, "before: the row's account")

        // When the user asks for a new code for it in "Verify your email"
        app.client.resendCode(given.email)

        // Then the account is as before (checked once the pending account's new code, asked for after it, has been stored)
        assertEquals(
            AuthResult.Success(AuthSuccess.CodeSent),
            app.client.resendCode(marker.email),
            "check: a new code is asked for the pending account",
        )
        CodeCatcher.awaitNewVerifyCode(marker.email, marker.signUpCode, "check: the pending account's new code")
        assertStatus(given.status, given.email, "after: the row's account is as before")
        // and an email without an account gets no code (a verified account may get one, which changes nothing: FLC-017)
        if (row.account == Account.NONE) {
            assertFalse(CodeCatcher.hasNewVerifyCode(given.email, given.newestCode), "no code is emailed to an email without an account")
        }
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

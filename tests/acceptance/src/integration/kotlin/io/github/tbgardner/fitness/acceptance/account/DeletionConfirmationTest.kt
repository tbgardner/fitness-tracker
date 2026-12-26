package io.github.tbgardner.fitness.acceptance.account

import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CASE_PASSWORD
import io.github.tbgardner.fitness.acceptance.support.UserPoolAdmin
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.datetime.LocalDate
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * A deletion with another text than the confirmation word does not proceed (CP-004/US-6.AC-2; ARCH-004 D-5): one run per row of
 * TC-6.2.1. The request body is written as JSON by ApiUser.requestDeletion, so this test refers to no shared request type.
 */
@RunWith(Parameterized::class)
class DeletionConfirmationTest(private val row: Row) {
    /** [typed] is null for the row's own account email. */
    class Row(val input: String, val typed: String?) {
        override fun toString(): String = input
    }

    @Test
    fun tst_004_tc_6_2_1_aDeletionWithAWrongConfirmationIsRefusedAndTheAccountStays() = apiTest("joined@example.com") {
        // Given a logged-in password account joined@example.com, with the confirmation dialog shown
        // When the user types something other than the confirmation word
        val answer = requestDeletionAnswer(row.typed ?: email)

        // Then deletion does not proceed (422 CONFIRMATION_MISMATCH) and the account stays
        assertEquals(422, answer.status, "requestAccountDeletion with the row's text")
        assertEquals("CONFIRMATION_MISMATCH", answer.errorCode, "the refusal is for the wrong word, not for a body that can't be read")
        assertEquals(AccountStatus.VERIFIED, UserPoolAdmin.status(email), "the account still exists")
        assertIs<AuthResult.Success<*>>(App().client.signIn(email, CASE_PASSWORD), "the account can still log in")
        api.listWorkouts(LocalDate(2025, 3, 10), LocalDate(2025, 3, 10))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Array<Any>> = listOf(
            arrayOf(Row("DELET", "DELET")),
            arrayOf(Row("joined@example.com", null)),
            arrayOf(Row("(empty)", "")),
        )
    }
}

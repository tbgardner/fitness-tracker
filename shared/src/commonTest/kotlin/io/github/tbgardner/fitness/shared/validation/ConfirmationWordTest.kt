package io.github.tbgardner.fitness.shared.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** ARCH-004 D-5, CP-004/BR-6: the confirmation word of an account deletion. */
class ConfirmationWordTest {
    /** TST-004 TC-6.1.1: the four rows of the case. The kind of account does not matter to the validator: only the typed text does. */
    @Test
    fun tst_004_tc_6_1_1_theWordIsAcceptedInAnyCapitalisation() {
        val rows = listOf(
            "password account" to "DELETE",
            "password account" to "delete",
            "Google account" to "Delete",
            "Apple account" to "DELETE",
        )
        rows.forEach { (account, typed) -> assertTrue(isConfirmationWord(typed), "$account, typed '$typed'") }
    }

    @Test
    fun anythingElseIsRefused() {
        listOf("DELET", "DELETED", "DELETE ACCOUNT", "test.user@example.com", "", "DELETE!").forEach {
            assertFalse(isConfirmationWord(it), "'$it'")
        }
    }

    @Test
    fun theTextIsNotTrimmed() {
        listOf(" DELETE", "DELETE ", "DELETE\n", "\tdelete").forEach { assertFalse(isConfirmationWord(it), "'$it'") }
    }

    @Test
    fun theWordIsDelete() = assertEquals("DELETE", CONFIRMATION_WORD)
}

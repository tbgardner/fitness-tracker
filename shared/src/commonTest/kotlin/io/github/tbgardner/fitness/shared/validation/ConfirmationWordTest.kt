package io.github.tbgardner.fitness.shared.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The confirmation word of CP-004/BR-6 and ARCH-004 D-5. `tst_004_tc_6_1_1_…` is TST-004 TC-6.1.1 (dots are not valid in a method name on every target). */
class ConfirmationWordTest {
    /** TC-6.1.1: the four rows of the case, with their exact data. The account type makes no difference to the validator. */
    @Test
    fun tst_004_tc_6_1_1_theWordIsAcceptedInAnyCapitalisation() {
        val rows =
            listOf(
                "password account" to "DELETE",
                "password account" to "delete",
                "Google account" to "Delete",
                "Apple account" to "DELETE",
            )
        for ((account, typed) in rows) assertTrue(isDeletionConfirmed(typed), "$account, typed '$typed'")
    }

    @Test
    fun anythingElseIsRefused() {
        assertFalse(isDeletionConfirmed("DELET"))
        assertFalse(isDeletionConfirmed("DELETED"))
        assertFalse(isDeletionConfirmed("test.user@example.com"))
        assertFalse(isDeletionConfirmed(""))
    }

    @Test
    fun theTextIsNotTrimmed() {
        assertFalse(isDeletionConfirmed(" DELETE"))
        assertFalse(isDeletionConfirmed("DELETE "))
        assertFalse(isDeletionConfirmed("DELETE\n"))
    }

    @Test
    fun theWordIsDelete() = assertEquals("DELETE", DELETION_CONFIRMATION_WORD)
}

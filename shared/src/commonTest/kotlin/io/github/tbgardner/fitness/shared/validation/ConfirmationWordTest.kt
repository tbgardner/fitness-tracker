package io.github.tbgardner.fitness.shared.validation

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** ARCH-004 D-5, CP-004/BR-6, CP-004/US-6.AC-1, US-6.AC-2. */
class ConfirmationWordTest {
    /** TC-6.1.1 of TST-004 (TST-003 has a TC-6.1.1 too, L-041): its four rows. */
    @Test
    fun tst_004_tc_6_1_1_theWordIsAcceptedInAnyCapitalisation() {
        listOf(
            "password account" to "DELETE",
            "password account" to "delete",
            "Google account" to "Delete",
            "Apple account" to "DELETE",
        ).forEach { (account, typed) -> assertTrue(isConfirmationWord(typed), "$account, typed '$typed'") }
    }

    @Test
    fun anythingElseIsRefused() {
        listOf("DELET", "test.user@example.com", "", "DELETEE", "remove").forEach { assertFalse(isConfirmationWord(it), it) }
    }

    @Test
    fun theTextIsNotTrimmed() {
        listOf(" DELETE", "DELETE ", "delete\n", "\tDELETE").forEach { assertFalse(isConfirmationWord(it), it) }
    }
}

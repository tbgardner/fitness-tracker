@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.account

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AccountTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeAccountApi
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.replaceValue
import io.github.tbgardner.fitness.acceptance.ui.support.startAccountDeletion
import io.github.tbgardner.fitness.acceptance.ui.support.startOnProfile
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The confirmation of account deletion (SPEC-001/US-3.AC-2), on the shared screens with the Cognito client and the API faked
 * (TST-001 levels: ui). The labels are DES-001 §3.2's and the proposals in AccountTexts (PLAN-001/TASK-25 Q-TASK-25-1). The
 * implementing task is the Profile screen's; until it is merged these tests fail because the screen or the dialog is missing.
 */
class AccountDeletionUiTest {
    @Test
    fun `tc_3_2_1 typing a different email in the deletion confirmation does not delete the account`() = runComposeUiTest {
        // Given the account-deletion confirmation for user@example.com
        val api = FakeAccountApi("user@example.com")
        startOnProfile(api, "user@example.com")
        startAccountDeletion()

        // When the user types other@example.com
        replaceValue(AccountTexts.CONFIRM_EMAIL_FIELD, "other@example.com")
        pressControl(AccountTexts.CONFIRM_DELETION)

        // Then deletion does not proceed: nothing is sent to the API and the dialog is still open
        assertEquals(0, api.deletions.size, "no deletion request was sent")
        assertEquals(0, api.requests.count { it.second == "/profile/deletion" }, "the deletion operation was not called")
        assertShownText(AccountTexts.CONFIRM_DELETION)
    }

    @Test
    fun `tc_3_2_2 typing the account email in the deletion confirmation deletes the account`() = runComposeUiTest {
        // Given the account-deletion confirmation for user@example.com
        val api = FakeAccountApi("user@example.com")
        startOnProfile(api, "user@example.com")
        startAccountDeletion()

        // When the user types user@example.com
        replaceValue(AccountTexts.CONFIRM_EMAIL_FIELD, "user@example.com")
        pressControl(AccountTexts.CONFIRM_DELETION)

        // Then deletion proceeds: the API is asked to delete the account with that email
        waitUntil("the deletion request is sent", 5_000) { api.deletions.isNotEmpty() }
        assertEquals(listOf("user@example.com"), api.deletions.map { it.confirmEmail }, "the deletion request carries the typed email")
    }
}

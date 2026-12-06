@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.account

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AccountTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeAccountApi
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.replaceValue
import io.github.tbgardner.fitness.acceptance.ui.support.startAccountDeletion
import io.github.tbgardner.fitness.acceptance.ui.support.startOnProfile
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The confirmation of account deletion (SPEC-001/US-3.AC-2), on the shared screens with the Cognito client and the API faked
 * (TST-001 levels: ui). Like the rest of the ui suite, these cases save no screenshots: the ui level runs headless in the pull-request
 * pipeline and its evidence is the test result. The labels are DES-001 §3.2's and the proposals in AccountTexts (PLAN-001/TASK-25 Q-TASK-25-1). The
 * implementing task is PLAN-001/TASK-38's (the delete-account screen); until it is merged these tests fail because the screen or the dialog is missing.
 */
class AccountDeletionUiTest {
    @Test
    fun `tc_3_2_1 typing a different email in the deletion confirmation does not delete the account`() = runComposeUiTest {
        // Given the account-deletion confirmation for user@example.com
        val api = FakeAccountApi("user@example.com")
        val cognito = startOnProfile(api, "user@example.com")
        startAccountDeletion()

        // When the user types other@example.com
        replaceValue(AccountTexts.CONFIRM_EMAIL_FIELD, "other@example.com")
        pressControl(AccountTexts.CONFIRM_DELETION)

        // Then deletion does not proceed: the API accepted no deletion and the user is still logged in
        // (the faked API answers on a coroutine, so let any request and its answer run before the session is read)
        repeat(10) {
            mainClock.advanceTimeBy(100)
            waitForIdle()
        }
        // The session assertions are the proof: the fake never accepts a wrong email, so "nothing accepted" holds by construction
        assertEquals(0, api.accepted.size, "no deletion was accepted")
        assertTrue(cognito.session.value is SessionState.SignedIn, "the user is still logged in")
        assertEquals(0, cognito.callsOf("signOut").size, "the user was not logged out")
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
        waitUntil("the deletion is accepted", 5_000) { api.accepted.isNotEmpty() }
        assertEquals(listOf("user@example.com"), api.accepted.map { it.confirmEmail }, "the deletion request carries the typed email")
    }
}

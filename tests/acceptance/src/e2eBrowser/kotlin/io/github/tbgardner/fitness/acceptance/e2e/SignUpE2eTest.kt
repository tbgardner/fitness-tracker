package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Sign-up journeys (SPEC-001/US-1.AC-1, AC-3, AC-5), the full web app against dev (TST-001 levels: e2e). */
class SignUpE2eTest {
    @Test
    fun `tc_1_1_1 sign-up creates a pending account and sends a verification email`() = e2eTest("TC-1.1.1") { accounts, newVisitor ->
        // Given no account exists for new.user@example.com
        val email = accounts.email("new.user@example.com")
        accounts.assertStatus(AccountStatus.NONE, email, "given: no account")
        assertNull(accounts.helper.newestCode(email, CodeKind.VERIFY), "given: no code stored")
        val visitor = newVisitor("TC-1.1.1")

        // When the visitor signs up with that email, password Lift2026 and the privacy notice accepted
        visitor.signUp(email, "Lift2026")
        visitor.screenshot("after-sign-up")

        // Then the account exists in pending-verification state and a verification email is sent
        accounts.awaitCode(email, CodeKind.VERIFY, previous = null)
        accounts.assertStatus(AccountStatus.PENDING, email, "the account is pending verification")
    }

    @Test
    fun `tc_1_3_1 code entry after sign-up verifies the account and logs the user in`() = e2eTest("TC-1.3.1") { accounts, newVisitor ->
        // Given a visitor who has just signed up as new.user@example.com with password Lift2026, with no app restart since sign-up
        val email = accounts.email("new.user@example.com")
        val visitor = newVisitor("TC-1.3.1")
        visitor.signUp(email, "Lift2026")
        val code = accounts.awaitCode(email, CodeKind.VERIFY, previous = null)

        // When they enter the 6-digit code sent to new.user@example.com on the code entry shown after sign-up
        visitor.fill(Texts.CODE, code.code)
        visitor.click(Texts.VERIFY)

        // Then the account is verified and the user is logged in
        visitor.seeSignedIn()
        visitor.screenshot("logged-in")
        accounts.assertStatus(AccountStatus.VERIFIED, email, "the account is verified")
    }

    @Test
    fun `tc_1_5_1 sign-up with a taken email creates no second account`() = e2eTest("TC-1.5.1") { accounts, newVisitor ->
        // Given an account already exists for taken@example.com
        // (the test's fixed account, FLC-046: it only has to exist and be verified)
        val email = accounts.fixedEmail("taken@example.com")
        accounts.prepareFixed(email, "Lift2026")
        accounts.assertStatus(AccountStatus.VERIFIED, email, "given: the account exists")
        val before = accounts.helper.newestCode(email, CodeKind.VERIFY)
        val visitor = newVisitor("TC-1.5.1")

        // When a visitor signs up with taken@example.com
        visitor.signUp(email, "Lift2026")

        // Then no second account is created, and auth_error_account_exists is shown with the offers "Log in" and "Forgot password"
        visitor.seeMessage("auth_error_account_exists")
        visitor.seeOffer(Texts.LOG_IN)
        visitor.seeOffer(Texts.FORGOT_PASSWORD)
        visitor.screenshot("account-exists")
        accounts.assertStatus(AccountStatus.VERIFIED, email, "no second account: the account is unchanged")
        assertEquals(before, accounts.helper.newestCode(email, CodeKind.VERIFY), "no new verification code was stored")
    }
}

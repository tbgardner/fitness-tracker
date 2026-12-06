package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNotLoggedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.deleteAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutWithNewCustomExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.openExercisePicker
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import org.junit.Test
import kotlin.test.assertEquals

/** Deleting the account (SPEC-001/US-3.AC-1), the full web app against dev (TST-001 levels: e2e), on the browser's real clock. */
class AccountE2eTest {
    @Test
    fun `tc_3_1_1 a confirmed account deletion logs the user out and removes the account, workouts and custom exercise`() =
        e2eTest("TC-3.1.1") { accounts, newVisitor ->
            // Given a logged-in user with workouts and one custom exercise
            val email = accounts.email("user@example.com")
            val visitor = newVisitor("TC-3.1.1")
            visitor.signUpAndVerify(accounts, email, "Lift2026")
            visitor.see(Texts.LOG_OUT)
            visitor.logWorkout("Barbell Bench Press", 10, "60", dateTime = null)
            visitor.logWorkoutWithNewCustomExercise("Landmine Press", 8, "30")
            val today = visitor.today()
            visitor.seeDotInside(today, "Chest dot")
            visitor.screenshot("before-deletion")

            // When they confirm account deletion
            visitor.deleteAccount(email)

            // Then they are logged out
            visitor.assertNotLoggedIn()
            visitor.screenshot("logged-out")
            // and can't log in again
            visitor.logIn(email, "Lift2026")
            visitor.assertNotLoggedIn()
            assertEquals(AccountStatus.NONE, accounts.helper.accountStatus(email), "the account no longer exists")
            visitor.screenshot("login-refused")

            // and their workouts and custom exercise can't be retrieved: signing up again with the same email gives an empty account
            visitor.signUpAndVerify(accounts, email, "Lift2026")
            visitor.see(Texts.LOG_OUT)
            visitor.seeNoDotInside(today, "Chest dot")
            visitor.openExercisePicker()
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, "Barbell Bench Press") // the picker has loaded when the catalogue answers
            visitor.page.getByText("Barbell Bench Press", Page.GetByTextOptions().setExact(true)).first().waitFor()
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, "Landmine Press")
            visitor.page.waitForTimeout(2_000.0)
            assertEquals(
                0,
                visitor.page.getByText("Landmine Press", Page.GetByTextOptions().setExact(true)).count(),
                "the custom exercise is not in the picker",
            )
            visitor.screenshot("account-empty-after-deletion")
        }
}

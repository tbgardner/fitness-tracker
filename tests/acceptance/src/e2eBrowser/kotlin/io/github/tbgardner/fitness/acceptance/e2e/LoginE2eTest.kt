package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.showMonthOf
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperSet
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkoutExercise
import org.junit.Test

/** Login, logout and password reset journeys (SPEC-001/US-2.AC-1, AC-3, AC-5), the full web app against dev (TST-001 levels: e2e). */
class LoginE2eTest {
    @Test
    fun `tc_2_1_1 login shows the user's own workout, PRs and profile`() = e2eTest("TC-2.1.1") { accounts, newVisitor ->
        // Given a verified user with one logged workout
        val email = accounts.email("verified.user@example.com")
        newVisitor("TC-2.1.1-given").signUpAndVerify(accounts, email, "Lift2026")
        // One workout is logged through the acceptance helper (FLC-004; Q-TASK-14-2): Back Squat on 1 March 2026, a past date as
        // TST-001 test_data asks for the real clock.
        accounts.helper.logWorkout(
            email,
            "Lift2026",
            HelperWorkout(
                dateTime = "2026-03-01T10:00",
                offset = "+00:00",
                exercises = listOf(HelperWorkoutExercise("back-squat", listOf(HelperSet(5, 100.0)))),
            ),
        )

        // When they log in with correct credentials
        val visitor = newVisitor("TC-2.1.1")
        visitor.logIn(email, "Lift2026")

        // Then they see their own workout on the calendar (a legs dot on its day), their PRs and their profile
        visitor.see(Texts.CALENDAR)
        visitor.showMonthOf("2026-03-01")
        visitor.seeDotInside("2026-03-01", HistoryTexts.LEGS_DOT)
        visitor.click(Texts.PRS)
        visitor.see(Texts.PRS)
        visitor.click(Texts.PROFILE)
        visitor.see(Texts.PROFILE)
        visitor.screenshot("logged-in")
    }

    @Test
    fun `tc_2_3_1 after logout the calendar needs a login again`() = e2eTest("TC-2.3.1") { accounts, newVisitor ->
        // Given a logged-in user on the calendar screen
        val email = accounts.email("verified.user@example.com")
        val visitor = newVisitor("TC-2.3.1")
        visitor.signUpAndVerify(accounts, email, "Lift2026")
        visitor.see(Texts.CALENDAR)

        // When they log out and then open the calendar again (including via back navigation)
        visitor.click(Texts.LOG_OUT)
        visitor.seeLoginScreen()
        visitor.page.goBack()
        // Back navigation may leave the app when it pushed no history entry; the visitor then opens the app again.
        if (!visitor.page.url().startsWith(DevStack.WEB_APP_URL)) visitor.page.navigate(DevStack.WEB_APP_URL)

        // Then the login screen is shown instead of user data (after going back, and after opening the calendar directly:
        // the calendar is the signed-in home of the app at its address: my choice under Q-TASK-14-3, to confirm)
        visitor.seeLoginScreen()
        check(visitor.page.getByText(Texts.CALENDAR).count() == 0) { "user data is shown after back navigation" }
        visitor.page.navigate(DevStack.WEB_APP_URL)
        visitor.seeLoginScreen()
        visitor.screenshot("login-screen")
        check(visitor.page.getByText(Texts.CALENDAR).count() == 0) { "user data is still shown after logout" }
    }

    @Test
    fun `tc_2_5_1 password reset changes the password`() = e2eTest("TC-2.5.1") { accounts, newVisitor ->
        // Given a verified user who forgot their password
        val email = accounts.email("verified.user@example.com")
        newVisitor("TC-2.5.1-given").signUpAndVerify(accounts, email, "Lift2026")
        val visitor = newVisitor("TC-2.5.1")

        // When they request a reset and enter the emailed code with the new password Squat2027
        visitor.click(Texts.FORGOT_PASSWORD)
        visitor.fill(Texts.EMAIL, email)
        visitor.click(Texts.SEND_RESET_CODE)
        val code = accounts.awaitCode(email, CodeKind.RESET, previous = null)
        visitor.fill(Texts.CODE, code.code)
        visitor.fill(Texts.NEW_PASSWORD, "Squat2027")
        visitor.click(Texts.CHANGE_PASSWORD)
        visitor.screenshot("password-changed")

        // Then they can log in with Squat2027 and no longer with the old password
        visitor.seeLoginScreen()
        visitor.logIn(email, "Squat2027")
        visitor.see(Texts.LOG_OUT)
        visitor.screenshot("logged-in-with-new-password")
        visitor.click(Texts.LOG_OUT)
        visitor.seeLoginScreen()
        visitor.logIn(email, "Lift2026")
        visitor.seeMessage("auth_error_invalid_credentials")
        visitor.screenshot("old-password-refused")
    }
}

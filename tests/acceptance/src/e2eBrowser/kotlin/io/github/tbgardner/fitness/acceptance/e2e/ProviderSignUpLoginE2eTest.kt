package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.DotWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.FIXED_PASSWORD
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.LoginTrace
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.acceptNoticeStep
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNoPasswordOrCodeAsked
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutOn
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutSets
import io.github.tbgardner.fitness.acceptance.e2e.support.openSignUpScreen
import io.github.tbgardner.fitness.acceptance.e2e.support.openTheDaysWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.prepareReturningAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.resetNoticeStepAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.resetReturningAccountData
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeLoginScreenAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoticeStepControls
import io.github.tbgardner.fitness.acceptance.e2e.support.seeTodaysWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.signInWithProvider
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import org.junit.Test
import kotlin.test.assertEquals

/**
 * Signing up and logging in with Apple and Google, the web row of the examples (TST-004 levels: e2e; CP-004/US-1, CP-004/US-2). The
 * full web app runs against dev with a build that has `testProviders` on, and the provider's page is the stand-in's (ARCH-004 D-8).
 * The cases use the fixed provider accounts of TST-004 test_data: the case's address is mapped to the fixed account's (the tag
 * `user+fixed-<key>@example.com`, no slot). The access code is read from the test secret through the helper and never printed.
 * The Android row is in the e2eAndroidBlackbox source set; the iOS row is the PM's manual check (TST-004/Q-3).
 */
class ProviderSignUpLoginE2eTest {
    @Test
    fun `tst_004_tc_1_1_1 a new Google user lands on the notice step without a password or a code, on the web`() =
        e2eTest("TC-1.1.1") { accounts, newVisitor ->
            // Given a visitor with no Fiare account, on the sign-up screen; the Google account is new.provider1@example.com
            val account = ProviderAccounts.newProvider1
            resetNoticeStepAccount(accounts.helper, account)
            val visitor = newVisitor("TC-1.1.1")
            visitor.openSignUpScreen()
            visitor.screenshot("sign-up-screen")

            // When they choose Google and finish Google's page with that account
            visitor.signInWithProvider(account)

            // Then they are back in Fiare on the notice step, and were not asked for a password or a code
            visitor.seeNoticeStepControls()
            visitor.assertNoPasswordOrCodeAsked()
            visitor.screenshot("notice-step")
        }

    @Test
    fun `tst_004_tc_1_2_1 a new Apple user lands on the notice step without a password or a code, on the web`() =
        e2eTest("TC-1.2.1") { accounts, newVisitor ->
            // Given a visitor with no Fiare account, on the sign-up screen; the Apple account is new.provider2@example.com,
            // which TST-004 test_data maps to the fixed account new.apple
            val account = ProviderAccounts.newApple
            resetNoticeStepAccount(accounts.helper, account)
            val visitor = newVisitor("TC-1.2.1")
            visitor.openSignUpScreen()
            visitor.screenshot("sign-up-screen")

            // When they choose Apple and finish Apple's page with that account
            visitor.signInWithProvider(account)

            // Then they are back in Fiare on the notice step, and were not asked for a password or a code
            visitor.seeNoticeStepControls()
            visitor.assertNoPasswordOrCodeAsked()
            visitor.screenshot("notice-step")
        }

    @Test
    fun `tst_004_tc_1_3_1 accepting the notice after a Google sign-in shows the calendar and the user can log a workout, on the web`() =
        e2eTest("TC-1.3.1") { accounts, newVisitor ->
            // Given a new user on the notice step after a Google sign-in with new.provider1@example.com
            val account = ProviderAccounts.newProvider1
            resetNoticeStepAccount(accounts.helper, account)
            val visitor = newVisitor("TC-1.3.1")
            visitor.openSignUpScreen()
            visitor.signInWithProvider(account)
            visitor.seeNoticeStepControls()

            // When they check the privacy-notice box and continue
            visitor.acceptNoticeStep()

            // Then the calendar is shown and the account is usable: they can log a workout, with no password or code typed
            visitor.seeSignedIn()
            visitor.see(Texts.CALENDAR)
            visitor.screenshot("calendar")
            visitor.logWorkoutSets("Barbell Bench Press", sets = 1, reps = 5, weightKg = "60")
            visitor.seeDotInside(visitor.today(), WorkoutTexts.CHEST_DOT)
            visitor.assertNoPasswordOrCodeAsked()
            visitor.screenshot("workout-logged")
        }

    @Test
    fun `tst_004_tc_2_1_1 a returning Google user sees the same workout, calendar and PR, on the web`() =
        e2eTest("TC-2.1.1") { accounts, newVisitor ->
            // Given a Google account (returning.google@example.com, the fixed account returning-google) that accepted the notice and
            // logged Bench Press 3 sets of 5 at 60 kg, and a client where nobody is logged in
            val account = ProviderAccounts.returningGoogle
            resetReturningAccountData(accounts.helper, account)
            newVisitor("TC-2.1.1-given").prepareReturningAccount(account, "Barbell Bench Press", "60")
            val visitor = newVisitor("TC-2.1.1")
            visitor.seeLoginScreen()

            // When the user chooses Google on the login screen and finishes Google's page with the same account
            visitor.signInWithProvider(account)

            // Then they are logged in and see the same workout, calendar and PR
            visitor.seeSignedIn()
            visitor.see(Texts.CALENDAR)
            visitor.seeDotInside(visitor.today(), WorkoutTexts.CHEST_DOT)
            visitor.screenshot("calendar-with-workout")
            visitor.click(Texts.PRS)
            visitor.page.getByText(HistoryTexts.setPattern(5, 60).toPattern()).first().waitFor()
            visitor.screenshot("pr-dashboard")
            visitor.seeTodaysWorkout("Barbell Bench Press", reps = 5, weightKg = 60)
        }

    @Test
    fun `tst_004_tc_2_2_1 a returning Apple user sees the same workout, calendar and PR, on the web`() =
        e2eTest("TC-2.2.1") { accounts, newVisitor ->
            // Given an Apple account (returning.apple@example.com, the fixed account returning-apple) that accepted the notice and
            // logged Squat 3 sets of 5 at 80 kg, and a client where nobody is logged in
            val account = ProviderAccounts.returningApple
            resetReturningAccountData(accounts.helper, account)
            newVisitor("TC-2.2.1-given").prepareReturningAccount(account, "Back Squat", "80")
            val visitor = newVisitor("TC-2.2.1")
            visitor.seeLoginScreen()

            // When the user chooses Apple on the login screen and finishes Apple's page with the same account
            visitor.signInWithProvider(account)

            // Then they are logged in and see the same workout, calendar and PR
            visitor.seeSignedIn()
            visitor.see(Texts.CALENDAR)
            visitor.seeDotInside(visitor.today(), HistoryTexts.LEGS_DOT)
            visitor.screenshot("calendar-with-workout")
            visitor.click(Texts.PRS)
            visitor.page.getByText(HistoryTexts.setPattern(5, 80).toPattern()).first().waitFor()
            visitor.screenshot("pr-dashboard")
            visitor.seeTodaysWorkout("Back Squat", reps = 5, weightKg = 80)
        }

    @Test
    fun `tst_004_tc_2_4_1 after logging out of a Google login the calendar needs a login again, on the web`() =
        e2eTest("TC-2.4.1") { accounts, newVisitor ->
            // Given a user who logged in with Google (the fixed account returning-google) and then logged out
            val account = ProviderAccounts.returningGoogle
            val visitor = newVisitor("TC-2.4.1")
            visitor.seeLoginScreen()
            visitor.signInWithProvider(account)
            visitor.seeSignedIn()
            visitor.signOut()
            visitor.seeLoginScreen()

            // When they open a screen with user data, such as the calendar (back navigation, then the app's address)
            visitor.page.goBack()
            if (!visitor.page.url().startsWith(DevStack.APP_URL)) visitor.page.navigate(DevStack.APP_URL)
            visitor.seeLoginScreen()
            assertEquals(0, visitor.page.getByText(Texts.CALENDAR).count(), "no user data is shown after going back")
            visitor.page.navigate(DevStack.APP_URL)

            // Then login is required again
            visitor.seeLoginScreen()
            assertEquals(0, visitor.page.getByText(Texts.CALENDAR).count(), "no user data is shown after logout")
            visitor.screenshot("login-screen")
        }

    @Test
    fun `tst_007_tc_3_2_2 a login leaves no token in an address or a log and is sent only to the sign-in service and the API over HTTPS`() =
        e2eTest("TC-3.2.2") { accounts, newVisitor ->
            // examples: (method, the account that logs in with it). TST-007 e2e: the stand-in's pages are Apple's and Google's.
            val rows = listOf("an-email-and-a-password", "apple", "google")
            for (row in rows) {
                // Given a user on the login screen at https://fiare.app/app, while every page address of the browser and every request
                // is recorded (the user has a workout of today to open)
                val visitor = newVisitor("TC-3.2.2-$row")
                val email = accounts.fixedEmail("ana.lifter@example.com")
                val apple = ProviderAccounts.returningApple
                val google = ProviderAccounts.returningGoogle
                when (row) {
                    "apple" -> {
                        resetReturningAccountData(accounts.helper, apple)
                        newVisitor("TC-3.2.2-$row-given").prepareReturningAccount(apple, "Back Squat", "80")
                    }
                    "google" -> {
                        resetReturningAccountData(accounts.helper, google)
                        newVisitor("TC-3.2.2-$row-given").prepareReturningAccount(google, "Barbell Bench Press", "60")
                    }
                    else -> {
                        accounts.prepareFixed(email, FIXED_PASSWORD)
                        accounts.logWorkoutOn(email, FIXED_PASSWORD, visitor.today(), DotWorkout.SQUAT)
                    }
                }
                visitor.seeLoginScreenAtAppAddress()
                val trace = LoginTrace(visitor)
                trace.watchSecret(FIXED_PASSWORD)

                // When they log in with <method>, reload the page, open a workout and log out
                when (row) {
                    "apple" -> visitor.signInWithProvider(apple)
                    "google" -> visitor.signInWithProvider(google)
                    else -> visitor.logIn(email, FIXED_PASSWORD)
                }
                visitor.seeSignedIn()
                trace.noteTokens()
                visitor.page.reload()
                visitor.seeSignedIn()
                trace.noteTokens()
                val exercise = if (row == "google") "Barbell Bench Press" else "Back Squat"
                visitor.openTheDaysWorkout(visitor.today(), exercise)
                visitor.screenshot("workout-opened")
                visitor.signOut()
                visitor.seeLoginScreen()

                // Then no page address and no line of the application logs (the browser's console) holds a token of the login. The
                // login is sent only to the sign-in service and the API, and only over HTTPS
                trace.assertNoTokenInAddressesOrLogs()
                trace.assertLoginSentOnlyToSignInServiceAndApi()
            }
        }
}

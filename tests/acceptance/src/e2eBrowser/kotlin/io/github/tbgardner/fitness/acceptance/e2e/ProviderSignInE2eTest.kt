package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.DotWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.HomeTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.ProviderTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.UserIdentity
import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.acceptNoticeStep
import io.github.tbgardner.fitness.acceptance.e2e.support.acceptNoticeStepIfShownAndSeeSignedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.assertAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.assertHomePageNeverShown
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNeverDrew
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNobodyLoggedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNotLoggedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNothingRetrievable
import io.github.tbgardner.fitness.acceptance.e2e.support.chooseLogInWithYourEmail
import io.github.tbgardner.fitness.acceptance.e2e.support.chooseProvider
import io.github.tbgardner.fitness.acceptance.e2e.support.closeBrowserAndOpen
import io.github.tbgardner.fitness.acceptance.e2e.support.closeTabAndOpen
import io.github.tbgardner.fitness.acceptance.e2e.support.daysAgo
import io.github.tbgardner.fitness.acceptance.e2e.support.deleteAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logInAna
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutSets
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutWithNewCustomExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.noticeStepIsShown
import io.github.tbgardner.fitness.acceptance.e2e.support.passTime
import io.github.tbgardner.fitness.acceptance.e2e.support.profileField
import io.github.tbgardner.fitness.acceptance.e2e.support.requireDevDestructive
import io.github.tbgardner.fitness.acceptance.e2e.support.resetNoticeStepAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.resetReturningAccountData
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarWithWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeLoginScreenNotSignUp
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoticeStep
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoticeStepControls
import io.github.tbgardner.fitness.acceptance.e2e.support.seeSignUpScreen
import io.github.tbgardner.fitness.acceptance.e2e.support.signInWithProvider
import io.github.tbgardner.fitness.acceptance.e2e.support.strictlyNoWorkoutsOrCustomExercises
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Cancelling and failing on the stand-in's page, leaving the notice step, deleting a Google account and an Apple user who hides
 * their email (TST-004 e2e, CP-004/US-4, US-5, US-6, US-7): the full web app against dev, signing in through the stand-in's page
 * (ARCH-004 D-8) with a dev build that has `testProviders` on. TC-5.5.1 and TC-6.4.1 need a new or re-created user and run only in
 * the `dev-destructive` job; run them apart by name (`--tests '*tst_004_tc_5_5_1*'`).
 */
class ProviderSignInE2eTest {
    @Test
    fun `tst_004_tc_4_3_1 cancelling on the provider's page leads back to the screen the visitor started from with no account`() =
        e2eTest("TST-004_TC-4.3.1") { _, newVisitor ->
            // examples: (provider, started from the sign-up screen)
            val rows = listOf(
                StandInProvider.GOOGLE to false,
                StandInProvider.APPLE to false,
                StandInProvider.GOOGLE to true,
                StandInProvider.APPLE to true,
            )
            for ((provider, fromSignUp) in rows) {
                val row = "${provider.label.lowercase()}-from-${if (fromSignUp) "sign-up" else "login"}"
                // Given a visitor on the login (or sign-up) screen who chose Google (or Apple)
                val visitor = newVisitor("TST-004_TC-4.3.1-$row")
                visitor.seeLoginScreen()
                if (fromSignUp) {
                    visitor.click(Texts.SIGN_UP)
                    visitor.seeSignUpScreen()
                }
                val providerPage = visitor.chooseProvider(provider)
                visitor.screenshot("provider-page")

                // When they cancel in the provider's page
                providerPage.cancel()

                // Then they are back on the screen they started from, a message says the sign-in was cancelled,
                // no account is created (a cancel issues no account id) and nobody is logged in
                visitor.seeMessage("auth_error_provider_cancelled")
                // (the sign-up screen has no "Log in" button, so assertNotLoggedIn would wait for one there)
                if (fromSignUp) visitor.seeSignUpScreen() else visitor.seeLoginScreenNotSignUp()
                visitor.assertNoNavigation()
                visitor.screenshot("cancelled")
            }
        }

    @Test
    fun `tst_004_tc_4_4_1 an error on the provider's page leads back to login with a failure message and no account`() =
        e2eTest("TC-4.4.1") { _, newVisitor ->
            // Given a visitor on the login screen who chose Google
            val visitor = newVisitor("TC-4.4.1")
            visitor.seeLoginScreen()
            val providerPage = visitor.chooseProvider(StandInProvider.GOOGLE)
            visitor.screenshot("provider-page")

            // When the provider's page finishes with an error
            providerPage.fail()

            // Then they are back on the login screen, a message says the sign-in failed and to try again or to use email and
            // password, no account is created and nobody is logged in
            visitor.seeMessage("auth_error_provider_failed")
            visitor.seeLoginScreenNotSignUp()
            visitor.assertNotLoggedIn()
            visitor.screenshot("failed")
        }

    @Test
    fun `tst_004_tc_5_5_1 the notice step's link to log in with email leaves the step, creates nothing and shows login`() {
        requireDevDestructive()
        e2eTest("TC-5.5.1") { _, newVisitor ->
            val helper = AcceptanceHelper()
            // Given the notice step (a new Google user, the stand-in account notice-delete)
            val account = ProviderAccounts.newUsers.first { it.key == "notice-delete" }
            val visitor = newVisitor("TC-5.5.1")
            visitor.seeLoginScreen()
            visitor.signInWithProvider(account)
            visitor.seeNoticeStep()
            assertTrue(
                runBlocking { helper.providerUserExists(account.provider, account.accountId()) },
                "given: the new user exists while the notice step is shown",
            )

            // When it is shown, and the user chooses to log in with their email
            visitor.see(ProviderTexts.LOG_IN_WITH_YOUR_EMAIL) // it says "Already have an account? Log in with your email"
            visitor.screenshot("notice-step")
            visitor.chooseLogInWithYourEmail()

            // Then the step is left and the login screen is shown
            visitor.seeLoginScreenNotSignUp()
            visitor.assertNotLoggedIn()
            assertTrue(!visitor.noticeStepIsShown(), "the notice step is gone")
            visitor.screenshot("login")
            // and nothing is created: the new user is gone (the deletion is asynchronous, so this waits for it)
            var exists = true
            val deadline = System.currentTimeMillis() + USER_GONE_MS
            while (exists && System.currentTimeMillis() < deadline) {
                exists = runBlocking { helper.providerUserExists(account.provider, account.accountId()) }
                if (exists) visitor.page.waitForTimeout(POLL_MS)
            }
            if (exists) fail("the new user still exists ${USER_GONE_MS / 1000} s after the link was chosen")
        }
    }

    @Test
    fun `tst_004_tc_6_4_1 deleting a Google account logs the user out, and signing in again makes a new account`() {
        requireDevDestructive()
        e2eTest("TC-6.4.1") { _, newVisitor ->
            // Given a logged-in user with a Google account (the stand-in account google-delete) and one logged workout with a
            // custom exercise. The run begins on what the last run left: a new account at the notice step, which is accepted.
            val account = ProviderAccounts.newUsers.first { it.key == "google-delete" }
            val visitor = newVisitor("TC-6.4.1")
            val identityOf = UserIdentity(visitor)
            visitor.seeLoginScreen()
            visitor.signInWithProvider(account)
            visitor.acceptNoticeStepIfShownAndSeeSignedIn()
            visitor.logWorkoutWithNewCustomExercise("Landmine Press", 8, "30")
            val today = visitor.today()
            val identity = identityOf.await(visitor)
            visitor.seeDotInside(today, ProviderTexts.SHOULDERS_DOT)
            visitor.screenshot("before-deletion")

            // When they typed DELETE and the deletion completes
            visitor.deleteAccount("DELETE")

            // Then they were logged out by the deletion
            visitor.assertNotLoggedIn()
            visitor.screenshot("logged-out")
            // and their account, workout and custom exercises are no longer retrievable by anyone
            visitor.assertNothingRetrievable(identity, today)
            visitor.screenshot("nothing-retrievable")

            // and when they sign in with the same Google account again, it makes a new account, which starts on the notice step
            val again = UserIdentity(visitor)
            visitor.signInWithProvider(account)
            visitor.seeNoticeStep()
            visitor.screenshot("new-account-notice-step")
            // with no workouts (the notice step is accepted so that the API can be read; it is left for the next run)
            visitor.acceptNoticeStep()
            visitor.seeSignedIn()
            visitor.strictlyNoWorkoutsOrCustomExercises(again.await(visitor), today)
            visitor.screenshot("new-account")
        }
    }

    @Test
    fun `tst_004_tc_7_1_1 an Apple user who hides their email logs a workout and logs in again to the same account`() =
        e2eTest("TC-7.1.1") { _, newVisitor ->
            // Given a visitor who signs in with Apple and chooses to hide their email address (the fixed hidden-email account),
            // whose workouts of earlier runs are removed first (the helper never deletes the user)
            val account = ProviderAccounts.hiddenApple
            runBlocking { AcceptanceHelper().resetProviderUserData(account.provider, account.accountId()) }
            val visitor = newVisitor("TC-7.1.1")
            val identityOf = UserIdentity(visitor)
            visitor.seeLoginScreen()
            visitor.signInWithProvider(account)

            // When they accept the notice step (a fixed account has accepted it in an earlier run), log a workout
            // (Overhead Press 3 sets of 5 at 40 kg), then log out and log in again with Apple
            visitor.acceptNoticeStepIfShownAndSeeSignedIn()
            visitor.logWorkoutSets("Overhead Press", sets = 3, reps = 5, weightKg = "40")
            val today = visitor.today()

            // Then an account is created with the hidden email,
            val first = identityOf.await(visitor)
            assertEquals(account.shownEmail(), visitor.profileField(first, "email"), "the account has the hidden email")
            val userId = visitor.profileField(first, "userId")
            // the workout shows on the calendar and its PR is shown
            visitor.seeDotInside(today, ProviderTexts.SHOULDERS_DOT)
            visitor.click(Texts.PRS)
            visitor.see("Overhead Press")
            visitor.page.getByText(HistoryTexts.setPattern(5, 40).toPattern()).first().waitFor()
            visitor.screenshot("workout-and-pr")
            visitor.click(Texts.CALENDAR)

            visitor.signOut()
            visitor.seeLoginScreen()
            val secondIdentity = UserIdentity(visitor)
            visitor.signInWithProvider(account)

            // and the second login with Apple is to the same account: no notice step, the workout is still there, same profile
            visitor.seeSignedIn()
            assertTrue(!visitor.noticeStepIsShown(), "the second login is not at the notice step")
            visitor.seeDotInside(today, ProviderTexts.SHOULDERS_DOT)
            val second = secondIdentity.await(visitor)
            assertEquals(userId, visitor.profileField(second, "userId"), "the second login is to the same account")
            assertEquals(account.shownEmail(), visitor.profileField(second, "email"), "the same hidden email")
            visitor.screenshot("second-login")
        }

    @Test
    fun `tst_007_tc_4_1_1 a remembered login opens the calendar with the workout after the tab or the whole browser was closed`() =
        e2eTest("TC-4.1.1") { accounts, newVisitor ->
            // examples: (method, what is closed)
            val rows = listOf(
                Triple("email", false, "tab"),
                Triple("email", true, "browser"),
                Triple("apple", false, "tab"),
                Triple("apple", true, "browser"),
                Triple("google", false, "tab"),
                Triple("google", true, "browser"),
            )
            for ((method, wholeBrowser, closed) in rows) {
                // Given a user with a workout two days before the login logged in with <method> and did not log out
                val visitor = newVisitor("TC-4.1.1-$method-$closed")
                val workoutDate = visitor.daysAgo(2)
                when (method) {
                    "email" -> visitor.logInAna(accounts, accounts.fixedEmail("ana@example.com"), workoutDate, DotWorkout.SQUAT)
                    else -> {
                        val account = if (method == "apple") ProviderAccounts.returningApple else ProviderAccounts.returningGoogle
                        resetReturningAccountData(accounts.helper, account)
                        visitor.seeLoginScreen()
                        visitor.signInWithProvider(account)
                        visitor.acceptNoticeStepIfShownAndSeeSignedIn()
                        visitor.logWorkout("Back Squat", 5, "100", HistoryTexts.dateTime(workoutDate, "10:00"))
                    }
                }

                // When they close the tab, or the whole browser, and open https://fiare.app in a new tab the day after the login
                visitor.passTime(Duration.ofDays(1))
                if (wholeBrowser) visitor.closeBrowserAndOpen(DevStack.WEB_APP_URL) else visitor.closeTabAndOpen(DevStack.WEB_APP_URL)

                // Then the calendar with their workout is shown at the app address, without a tap or a typed field
                visitor.seeCalendarWithWorkout(workoutDate, DotWorkout.SQUAT)
                visitor.screenshot("calendar")
            }
        }

    @Test
    fun `tst_007_tc_4_6_1 a new user who left the notice step without accepting comes back to the notice step`() =
        e2eTest("TC-4.6.1") { accounts, newVisitor ->
            // examples: provider. The notice-step accounts are the stand-in's new Apple and Google users (TST-004 test_data)
            for ((row, account) in listOf("apple" to ProviderAccounts.newApple, "google" to ProviderAccounts.newProvider1)) {
                // Given a new user signed in with <provider> for the first time and closed the tab on the notice step without accepting
                resetNoticeStepAccount(accounts.helper, account)
                val visitor = newVisitor("TC-4.6.1-$row")
                visitor.seeLoginScreen()
                visitor.signInWithProvider(account)
                visitor.seeNoticeStepControls()

                // When they open https://fiare.app in a new tab
                visitor.closeTabAndOpen(DevStack.WEB_APP_URL)

                // Then the notice step is shown, not the calendar and not the home page
                visitor.seeNoticeStepControls()
                visitor.assertNoNavigation()
                visitor.assertNeverDrew(HomeTexts.GET_STARTED, "the home page")
                // The calendar's empty frame may be seen for a moment before the step (ARCH-007 D-5), so the shown screen is checked,
                // now and again two seconds later
                visitor.assertProfileNotVisible()
                visitor.page.waitForTimeout(NOTICE_STEP_STAYS_MS)
                assertTrue(visitor.noticeStepIsShown(), "the notice step is still shown")
                visitor.seeNoticeStepControls()
                visitor.assertProfileNotVisible()
                visitor.screenshot("notice-step")
            }
        }

    @Test
    fun `tst_007_tc_5_1_1 a provider sign-in that finishes shows the calendar at the app address and never the home page`() =
        e2eTest("TC-5.1.1") { _, newVisitor ->
            // examples: provider. The accounts are the stand-in's returning ones, which accepted the privacy notice
            for ((row, account) in listOf("google" to ProviderAccounts.returningGoogle, "apple" to ProviderAccounts.returningApple)) {
                // Given a <provider> account that has accepted the privacy notice, on the login screen at https://fiare.app/app
                val visitor = newVisitor("TC-5.1.1-$row")
                visitor.seeLoginScreen()
                visitor.assertAtAppAddress()

                // When the user chooses <provider> and finishes the provider's page
                visitor.signInWithProvider(account)
                visitor.acceptNoticeStepIfShownAndSeeSignedIn() // only when an earlier case reset the account's notice

                // Then the calendar is shown at the app address, and the home page is not shown at any moment on the way
                visitor.seeCalendarAtAppAddress()
                visitor.assertHomePageNeverShown()
                visitor.screenshot("calendar")
            }
        }

    @Test
    fun `tst_007_tc_5_2_1 cancelling on the provider's page leads back to the same screen at the app address with no account`() =
        e2eTest("TC-5.2.1") { _, newVisitor ->
            // examples: (provider, screen)
            val rows = listOf(
                StandInProvider.GOOGLE to false,
                StandInProvider.GOOGLE to true,
                StandInProvider.APPLE to false,
                StandInProvider.APPLE to true,
            )
            for ((provider, fromSignUp) in rows) {
                val screen = if (fromSignUp) "sign-up" else "login"
                // Given a visitor without an account who started a sign-in with <provider> on the <screen> screen of the web app
                val visitor = newVisitor("TC-5.2.1-${provider.label.lowercase()}-$screen")
                visitor.seeLoginScreen()
                if (fromSignUp) {
                    visitor.click(Texts.SIGN_UP)
                    visitor.seeSignUpScreen()
                }
                val providerPage = visitor.chooseProvider(provider)

                // When they cancel it in the provider's page
                providerPage.cancel()

                // Then they are back on the <screen> screen at the app address, not on the home page. A message says that the
                // sign-in was cancelled. No account is created (a cancel issues no account id) and nobody is logged in
                visitor.seeMessage("auth_error_provider_cancelled")
                if (fromSignUp) visitor.seeSignUpScreen() else visitor.seeLoginScreenNotSignUp()
                visitor.assertAtAppAddress()
                visitor.assertHomePageNeverShown()
                visitor.assertNobodyLoggedIn()
                visitor.screenshot("cancelled")
            }
        }

    @Test
    fun `tst_007_tc_5_2_2 an error on the provider's page leads back to the same screen at the app address with no account`() =
        e2eTest("TC-5.2.2") { _, newVisitor ->
            // examples: screen
            for (fromSignUp in listOf(false, true)) {
                val screen = if (fromSignUp) "sign-up" else "login"
                // Given a visitor without an account who started a sign-in with Google on the <screen> screen of the web app
                val visitor = newVisitor("TC-5.2.2-$screen")
                visitor.seeLoginScreen()
                if (fromSignUp) {
                    visitor.click(Texts.SIGN_UP)
                    visitor.seeSignUpScreen()
                }
                val providerPage = visitor.chooseProvider(StandInProvider.GOOGLE)

                // When the provider's page finishes with an error
                providerPage.fail()

                // Then they are back on the <screen> screen at the app address, not on the home page. A message says that the
                // sign-in failed and to try again or to use email and password. No account is created and nobody is logged in
                visitor.seeMessage("auth_error_provider_failed")
                if (fromSignUp) visitor.seeSignUpScreen() else visitor.seeLoginScreenNotSignUp()
                visitor.assertAtAppAddress()
                visitor.assertHomePageNeverShown()
                visitor.assertNobodyLoggedIn()
                visitor.screenshot("failed")
            }
        }

    /** No visible element has the text "Profile", the navigation entry of every signed-in screen. */
    private fun Visitor.assertProfileNotVisible() {
        val visible = page.getByText(Texts.PROFILE, Page.GetByTextOptions().setExact(true)).all().count { it.isVisible }
        assertEquals(0, visible, "no \"${Texts.PROFILE}\" is shown: the notice step is on the screen, not the calendar")
    }

    private companion object {
        const val NOTICE_STEP_STAYS_MS = 2_000.0
        const val USER_GONE_MS = 60_000L
        const val POLL_MS = 1_000.0
    }
}

package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.ProviderTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.UserIdentity
import io.github.tbgardner.fitness.acceptance.e2e.support.acceptNoticeStep
import io.github.tbgardner.fitness.acceptance.e2e.support.acceptNoticeStepIfShownAndSeeSignedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNotLoggedIn
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNothingRetrievable
import io.github.tbgardner.fitness.acceptance.e2e.support.chooseLogInWithYourEmail
import io.github.tbgardner.fitness.acceptance.e2e.support.chooseProvider
import io.github.tbgardner.fitness.acceptance.e2e.support.deleteAccount
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutSets
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutWithNewCustomExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.noticeStepIsShown
import io.github.tbgardner.fitness.acceptance.e2e.support.profileField
import io.github.tbgardner.fitness.acceptance.e2e.support.requireDevDestructive
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeLoginScreenNotSignUp
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoticeStep
import io.github.tbgardner.fitness.acceptance.e2e.support.seeSignUpScreen
import io.github.tbgardner.fitness.acceptance.e2e.support.signInWithProvider
import io.github.tbgardner.fitness.acceptance.e2e.support.strictlyNoWorkoutsOrCustomExercises
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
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
        e2eTest("TC-4.3.1") { _, newVisitor ->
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
                val visitor = newVisitor("TC-4.3.1-$row")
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

    private companion object {
        const val USER_GONE_MS = 60_000L
        const val POLL_MS = 1_000.0
    }
}

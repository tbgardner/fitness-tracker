package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertTrue

/**
 * Cancelling and failing on the stand-in's page, and an Apple user who hides their email (TST-004 e2e on the Android emulator;
 * PLAN-004/TASK-25): the full app against dev with a build that has `testProviders` on, the stand-in's page in the Custom Tab driven
 * by [ProviderSheet]. Each test runs in its own process state (`pm clear` in [BlackboxApp]). These cases use Cancel, Fail or a
 * fixed account id, so they add no billed user. TC-5.5.1 and TC-6.4.1 need a new user and run on the browser only (ARCH-004 D-8:
 * six new users per dev-destructive run). The hidden email itself is read from the profile in the browser case: this module sees the
 * app only through the accessibility tree and holds no token.
 */
class ProviderSignInBlackboxE2eTest {
    private fun accessCode() = runBlocking { AcceptanceHelper().testProviderAccessCode() }

    private fun BlackboxApp.signInWith(account: ProviderAccount) {
        press("Continue with ${account.provider.label}")
        val sheet = ProviderSheet()
        sheet.awaitShown(account.provider)
        sheet.signIn(account.form(), accessCode())
        sheet.awaitClosed()
    }

    @Test
    fun tst_004_tc_4_3_1_cancellingOnTheProvidersPageLeadsBackToTheScreenTheVisitorStartedFromWithNoAccount() {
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
            val app = BlackboxApp()
            app.openFromLauncher()
            app.assertLoginScreenShown()
            if (fromSignUp) app.openSignUpScreen()
            app.press("Continue with ${provider.label}")
            val sheet = ProviderSheet()
            sheet.awaitShown(provider)
            app.screenshot("TC-4.3.1", "$row-provider-page")

            // When they cancel in the provider's page
            sheet.cancel()
            sheet.awaitClosed()

            // Then they are back on the screen they started from, a message says the sign-in was cancelled, no account is
            // created (a cancel issues no account id) and nobody is logged in
            app.assertMessage(app.message("auth_error_provider_cancelled"))
            if (fromSignUp) app.assertSignUpScreenShown() else app.assertLoginScreenNotSignUp()
            app.assertNotLoggedIn()
            app.screenshot("TC-4.3.1", "$row-cancelled")
        }
    }

    @Test
    fun tst_004_tc_4_4_1_anErrorOnTheProvidersPageLeadsBackToLoginWithAFailureMessageAndNoAccount() {
        // Given a visitor on the login screen who chose Google
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()
        app.press("Continue with Google")
        val sheet = ProviderSheet()
        sheet.awaitShown(StandInProvider.GOOGLE)
        app.screenshot("TC-4.4.1", "provider-page")

        // When the provider's page finishes with an error
        sheet.fail()
        sheet.awaitClosed()

        // Then they are back on the login screen, a message says the sign-in failed and to try again or to use email and
        // password, no account is created and nobody is logged in
        app.assertMessage(app.message("auth_error_provider_failed"))
        app.assertLoginScreenNotSignUp()
        app.assertNotLoggedIn()
        app.screenshot("TC-4.4.1", "failed")
    }

    @Test
    fun tst_004_tc_7_1_1_anAppleUserWhoHidesTheirEmailLogsAWorkoutAndLogsInAgainToTheSameAccount() {
        // Given a visitor who signs in with Apple and chooses to hide their email address (the fixed hidden-email account),
        // whose workouts of earlier runs are removed first (the helper never deletes the user)
        val account = ProviderAccounts.hiddenApple
        runBlocking { AcceptanceHelper().resetProviderUserData(account.provider, account.accountId()) }
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()
        app.signInWith(account)

        // When they accept the notice step (a fixed account has accepted it in an earlier run), log a workout
        // (Overhead Press 3 sets of 5 at 40 kg), then log out and log in again with Apple
        app.assertNoticeOrSignedIn()
        if (app.isShown("One more step")) {
            app.tick("I accept the privacy notice")
            app.press("Continue")
        }
        app.assertLoggedIn()
        val today = LocalDate.now().toString()
        logWorkout(app, "Overhead Press", sets = 3, reps = 5, weightKg = "40")

        // Then the workout shows on the calendar and its PR is shown
        app.seeMatching("Calendar day $today.*Shoulders dot.*")
        app.press("PRs")
        app.see("Overhead Press")
        app.seeMatching(".*\\b5\\s*×\\s*40(\\.0+)?\\b.*")
        app.screenshot("TC-7.1.1", "workout-and-pr")
        app.press("Calendar")

        app.signOut()
        app.assertLoginScreenShown()
        app.signInWith(account)

        // and the second login with Apple is to the same account: no notice step, and the workout is still there
        app.assertLoggedIn()
        assertTrue(!app.isShown("One more step"), "the second login is not at the notice step")
        app.seeMatching("Calendar day $today.*Shoulders dot.*")
        app.screenshot("TC-7.1.1", "second-login")
    }

    private fun logWorkout(app: BlackboxApp, exercise: String, sets: Int, reps: Int, weightKg: String) {
        app.pressLast("Log workout")
        app.press("Add exercise")
        app.type("Search exercises", exercise)
        app.chooseRow(exercise)
        for (n in 1..sets) {
            app.press("Add set to $exercise")
            app.type("$exercise set $n reps", reps.toString())
            app.type("$exercise set $n weight (kg)", weightKg)
        }
        app.press("Save workout")
        app.see("Log workout")
    }
}

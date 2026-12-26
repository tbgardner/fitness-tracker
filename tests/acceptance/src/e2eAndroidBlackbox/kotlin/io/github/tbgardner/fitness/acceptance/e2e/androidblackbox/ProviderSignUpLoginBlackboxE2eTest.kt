package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertFalse

/**
 * Signing up and logging in with Apple and Google, the Android row of the examples (TST-004 levels: e2e; CP-004/US-1, CP-004/US-2).
 * The app (a dev build with `testProviders` on) runs as its own app and the provider's page is the stand-in's, shown in the Custom
 * Tab. The cases use the fixed provider accounts of TST-004 test_data (the case's address is mapped to the fixed account's). The
 * access code is read from the test secret through the helper and never printed. The web row is ProviderSignInE2eTest; the iOS row
 * is the PM's manual check (TST-004/Q-3).
 */
class ProviderSignUpLoginBlackboxE2eTest {
    private val helper = AcceptanceHelper()

    private fun accessCode() = runBlocking { helper.testProviderAccessCode() }

    @Test
    fun tst_004_tc_1_1_1_aNewGoogleUserLandsOnTheNoticeStepWithoutAPasswordOrACode_onAndroid() {
        // Given a visitor with no Fiare account, on the sign-up screen; the Google account is new.provider1@example.com
        resetNoticeStepAccount(helper, ProviderAccounts.newProvider1)
        val app = BlackboxApp()
        app.openFromLauncher()
        app.openSignUpScreen()
        app.screenshot("TC-1.1.1", "sign-up-screen")

        // When they choose Google and finish Google's page with that account
        app.signInWithProvider(ProviderAccounts.newProvider1, accessCode())

        // Then they are back in Fiare on the notice step, and were not asked for a password or a code
        app.seeNoticeStep()
        app.assertNoPasswordOrCodeAsked()
        app.screenshot("TC-1.1.1", "notice-step")
    }

    @Test
    fun tst_004_tc_1_2_1_aNewAppleUserLandsOnTheNoticeStepWithoutAPasswordOrACode_onAndroid() {
        // Given a visitor with no Fiare account, on the sign-up screen; the Apple account is new.provider2@example.com, which
        // TST-004 test_data maps to the fixed account new.apple
        resetNoticeStepAccount(helper, ProviderAccounts.newApple)
        val app = BlackboxApp()
        app.openFromLauncher()
        app.openSignUpScreen()
        app.screenshot("TC-1.2.1", "sign-up-screen")

        // When they choose Apple and finish Apple's page with that account
        app.signInWithProvider(ProviderAccounts.newApple, accessCode())

        // Then they are back in Fiare on the notice step, and were not asked for a password or a code
        app.seeNoticeStep()
        app.assertNoPasswordOrCodeAsked()
        app.screenshot("TC-1.2.1", "notice-step")
    }

    @Test
    fun tst_004_tc_1_3_1_acceptingTheNoticeAfterAGoogleSignInShowsTheCalendarAndTheUserCanLogAWorkout_onAndroid() {
        // Given a new user on the notice step after a Google sign-in with new.provider1@example.com
        resetNoticeStepAccount(helper, ProviderAccounts.newProvider1)
        val app = BlackboxApp()
        app.openFromLauncher()
        app.openSignUpScreen()
        app.signInWithProvider(ProviderAccounts.newProvider1, accessCode())
        app.seeNoticeStep()

        // When they check the privacy-notice box and continue
        app.acceptNotice()

        // Then the calendar is shown and the account is usable: they can log a workout, with no password or code typed
        app.assertLoggedIn()
        app.see(ProviderTexts.CALENDAR)
        app.screenshot("TC-1.3.1", "calendar")
        app.logWorkoutOfSets("Barbell Bench Press", sets = 1, reps = 5, weightKg = "60")
        app.seeLabelContaining("Calendar day ${today()}, ${ProviderTexts.CHEST_DOT}")
        app.assertNoPasswordOrCodeAsked()
        app.screenshot("TC-1.3.1", "workout-logged")
    }

    @Test
    fun tst_004_tc_2_1_1_aReturningGoogleUserSeesTheSameWorkoutCalendarAndPr_onAndroid() {
        // Given the Google account returning.google@example.com (the fixed account returning-google) that accepted the notice and
        // logged Bench Press 3 sets of 5 at 60 kg
        val account = ProviderAccounts.returningGoogle
        resetReturningAccountData(helper, account)
        val code = accessCode()
        BlackboxApp().prepareReturningAccount(account, code, "Barbell Bench Press", "60")
        // and a client where nobody is logged in
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()

        // When the user chooses Google on the login screen and finishes Google's page with the same account
        app.signInWithProvider(account, code)

        // Then they are logged in and see the same workout, calendar and PR
        app.assertLoggedIn()
        app.see(ProviderTexts.CALENDAR)
        app.seeLabelContaining("Calendar day ${today()}, ${ProviderTexts.CHEST_DOT}")
        app.screenshot("TC-2.1.1", "calendar-with-workout")
        app.press(ProviderTexts.PRS)
        app.seeLabelContaining("5 × 60")
        app.screenshot("TC-2.1.1", "pr-dashboard")
        app.seeTodaysWorkout("Barbell Bench Press", reps = 5, weightKg = 60.0)
    }

    @Test
    fun tst_004_tc_2_2_1_aReturningAppleUserSeesTheSameWorkoutCalendarAndPr_onAndroid() {
        // Given the Apple account returning.apple@example.com (the fixed account returning-apple) that accepted the notice and
        // logged Squat 3 sets of 5 at 80 kg
        val account = ProviderAccounts.returningApple
        resetReturningAccountData(helper, account)
        val code = accessCode()
        BlackboxApp().prepareReturningAccount(account, code, "Back Squat", "80")
        // and a client where nobody is logged in
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()

        // When the user chooses Apple on the login screen and finishes Apple's page with the same account
        app.signInWithProvider(account, code)

        // Then they are logged in and see the same workout, calendar and PR
        app.assertLoggedIn()
        app.see(ProviderTexts.CALENDAR)
        app.seeLabelContaining("Calendar day ${today()}, ${ProviderTexts.LEGS_DOT}")
        app.screenshot("TC-2.2.1", "calendar-with-workout")
        app.press(ProviderTexts.PRS)
        app.seeLabelContaining("5 × 80")
        app.screenshot("TC-2.2.1", "pr-dashboard")
        app.seeTodaysWorkout("Back Squat", reps = 5, weightKg = 80.0)
    }

    @Test
    fun tst_004_tc_2_4_1_afterLoggingOutOfAGoogleLoginTheCalendarNeedsALoginAgain_onAndroid() {
        // Given a user who logged in with Google (the fixed account returning-google) and then logged out
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()
        app.signInWithProvider(ProviderAccounts.returningGoogle, accessCode())
        app.assertLoggedIn()
        app.signOut()
        app.assertLoginScreenShown()

        // When they open a screen with user data, such as the calendar (the app is ended and opened again)
        app.sendToBackgroundAndEndProcess()
        app.openFromLauncher()

        // Then login is required again
        app.assertLoginScreenShown()
        app.assertNotLoggedIn()
        assertFalse(app.isShown(ProviderTexts.CALENDAR), "no user data is shown after logout")
        app.screenshot("TC-2.4.1", "login-screen")
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals

/**
 * How the browser e2e tests of signing up and logging in with Apple and Google (TST-004 e2e level) move through the app. The texts
 * are those of ARCH-004 §3.2: "Continue with Apple", "Continue with Google", "One more step", "I accept the privacy notice",
 * "Continue". The provider's own page is the stand-in's ([ProviderPage]); the access code comes from the test secret through the
 * acceptance helper and is typed, never printed.
 */
/**
 * Given: a returning account has no workouts or custom exercises left from an earlier run (FLC-078, TST-004 test_data). The account
 * stays signed up and accepted.
 */
fun resetReturningAccountData(helper: AcceptanceHelper, account: ProviderAccount) = runBlocking {
    helper.resetProviderUserData(account.provider, account.accountId())
    Unit
}

/**
 * Given: the notice-step account is "not accepted" and has no workouts (FLC-077, TST-004 test_data), so its next sign-in meets the
 * notice step. The account stays; only its accepted version, profile and data go.
 */
fun resetNoticeStepAccount(helper: AcceptanceHelper, account: ProviderAccount) = runBlocking {
    helper.resetProviderNotice(account.provider, account.accountId())
    helper.resetProviderUserData(account.provider, account.accountId())
    Unit
}

/**
 * A fresh visitor is on the login screen; "Sign up" opens the sign-up screen, where the two provider buttons are. The login screen
 * has the same two buttons at another height, so they don't tell that the sign-up screen is shown: its privacy-notice checkbox does.
 * Without that wait the next click lands where the login screen's button was, and no provider page opens (FLC-083).
 */
fun Visitor.openSignUpScreen() {
    seeLoginScreen()
    click(Texts.SIGN_UP)
    seeSignUpScreen()
    seeOffer(ProviderTexts.continueWith(StandInProvider.GOOGLE))
}

/** The notice step's checkbox and "Continue" are shown too, not only its heading. */
fun Visitor.seeNoticeStepControls() {
    seeNoticeStep()
    page.getByText(ProviderTexts.ACCEPT_PRIVACY_NOTICE, Page.GetByTextOptions().setExact(true)).first().waitFor()
    seeOffer(ProviderTexts.CONTINUE)
}

/** Nothing on the screen asks for a password or a code: no field with those labels is shown. */
fun Visitor.assertNoPasswordOrCodeAsked() {
    assertEquals(0, page.getByLabel(Texts.PASSWORD, Page.GetByLabelOptions().setExact(true)).count(), "no password is asked for")
    assertEquals(0, page.getByLabel(Texts.CODE, Page.GetByLabelOptions().setExact(true)).count(), "no code is asked for")
}

/**
 * The Given of the returning-account cases: the provider account accepted the notice and logged [exercise] 3 × 5 at [weightKg].
 * The visitor signs in with the provider from the login screen, accepts the notice when the step is shown, logs the workout and
 * logs out, so the client is left with nobody logged in.
 */
fun Visitor.prepareReturningAccount(account: ProviderAccount, exercise: String, weightKg: String) {
    seeLoginScreen()
    signInWithProvider(account)
    acceptNoticeStepIfShownAndSeeSignedIn()
    logWorkoutSets(exercise, sets = 3, reps = 5, weightKg = weightKg)
    signOut()
    seeLoginScreen()
}

/** Opens today's day on the calendar and checks that [exercise] is shown with its 3 sets of [reps] at [weightKg]. */
fun Visitor.seeTodaysWorkout(exercise: String, reps: Int, weightKg: Double) {
    click(Texts.CALENDAR)
    dayCellOf(today()).first().clickByMouse()
    choose(exercise)
    repeat(3) { index ->
        seeFieldNumber(WorkoutTexts.reps(exercise, index + 1), reps.toDouble())
        seeFieldNumber(WorkoutTexts.weight(exercise, index + 1), weightKg)
    }
}

/** Waits until the field [label] holds the number [expected] ("60" and "60.0" are the same). */
private fun Visitor.seeFieldNumber(label: String, expected: Double) {
    val field = field(label)
    field.waitFor()
    waitUntil("the field \"$label\" holds $expected") { field.inputValue().trim().toDoubleOrNull() == expected }
}

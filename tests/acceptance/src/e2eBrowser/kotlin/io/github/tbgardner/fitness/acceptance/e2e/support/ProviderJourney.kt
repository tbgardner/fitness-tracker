package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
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
object ProviderTexts {
    const val CONTINUE_WITH_GOOGLE = "Continue with Google"
    const val ONE_MORE_STEP = "One more step"
    const val ACCEPT_NOTICE = "I accept the privacy notice"
    const val CONTINUE = "Continue"

    fun continueWith(provider: StandInProvider) = "Continue with ${provider.label}"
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

/** A fresh visitor is on the login screen; "Sign up" opens the sign-up screen, where the two provider buttons are. */
fun Visitor.openSignUpScreen() {
    seeLoginScreen()
    click(Texts.SIGN_UP)
    seeOffer(ProviderTexts.CONTINUE_WITH_GOOGLE)
}

/** Chooses the provider's button on the screen the visitor is on, and finishes the stand-in's page with [account]. */
fun Visitor.signInWithProvider(account: ProviderAccount, accessCode: String) {
    val provider = account.provider
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(ProviderTexts.continueWith(provider)).setExact(true)).clickByMouse()
    val providerPage = ProviderPage(page)
    providerPage.awaitShown(provider)
    screenshot("provider-page")
    providerPage.signIn(account.form(), accessCode)
}

/** The notice step is shown: its heading, the checkbox and "Continue". */
fun Visitor.seeNoticeStep() {
    see(ProviderTexts.ONE_MORE_STEP)
    page.getByText(ProviderTexts.ACCEPT_NOTICE, Page.GetByTextOptions().setExact(true)).first().waitFor()
    seeOffer(ProviderTexts.CONTINUE)
}

/** Nothing on the screen asks for a password or a code: no field with those labels is shown. */
fun Visitor.assertNoPasswordOrCodeAsked() {
    assertEquals(0, page.getByLabel(Texts.PASSWORD, Page.GetByLabelOptions().setExact(true)).count(), "no password is asked for")
    assertEquals(0, page.getByLabel(Texts.CODE, Page.GetByLabelOptions().setExact(true)).count(), "no code is asked for")
}

/** Checks the privacy-notice box and presses "Continue" on the notice step. */
fun Visitor.acceptNotice() {
    page.getByText(ProviderTexts.ACCEPT_NOTICE, Page.GetByTextOptions().setExact(true)).clickByMouse()
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(ProviderTexts.CONTINUE).setExact(true)).clickByMouse()
}

/** Logs [exercise] with [sets] sets of [reps] at [weightKg], dated now, and saves it; the user is on the signed-in screen. */
fun Visitor.logWorkoutOfSets(exercise: String, sets: Int, reps: Int, weightKg: String) {
    startNewWorkout()
    click(WorkoutTexts.ADD_EXERCISE)
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    choose(exercise)
    repeat(sets) { index ->
        addSet(exercise)
        fill(WorkoutTexts.reps(exercise, index + 1), reps.toString())
        fill(WorkoutTexts.weight(exercise, index + 1), weightKg)
    }
    saveWorkout()
}

/**
 * The Given of the returning-account cases: the provider account accepted the notice and logged [exercise] 3 × 5 at [weightKg].
 * The visitor signs in with the provider from the login screen, accepts the notice when the step is shown, logs the workout and
 * logs out, so the client is left with nobody logged in.
 */
fun Visitor.prepareReturningAccount(account: ProviderAccount, accessCode: String, exercise: String, weightKg: String) {
    seeLoginScreen()
    signInWithProvider(account, accessCode)
    val notice = page.getByText(ProviderTexts.ONE_MORE_STEP, Page.GetByTextOptions().setExact(true))
    val signedIn = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.PROFILE))
    notice.or(signedIn).first().waitFor()
    if (notice.count() > 0) acceptNotice()
    seeSignedIn()
    logWorkoutOfSets(exercise, sets = 3, reps = 5, weightKg = weightKg)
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

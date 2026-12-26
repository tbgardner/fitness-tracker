package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlin.test.assertEquals

/**
 * How the browser e2e tests of signing up and logging in with Apple and Google (TST-004 e2e level) move through the app. The texts
 * are those of ARCH-004 §3.2: "Continue with Apple", "Continue with Google", "One more step", "I accept the privacy notice",
 * "Continue". The provider's own page is the stand-in's ([ProviderPage]); the access code comes from the test secret through the
 * acceptance helper and is typed, never printed.
 */
object ProviderTexts {
    const val CONTINUE_WITH_APPLE = "Continue with Apple"
    const val CONTINUE_WITH_GOOGLE = "Continue with Google"
    const val ONE_MORE_STEP = "One more step"
    const val ACCEPT_NOTICE = "I accept the privacy notice"
    const val CONTINUE = "Continue"

    fun continueWith(provider: StandInProvider) = "Continue with ${provider.label}"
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
 * The Given of the returning-account cases: the provider account has accepted the notice and logged [exercise] 3 × 5 at [weightKg],
 * and nobody is logged in afterwards. The account's old workouts are removed first (TST-004 test_data). The visitor signs in with the
 * provider from the login screen, accepts the notice when the step is shown, logs the workout and logs out.
 */
fun Visitor.prepareReturningAccount(
    helperReset: () -> Unit,
    account: ProviderAccount,
    accessCode: String,
    exercise: String,
    weightKg: String,
) {
    helperReset()
    seeLoginScreen()
    signInWithProvider(account, accessCode)
    if (!showsSignedInScreenSoon()) {
        seeNoticeStep()
        acceptNotice()
    }
    seeSignedIn()
    logWorkoutOfSets(exercise, sets = 3, reps = 5, weightKg = weightKg)
    signOut()
    seeLoginScreen()
}

/** Whether the signed-in screen or the notice step comes after the provider's page: waits for either, and tells which. */
private fun Visitor.showsSignedInScreenSoon(): Boolean {
    val profile = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.PROFILE))
    val notice = page.getByText(ProviderTexts.ONE_MORE_STEP)
    profile.first().or(notice.first()).waitFor()
    return profile.count() > 0
}

package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.RequestOptions
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import org.junit.AssumptionViolatedException
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/*
 * How the browser e2e tests of social sign-in (PLAN-004/TASK-25, TST-004 e2e) drive the app: by the words of ARCH-004 §3.2, with the
 * dev build's `testProviders` on, so "Continue with Apple" and "Continue with Google" lead to the stand-in's page (ARCH-004 D-8).
 */
object ProviderTexts {
    fun continueWith(provider: StandInProvider) = "Continue with ${provider.label}"
    const val ONE_MORE_STEP = "One more step"
    const val ACCEPT_PRIVACY_NOTICE = "I accept the privacy notice"
    const val CONTINUE = "Continue"
    const val LOG_IN_WITH_YOUR_EMAIL = "Already have an account? Log in with your email"
    const val SHOULDERS_DOT = "Shoulders dot"
}

/** The environment variable with which the `dev-destructive` job lets the new-user cases run (as at the integration level). */
const val DEV_DESTRUCTIVE = "ACCEPTANCE_DEV_DESTRUCTIVE"

/**
 * Skips the test outside the `dev-destructive` job: a case that needs a new or re-created user bills a user of the stand-in each
 * run, and a post-deployment run may add none (ARCH-004 D-8, §11.2; TST-004 e2e). The job reads the count before it starts.
 */
fun requireDevDestructive() {
    if (System.getenv(DEV_DESTRUCTIVE) != "true") {
        throw AssumptionViolatedException("a new-user case runs only in the dev-destructive job ($DEV_DESTRUCTIVE=true)")
    }
}

/** Presses "Continue with <provider>" on the screen the visitor is on and waits for the stand-in's page. */
fun Visitor.chooseProvider(provider: StandInProvider): ProviderPage {
    click(ProviderTexts.continueWith(provider))
    return ProviderPage(page).also { it.awaitShown(provider) }
}

/** Chooses the account's provider, types its form on the stand-in's page and presses "Sign in" (the access code from the helper). */
fun Visitor.signInWithProvider(account: ProviderAccount) {
    val providerPage = chooseProvider(account.provider)
    screenshot("provider-page")
    providerPage.signIn(account.form(), runBlocking { AcceptanceHelper().testProviderAccessCode() })
}

/** The notice step is shown: its heading. */
fun Visitor.seeNoticeStep() {
    page.getByText(ProviderTexts.ONE_MORE_STEP, Page.GetByTextOptions().setExact(true)).first().waitFor()
}

/** True while the notice step's heading is on the screen. */
fun Visitor.noticeStepIsShown(): Boolean = page.getByText(ProviderTexts.ONE_MORE_STEP, Page.GetByTextOptions().setExact(true)).count() > 0

/** Ticks "I accept the privacy notice" and presses "Continue" on the notice step. */
fun Visitor.acceptNoticeStep() {
    seeNoticeStep()
    page.getByText(ProviderTexts.ACCEPT_PRIVACY_NOTICE).first().clickByMouse()
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(ProviderTexts.CONTINUE).setExact(true)).clickByMouse()
}

/** Chooses the link out of the notice step, a button or a link with its text. */
fun Visitor.chooseLogInWithYourEmail() {
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(ProviderTexts.LOG_IN_WITH_YOUR_EMAIL))
        .or(page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(ProviderTexts.LOG_IN_WITH_YOUR_EMAIL)))
        .first().clickByMouse()
}

/** After a sign-in: accepts the notice step when it comes (a new or reset account), and waits for the signed-in screen. */
fun Visitor.acceptNoticeStepIfShownAndSeeSignedIn() {
    val notice = page.getByText(ProviderTexts.ONE_MORE_STEP, Page.GetByTextOptions().setExact(true))
    val profile = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.PROFILE))
    notice.or(profile).first().waitFor()
    if (notice.count() > 0) acceptNoticeStep()
    seeSignedIn()
}

/** The sign-up form is shown: its privacy-notice checkbox, which only that screen has among the screens before sign-in. */
fun Visitor.seeSignUpScreen() {
    page.getByText(Texts.PRIVACY_NOTICE, Page.GetByTextOptions().setExact(false)).first().waitFor()
}

/** The login screen is shown, and not the sign-up form. */
fun Visitor.seeLoginScreenNotSignUp() {
    seeLoginScreen()
    assertEquals(0, page.getByText(Texts.PRIVACY_NOTICE, Page.GetByTextOptions().setExact(false)).count(), "the sign-up form is not shown")
}

/** Asserts with [identity] (the API address and token of the app's request) that the account has no workouts of [date] and no custom exercise. */
fun Visitor.strictlyNoWorkoutsOrCustomExercises(identity: Pair<String, String>, date: String) {
    val (base, token) = identity
    fun get(path: String) = page.request().get(base + path, RequestOptions.create().setHeader("Authorization", token))
    val workouts = get("/workouts?from=$date&to=$date")
    val exercises = get("/exercises")
    assertEquals(200, workouts.status(), "the new account's workouts can be read")
    assertEquals("[]", workouts.text().trim(), "the new account has no workouts")
    assertEquals(200, exercises.status(), "the new account's exercises can be read")
    assertTrue(!exercises.text().contains("\"custom\""), "the new account has no custom exercises")
}

/** A field of the user's profile (getProfile), read with [identity]. */
fun Visitor.profileField(identity: Pair<String, String>, field: String): String {
    val (base, token) = identity
    val response = page.request().get("$base/profile", RequestOptions.create().setHeader("Authorization", token))
    assertEquals(200, response.status(), "the profile can be read")
    val match = Regex("\"$field\"\\s*:\\s*\"([^\"]*)\"").find(response.text())
    return match?.groupValues?.get(1) ?: fail("the profile has no $field")
}

/** Logs one workout dated now with one exercise and [sets] sets of [reps] at [weightKg], and saves it. */
fun Visitor.logWorkoutSets(exercise: String, sets: Int, reps: Int, weightKg: String) {
    startNewWorkout()
    click(WorkoutTexts.ADD_EXERCISE)
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    choose(exercise)
    for (n in 1..sets) {
        addSet(exercise)
        fill(WorkoutTexts.reps(exercise, n), reps.toString())
        fill(WorkoutTexts.weight(exercise, n), weightKg)
    }
    saveWorkout()
}

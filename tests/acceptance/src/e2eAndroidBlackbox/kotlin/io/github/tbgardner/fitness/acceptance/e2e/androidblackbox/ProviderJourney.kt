package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import kotlin.test.assertFalse
import kotlin.test.fail

/**
 * How the Android e2e tests of signing up and logging in with Apple and Google (TST-004 e2e level) move through the app. The texts
 * are those of ARCH-004 §3.2; the calendar, PR and workout words are those the web row of the same cases uses. The provider's page
 * is the stand-in's, driven in the Custom Tab by [ProviderSheet]; the access code comes from the test secret through the
 * acceptance helper and is typed, never printed.
 */
object ProviderTexts {
    const val ONE_MORE_STEP = "One more step"
    const val ACCEPT_NOTICE = "I accept the privacy notice"
    const val CONTINUE = "Continue"
    const val SIGN_UP = "Sign up"
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val LOG_WORKOUT = "Log workout"
    const val ADD_EXERCISE = "Add exercise"
    const val SEARCH_EXERCISES = "Search exercises"
    const val SAVE_WORKOUT = "Save workout"
    const val CHEST_DOT = "Chest dot"
    const val LEGS_DOT = "Legs dot"
    const val SHOULDERS_DOT = "Shoulders dot"
    const val PASSWORD = "Password"
    const val CODE = "Code"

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

/** Given: a returning account has no workouts or custom exercises left from an earlier run (FLC-078, TST-004 test_data). */
fun resetReturningAccountData(helper: AcceptanceHelper, account: ProviderAccount) = runBlocking {
    helper.resetProviderUserData(account.provider, account.accountId())
    Unit
}

/**
 * Chooses the button of [provider] on the screen the app is on and waits for the stand-in's page. When Chrome does not give the test
 * the page's content ([ProviderSheet.awaitShown]), the page is left with Back and opened again, up to [OPEN_ATTEMPTS] times in all.
 */
fun BlackboxApp.openProviderSheet(provider: StandInProvider): ProviderSheet {
    val sheet = ProviderSheet()
    repeat(OPEN_ATTEMPTS) { attempt ->
        press(ProviderTexts.continueWith(provider))
        if (sheet.awaitShown(provider)) return sheet
        println("The content of the stand-in's page is missing in the accessibility tree (attempt ${attempt + 1} of $OPEN_ATTEMPTS)")
        sheet.leave()
    }
    fail("Chrome gave no content of the stand-in's page in $OPEN_ATTEMPTS attempts")
}

private const val OPEN_ATTEMPTS = 3

/** Chooses the provider's button on the screen the app is on, finishes the stand-in's page with [account] and waits for the app. */
fun BlackboxApp.signInWithProvider(account: ProviderAccount, accessCode: String) {
    val sheet = openProviderSheet(account.provider)
    sheet.signIn(account.form(), accessCode)
    sheet.awaitClosed()
}

/** The notice step is shown: its heading, the checkbox and "Continue". */
fun BlackboxApp.seeNoticeStep() {
    see(ProviderTexts.ONE_MORE_STEP)
    see(ProviderTexts.ACCEPT_NOTICE)
    see(ProviderTexts.CONTINUE)
}

/** Nothing on the screen asks for a password or a code: no field with those labels is shown. */
fun BlackboxApp.assertNoPasswordOrCodeAsked() {
    assertFalse(hasField(ProviderTexts.PASSWORD), "no password is asked for")
    assertFalse(hasField(ProviderTexts.CODE), "no code is asked for")
}

/** Checks the privacy-notice box and presses "Continue" on the notice step. */
fun BlackboxApp.acceptNotice() {
    tick(ProviderTexts.ACCEPT_NOTICE)
    press(ProviderTexts.CONTINUE)
}

/** Logs [exercise] with [sets] sets of [reps] at [weightKg], dated now, and saves it; the user is on the calendar. */
fun BlackboxApp.logWorkoutOfSets(exercise: String, sets: Int, reps: Int, weightKg: String) {
    press(ProviderTexts.LOG_WORKOUT)
    press(ProviderTexts.ADD_EXERCISE)
    type(ProviderTexts.SEARCH_EXERCISES, exercise)
    chooseResult(exercise)
    repeat(sets) { index ->
        pressInForm("Add set to $exercise")
        type("$exercise set ${index + 1} reps", reps.toString())
        type("$exercise set ${index + 1} weight (kg)", weightKg)
    }
    saveWorkout()
}

/** Today on the device's clock, as the calendar's day labels write it: yyyy-MM-dd. */
fun today(): String = java.time.LocalDate.now().toString()

/** Today's cell on the calendar has [dot] in its label: "Calendar day <date>, <Muscle group> dot, ..." (ARCH-001 §3.2). */
fun BlackboxApp.seeDotToday(dot: String) = seeButtonLabelled("Calendar day ${today()}", dot)

/**
 * The Given of the returning-account cases: the provider account accepted the notice and logged [exercise] 3 × 5 at [weightKg], and
 * the app is logged out afterwards. The visitor signs in with the provider from the login screen, accepts the notice when the step
 * is shown, logs the workout and logs out.
 */
fun BlackboxApp.prepareReturningAccount(account: ProviderAccount, accessCode: String, exercise: String, weightKg: String) {
    openFromLauncher()
    assertLoginScreenShown()
    signInWithProvider(account, accessCode)
    if (noticeStepOrSignedIn(ProviderTexts.ONE_MORE_STEP)) acceptNotice()
    assertLoggedIn()
    logWorkoutOfSets(exercise, sets = 3, reps = 5, weightKg = weightKg)
    signOut()
    assertLoginScreenShown()
}

/** Opens today's day on the calendar and checks that [exercise] is shown with its 3 sets of [reps] at [weightKg]. */
fun BlackboxApp.seeTodaysWorkout(exercise: String, reps: Int, weightKg: Double) {
    press(ProviderTexts.CALENDAR)
    pressLabelContaining("Calendar day ${today()}")
    press(exercise)
    repeat(3) { index ->
        // The first set is waited for where the screen opens; the later ones can be below the visible part (FLC-086).
        if (index > 0) scrollToField("$exercise set ${index + 1} reps")
        seeFieldNumber("$exercise set ${index + 1} reps", reps.toDouble())
        seeFieldNumber("$exercise set ${index + 1} weight (kg)", weightKg)
    }
}

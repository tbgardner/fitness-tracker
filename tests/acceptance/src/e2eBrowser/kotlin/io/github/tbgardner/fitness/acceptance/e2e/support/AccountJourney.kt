package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.RequestOptions
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import java.net.URI
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.fail

/*
 * How the browser e2e tests find things on the account-deletion screens. DES-001 §3.2 gives the screen name "Profile" and "Log out"
 * (Texts). The words of the deletion dialog are a PROPOSAL (PLAN-001/TASK-25 Q-TASK-25-1), in this one object. The ui level
 * (AccountScreens.kt) and the Android and iOS tests have their own copies of the same words; one answer is applied to all of them.
 */
object AccountTexts {
    const val DELETE_ACCOUNT = "Delete account" // on the Profile screen
    const val CONFIRM_EMAIL_FIELD = "Confirm your email" // in the dialog
    const val CONFIRM_DELETION = "Confirm deletion" // in the dialog
}

/** Logs one workout with a custom exercise that the user creates in the picker (shoulders main), one set, dated now, and saves it. */
fun Visitor.logWorkoutWithNewCustomExercise(name: String, reps: Int, weightKg: String) {
    click(WorkoutTexts.LOG_WORKOUT)
    click(WorkoutTexts.ADD_EXERCISE)
    createExercise(name, main = "shoulders", secondary = null)
    seePickerAfterSave()
    seeRowInPicker(name)
    choose(name)
    click(WorkoutTexts.addSet(name))
    fill(WorkoutTexts.reps(name, 1), reps.toString())
    fill(WorkoutTexts.weight(name, 1), weightKg)
    click(WorkoutTexts.SAVE_WORKOUT)
    see(Texts.CALENDAR)
}

/** From a signed-in screen: the Profile screen, "Delete account", the email typed in the dialog, and "Confirm deletion". */
fun Visitor.deleteAccount(confirmEmail: String) {
    click(Texts.PROFILE)
    click(AccountTexts.DELETE_ACCOUNT)
    fill(AccountTexts.CONFIRM_EMAIL_FIELD, confirmEmail)
    screenshot("deletion-confirmation")
    click(AccountTexts.CONFIRM_DELETION)
}

/** Not logged in: the login screen is shown ("Log in" shown) and "Log out" is absent. */
fun Visitor.assertNotLoggedIn() {
    seeLoginScreen()
    kotlin.test.assertEquals(0, page.getByText(Texts.LOG_OUT, Page.GetByTextOptions().setExact(true)).count(), "\"Log out\" is not shown")
}

/**
 * The means of retrieval of the signed-in user: the API address and the access token the app sent with its last API request
 * (SPEC-001/US-3.AC-1: "no longer retrievable by anyone"). Captured from the page's own requests, so it is the user's own identity.
 * The token is never printed.
 */
class UserIdentity(visitor: Visitor) {
    private val captured = AtomicReference<Pair<String, String>?>(null)

    init {
        visitor.page.onRequest { request ->
            val token = request.headers()["authorization"]
            // The dev API (execute-api) or the local stand-in, which serves the API from the web app's address (FLC-015)
            if (token != null && (request.url().contains("execute-api") || request.url().startsWith(DevStack.WEB_APP_URL))) {
                val uri = URI(request.url())
                captured.set("${uri.scheme}://${uri.authority}" to token)
            }
        }
    }

    /** Waits until the app has made an API request with a token. */
    fun await(visitor: Visitor): Pair<String, String> {
        repeat(30) {
            captured.get()?.let { return it }
            visitor.page.waitForTimeout(1_000.0)
        }
        fail("the app made no API request with a token")
    }
}

/**
 * Retrieves the user's workouts of [date] (a range within the contract's 62 days; both workouts are dated now) and exercises with
 * [identity], after the user's account was deleted. Deletion completes asynchronously (the contract's requestAccountDeletion), so this polls up to 90 seconds until the API answers 401 or 403, or
 * returns no workouts and no custom exercise.
 */
fun Visitor.assertNothingRetrievable(identity: Pair<String, String>, date: String) {
    val (base, token) = identity
    fun get(path: String) = page.request().get(base + path, RequestOptions.create().setHeader("Authorization", token))
    var last = "no answer"
    repeat(90) {
        val workouts = get("/workouts?from=$date&to=$date")
        val exercises = get("/exercises")
        val denied = workouts.status() in listOf(401, 403) && exercises.status() in listOf(401, 403)
        val gone = workouts.status() == 200 &&
            exercises.status() == 200 &&
            workouts.text().trim() == "[]" &&
            !exercises.text().contains("\"custom\"")
        if (denied || gone) return
        last = "workouts ${workouts.status()}, exercises ${exercises.status()}"
        page.waitForTimeout(1_000.0)
    }
    fail("the deleted user's workouts or custom exercise can still be retrieved ($last)")
}

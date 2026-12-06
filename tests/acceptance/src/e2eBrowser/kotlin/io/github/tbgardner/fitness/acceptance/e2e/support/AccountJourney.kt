package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts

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
    page.getByText(name, Page.GetByTextOptions().setExact(true)).first().click()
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

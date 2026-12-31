package io.github.tbgardner.fitness.acceptance.e2e.android

import org.junit.Rule
import org.junit.Test
import kotlin.test.assertFalse

/**
 * Smoke test of the workout steps that PLAN-010/TASK-8 adds to the Android e2e harness (no case id), on the screen of today: the
 * helpers that open a menu or a closed exercise first, go back with "Back" where it exists, and close a hint, each do their one
 * thing without the menu, the closed card, the icon or the hint, so the tests of today keep their way through the screen. They
 * assert no product behaviour of a case. The branches that need the new screen (the menu's "More", a card with the state
 * "Collapsed", the icon "Back", a hint) cannot be reached before it exists. The account is a fixed one: nothing is signed up.
 */
class WorkoutHarnessSmokeE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    @Test
    fun smoke_theAndroidHarnessRemovesAndDiscardsAndGoesBackOnTheScreenOfToday() {
        TestAccount.fixed("smoke@example.com", "Lift2026", "WorkoutHarnessSmokeE2eTest.smoke").use { account ->
            AndroidApp(rule).use { app ->
                app.open()
                app.assertLoginScreenShown()
                app.logIn(account.email, account.password)
                app.assertLoggedIn()
                val exercise = "Back Squat"
                app.startNewWorkout()
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
                app.chooseResult(exercise)
                app.press(WorkoutTexts.addSet(exercise))
                app.typeInto(WorkoutTexts.reps(exercise, 1), "5")

                assertFalse(app.closeHint(), "no hint is shown on the screen of today")
                app.openExercise(exercise) // an open exercise stays as it is
                app.see(WorkoutTexts.reps(exercise, 1))

                // "Discard workout" asks first; "Cancel" is the way back of today (the icon "Back" has no place yet)
                app.discardWorkout()
                app.see("Cancel")
                app.screenshot("workout-harness-smoke", "android-discard-asks")
                app.goBack()
                app.see(WorkoutTexts.reps(exercise, 1))

                app.removeExercise(exercise)
                app.seeNone(WorkoutTexts.reps(exercise, 1))
                app.screenshot("workout-harness-smoke", "android-exercise-removed")
            }
        }
    }
}

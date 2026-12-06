@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import kotlin.test.fail

/*
 * SPEC-001 names what the workout and exercise screens show (US-5, US-7) but not their buttons, fields or labels; what the Spec
 * does not give is a PROPOSAL (PLAN-001/TASK-21 Q-TASK-21-1): the same words as the ui level's ExerciseTexts.
 */
private object ExerciseTexts {
    const val NEW_WORKOUT = "New workout"
    const val ADD_EXERCISE = "Add exercise"
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME_FIELD = "Name"
    const val MAIN_GROUP_FIELD = "Main muscle group"
    const val SECONDARY_GROUP_FIELD = "Secondary muscle group"
    const val SAVE = "Save"

    fun previousOfSet(number: Int) = "Previous performance set $number"
}

/** Custom exercises and previous performance (SPEC-001/US-5.AC-1, US-7.AC-1), the full app on the emulator against dev (TST-001 levels: e2e). */
class ExerciseE2eTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private fun ComposeTestRule.waitForNode(matcher: SemanticsMatcher) {
        waitUntil("a node matching $matcher is shown", 10_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun chooseGroup(selector: String, group: String) {
        rule.onNode((hasText(selector) or hasContentDescription(selector)) and hasClickAction()).performClick()
        rule.onAllNodes(hasText(group.replaceFirstChar { it.uppercase() }) and hasClickAction()).onLast().performClick()
        rule.waitForIdle()
    }

    /** Signs up and verifies through the app: the user is then logged in. */
    private fun AndroidApp.signUpVerifiedAndLoggedIn(account: TestAccount) {
        open()
        signUp(account.email, account.password)
        enterCode(account.awaitNewestCode(null).code)
        assertLoggedIn()
    }

    @Test
    fun tc_5_1_1_thePreviousPerformanceOfSquatIsShownNextToTheSetsBeingEntered() {
        TestAccount("verified.user@example.com", "Lift2026").use { account ->
            AndroidApp(rule).use { app ->
                // Given squat logged on 1 March (100 × 5, 100 × 5) and on 8 March (105 × 5, 105 × 4)
                app.signUpVerifiedAndLoggedIn(account)
                // The Given needs two logged workouts. The acceptance helper has no way to log a workout through the API yet
                // (PLAN-001/TASK-14 Q-TASK-14-2, answered: a separate change adds it), so this step stops the test with "not
                // implemented". check_cases.py reports the case pending: its implementing task is TASK-45.
                fail(
                    "not implemented: logging squat on 1 March and 8 March for the Given needs the acceptance helper change " +
                        "that answers PLAN-001/TASK-14 Q-TASK-14-2",
                )

                @Suppress("UNREACHABLE_CODE")
                run {
                    // When the user adds squat to a new workout dated 10 March
                    app.press(ExerciseTexts.NEW_WORKOUT)
                    app.press(ExerciseTexts.ADD_EXERCISE)
                    app.press("Back Squat")

                    // Then the 8 March sets (set 1: 105 × 5, set 2: 105 × 4) and the date are shown next to the sets being entered
                    rule.waitForNode(hasText("8 March", substring = true))
                    rule.waitForNode(
                        hasContentDescription(ExerciseTexts.previousOfSet(1)) and hasText("105", substring = true),
                    )
                    rule.waitForNode(
                        hasContentDescription(ExerciseTexts.previousOfSet(2)) and hasText("105", substring = true),
                    )
                    app.screenshot("TC-5.1.1", "android")
                }
            }
        }
    }

    @Test
    fun tc_7_1_1_aCreatedCustomExerciseIsSavedAndAppearsInThePickerAtOnce() {
        TestAccount("verified.user@example.com", "Lift2026").use { account ->
            AndroidApp(rule).use { app ->
                // Given a logged-in user
                app.signUpVerifiedAndLoggedIn(account)

                // When they create Landmine Press with main shoulders and secondary chest
                app.press(ExerciseTexts.NEW_WORKOUT)
                app.press(ExerciseTexts.ADD_EXERCISE)
                app.press(ExerciseTexts.CREATE_EXERCISE)
                app.type(ExerciseTexts.NAME_FIELD, "Landmine Press")
                chooseGroup(ExerciseTexts.MAIN_GROUP_FIELD, "shoulders")
                chooseGroup(ExerciseTexts.SECONDARY_GROUP_FIELD, "chest")
                app.press(ExerciseTexts.SAVE)
                app.screenshot("TC-7.1.1", "android-created")

                // Then it is saved and appears in their exercise picker immediately
                rule.waitForNode(hasText("Landmine Press"))
                app.screenshot("TC-7.1.1", "android-in-picker")
            }
        }
    }
}

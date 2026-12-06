@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.HelperSet
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkoutExercise
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun labelledField(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/*
 * The words DES-001 §3.2 gives are WorkoutTexts (LogWorkoutE2eTest.kt). What §3.2 does not give is a PROPOSAL (PLAN-001/TASK-21
 * Q-TASK-21-1), here. The ui level (ExerciseScreens.kt), the browser tests (ExerciseJourney.kt) and the other platform's
 * ExerciseE2eTest.kt have their own copies of the same words; one answer is applied to all four.
 */
private object ExerciseTexts {
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME_FIELD = "Name"
    const val MAIN_GROUP_FIELD = "Main muscle group"
    const val SECONDARY_GROUP_FIELD = "Secondary muscle group"
    const val SAVE = "Save"
    const val DATE_TIME = "Date and time" // DES-001 §3.2

    /** The "Date and time" field takes "yyyy-MM-dd HH:mm" (Q-TASK-21-1 proposal). */
    const val DATE_EXAMPLE = "2026-03-10 18:00"

    fun previousOfSet(number: Int) = "Previous performance set $number"
}

/** The Given of TC-5.1.1 (FLC-004): squat logged on 1 March (100 × 5, 100 × 5) and on 8 March (105 × 5, 105 × 4), 2026. */
private suspend fun logSquatHistory(helper: AcceptanceHelper, email: String, password: String) {
    fun squat(date: String, vararg sets: Pair<Int, Double>) = HelperWorkout(
        dateTime = "${date}T10:00",
        offset = "+00:00",
        exercises = listOf(HelperWorkoutExercise("back-squat", sets.map { (reps, weight) -> HelperSet(reps, weight) })),
    )
    helper.logWorkout(email, password, squat("2026-03-01", 5 to 100.0, 5 to 100.0))
    helper.logWorkout(email, password, squat("2026-03-08", 5 to 105.0, 4 to 105.0))
}

/** Custom exercises and previous performance (SPEC-001/US-5.AC-1, US-7.AC-1), the full app on the emulator against dev (TST-001 levels: e2e). */
class ExerciseE2eTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private fun waitForNode(matcher: SemanticsMatcher) {
        rule.waitUntil("a node matching $matcher is shown", 10_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun chooseGroup(selector: String, group: String) {
        rule.onNode((hasText(selector) or hasContentDescription(selector)) and hasClickAction()).performClick()
        rule.onAllNodes(hasText(group.replaceFirstChar { it.uppercase() }) and hasClickAction()).onLast().performClick()
        rule.waitForIdle()
    }

    /** The text of the previous-performance cell of set [number] (empty when it shows none). */
    private fun previousCell(number: Int): String {
        val label = ExerciseTexts.previousOfSet(number)
        waitForNode(hasContentDescription(label))
        val node = rule.onAllNodes(hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes().single()
        val key = SemanticsProperties.Text
        return (if (key in node.config) node.config[key] else emptyList()).joinToString(" ") { it.text }.trim()
    }

    /** The picker is shown again after saving: its search field exists and the create form's Name field is gone. */
    private fun assertPickerShown() {
        // The form stays open while the save request runs (it shows the errors), so wait for it to close
        val nameField = labelledField(ExerciseTexts.NAME_FIELD)
        rule.waitUntil("the create form is closed", 10_000) { rule.onAllNodes(nameField).fetchSemanticsNodes().isEmpty() }
        waitForNode(labelledField(WorkoutTexts.SEARCH_EXERCISES))
    }

    /** Searches the picker for [name] and waits for its list row: a node with that text that is not a text field. */
    private fun assertRowInPicker(name: String) {
        val search = rule.onNode(labelledField(WorkoutTexts.SEARCH_EXERCISES))
        search.performTextClearance()
        search.performTextInput(name)
        waitForNode(hasText(name) and !hasSetTextAction())
    }

    private fun assertPreviousSets() {
        val set1 = previousCell(1)
        val set2 = previousCell(2)
        assertTrue(Regex("""\b5\s*×\s*105(\.0+)?\s*(kg)?\b""").containsMatchIn(set1), "set 1 shows 5 × 105, but shows \"$set1\"")
        assertTrue(Regex("""\b4\s*×\s*105(\.0+)?\s*(kg)?\b""").containsMatchIn(set2), "set 2 shows 4 × 105, but shows \"$set2\"")
        assertFalse(set1.contains("100") || set2.contains("100"), "the 1 March sets (100 × 5) are not shown")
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
                // Given squat logged on 1 March (100 × 5, 100 × 5) and on 8 March (105 × 5, 105 × 4), both of 2026
                app.signUpVerifiedAndLoggedIn(account)
                runBlocking { logSquatHistory(AcceptanceHelper(), account.email, account.password) }

                // When the user adds squat to a new workout dated 10 March
                app.press(WorkoutTexts.LOG_WORKOUT)
                app.typeInto(ExerciseTexts.DATE_TIME, ExerciseTexts.DATE_EXAMPLE)
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, "Back Squat")
                app.chooseResult("Back Squat")

                // Then the 8 March sets (set 1: 105 × 5, set 2: 105 × 4) and the date are shown next to the sets being entered
                app.see("8 March")
                assertPreviousSets()
                app.screenshot("TC-5.1.1", "android")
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
                app.press(WorkoutTexts.LOG_WORKOUT)
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.press(ExerciseTexts.CREATE_EXERCISE)
                app.type(ExerciseTexts.NAME_FIELD, "Landmine Press")
                chooseGroup(ExerciseTexts.MAIN_GROUP_FIELD, "shoulders")
                chooseGroup(ExerciseTexts.SECONDARY_GROUP_FIELD, "chest")
                app.press(ExerciseTexts.SAVE)
                app.screenshot("TC-7.1.1", "android-created")

                // Then it is saved and appears in their exercise picker immediately
                assertPickerShown()
                assertRowInPicker("Landmine Press")
                app.screenshot("TC-7.1.1", "android-in-picker")
            }
        }
    }
}

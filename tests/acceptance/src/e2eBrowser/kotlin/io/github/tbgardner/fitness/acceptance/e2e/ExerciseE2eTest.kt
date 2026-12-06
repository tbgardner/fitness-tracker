package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.createExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.openExercisePicker
import io.github.tbgardner.fitness.acceptance.e2e.support.previousCell
import io.github.tbgardner.fitness.acceptance.e2e.support.seePickerAfterSave
import io.github.tbgardner.fitness.acceptance.e2e.support.seeRowInPicker
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** Custom exercises and previous performance (SPEC-001/US-5.AC-1, US-7.AC-1), the full web app against dev (TST-001 levels: e2e). */
class ExerciseE2eTest {
    @Test
    fun `tc_5_1_1 the previous performance of squat is shown next to the sets being entered`() = e2eTest("TC-5.1.1") {
            accounts,
            newVisitor,
        ->
        // Given squat logged on 1 March (100 × 5, 100 × 5) and on 8 March (105 × 5, 105 × 4), both of 2026
        val email = accounts.email("verified.user@example.com")
        val visitor = newVisitor("TC-5.1.1")
        visitor.signUpAndVerify(accounts, email, "Lift2026")
        visitor.see(Texts.CALENDAR)
        // The Given needs two logged workouts. The acceptance helper has no way to log a workout through the API yet
        // (PLAN-001/TASK-14 Q-TASK-14-2, answered: a separate change adds it), so this step stops the test with "not implemented".
        // check_cases.py reports the case pending: its implementing task is TASK-45.
        fail(
            "not implemented: logging squat on 1 March and 8 March for the Given needs the acceptance helper change " +
                "that answers PLAN-001/TASK-14 Q-TASK-14-2",
        )

        @Suppress("UNREACHABLE_CODE")
        run {
            // When the user adds squat to a new workout dated 10 March
            visitor.click(WorkoutTexts.LOG_WORKOUT)
            visitor.fill(ExerciseTexts.DATE_TIME, ExerciseTexts.DATE_FORMAT_EXAMPLE)
            visitor.click(WorkoutTexts.ADD_EXERCISE)
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, "Back Squat")
            visitor.page.getByText("Back Squat", com.microsoft.playwright.Page.GetByTextOptions().setExact(true)).first().click()

            // Then the 8 March sets (set 1: 105 × 5, set 2: 105 × 4) and the date are shown next to the sets being entered
            visitor.see("8 March")
            val set1 = visitor.previousCell(1)
            val set2 = visitor.previousCell(2)
            assertTrue(Regex("""105(\.0+)?\s*(kg)?\s*×\s*5\b""").containsMatchIn(set1), "set 1 shows 105 × 5, but shows \"$set1\"")
            assertTrue(Regex("""105(\.0+)?\s*(kg)?\s*×\s*4\b""").containsMatchIn(set2), "set 2 shows 105 × 4, but shows \"$set2\"")
            assertFalse(set1.contains("100") || set2.contains("100"), "the 1 March sets (100 × 5) are not shown")
            visitor.screenshot("previous-performance")
        }
    }

    @Test
    fun `tc_7_1_1 a created custom exercise is saved and appears in the picker at once`() = e2eTest("TC-7.1.1") { accounts, newVisitor ->
        // Given a logged-in user
        val email = accounts.email("verified.user@example.com")
        val visitor = newVisitor("TC-7.1.1")
        visitor.signUpAndVerify(accounts, email, "Lift2026")
        visitor.see(Texts.CALENDAR)

        // When they create Landmine Press with main shoulders and secondary chest
        visitor.openExercisePicker()
        visitor.createExercise("Landmine Press", main = "shoulders", secondary = "chest")
        visitor.screenshot("created")

        // Then it is saved and appears in their exercise picker immediately
        visitor.seePickerAfterSave()
        visitor.seeRowInPicker("Landmine Press")
        visitor.screenshot("in-picker")
    }
}

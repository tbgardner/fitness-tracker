package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.clickByMouse
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import org.junit.Test

/** The labels of the log-workout screen: proposals until the screen task answers (PLAN-001/TASK-20 Q-TASK-20-1). */
object WorkoutTexts {
    const val LOG_WORKOUT = "Log workout"
    const val ADD_EXERCISE = "Add exercise"
    const val SEARCH_EXERCISES = "Search exercises"
    const val SAVE_WORKOUT = "Save workout"

    /** The calendar dot of a muscle group: its accessibility label (SPEC-001/US-8.AC-1, SPEC-001/NFR-7). */
    const val CHEST_DOT = "Chest dot"

    /** The calendar cell of a day, by its accessibility label; [isoDate] is yyyy-MM-dd (REV-TASK-20-r1 F-1, Q-TASK-20-1). */
    fun dayCell(isoDate: String) = "Calendar day $isoDate"

    fun addSet(exercise: String) = "Add set to $exercise"

    fun reps(exercise: String, set: Int) = "$exercise set $set reps"

    fun weight(exercise: String, set: Int) = "$exercise set $set weight (kg)"
}

/** Log a workout (SPEC-001/US-4.AC-1), the full web app against dev (TST-001 levels: e2e), on the browser's real clock. */
class LogWorkoutE2eTest {
    @Test
    fun `tc_4_1_1 a saved workout shows a chest dot on today in the calendar`() = e2eTest("TC-4.1.1") { accounts, newVisitor ->
        // Given a logged-in user, on the device's real clock
        val email = accounts.email("lifter@example.com")
        val visitor = newVisitor("TC-4.1.1")
        visitor.signUpAndVerify(accounts, email, "Lift2026")
        visitor.see(io.github.tbgardner.fitness.acceptance.e2e.support.Texts.LOG_OUT)

        // When they log Barbell Bench Press with sets 60 kg × 10, 65 kg × 8, 70 kg × 6 and save
        val exercise = "Barbell Bench Press"
        visitor.click(WorkoutTexts.LOG_WORKOUT)
        visitor.click(WorkoutTexts.ADD_EXERCISE)
        visitor.fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
        // clickByMouse() waits for the result row to appear
        visitor.page.getByText(exercise, Page.GetByTextOptions().setExact(true)).clickByMouse()
        listOf(10 to "60", 8 to "65", 6 to "70").forEachIndexed { index, (reps, weight) ->
            visitor.click(WorkoutTexts.addSet(exercise))
            visitor.fill(WorkoutTexts.reps(exercise, index + 1), reps.toString())
            visitor.fill(WorkoutTexts.weight(exercise, index + 1), weight)
        }
        visitor.screenshot("workout-entered")
        visitor.click(WorkoutTexts.SAVE_WORKOUT)

        // Then the workout is stored (the user logs out and in again, so the calendar can show only what the API holds)
        visitor.see(io.github.tbgardner.fitness.acceptance.e2e.support.Texts.CALENDAR)
        visitor.click(io.github.tbgardner.fitness.acceptance.e2e.support.Texts.LOG_OUT)
        visitor.seeLoginScreen()
        visitor.logIn(email, "Lift2026")
        // and today shows a chest dot on the calendar: the dot is inside today's day cell, today being the browser's date
        val today = visitor.page.evaluate("new Date().toLocaleDateString('sv-SE')") as String
        visitor.seeChestDotInside(today)
        visitor.screenshot("calendar-with-chest-dot")
    }
}

private fun Visitor.seeChestDotInside(isoDate: String) =
    page.getByLabel(WorkoutTexts.dayCell(isoDate), Page.GetByLabelOptions().setExact(true))
        .getByLabel(WorkoutTexts.CHEST_DOT, Locator.GetByLabelOptions().setExact(false)).first().waitFor()

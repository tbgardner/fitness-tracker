package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.WorkoutSet
import io.github.tbgardner.fitness.acceptance.e2e.support.assertMonthAndPanelSideBySide
import io.github.tbgardner.fitness.acceptance.e2e.support.assertMonthInsideWindow
import io.github.tbgardner.fitness.acceptance.e2e.support.assertWorkoutListedInPanel
import io.github.tbgardner.fitness.acceptance.e2e.support.dayCellOf
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logOutAndIn
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutOf
import io.github.tbgardner.fitness.acceptance.e2e.support.showMonthOf
import org.junit.Test

/**
 * Month and day side by side in a wide browser window (SPEC-002/US-6.AC-1), the full web app against dev (TST-002 e2e), in a
 * browser window of 1280 × 800 px. The workout is created on 2026-03-08, a date well in the past, because the clock is the real one
 * (TST-002 test_data).
 */
class WideCalendarE2eTest {
    @Test
    fun `tst_002_tc_6_1_1 at 1280 x 800 the whole month and the whole workout of 2026-03-08 are visible side by side`() =
        e2eTest("TC-6.1.1") { accounts, newVisitor ->
            // Given a logged-in user in a browser window of 1280 × 800 px, on Calendar
            val width = 1280
            val height = 800
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-6.1.1")
            visitor.setWindowSize(width, height)
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            // with a workout on 2026-03-08 of 5 exercises with 3 sets each
            val exercises = listOf("Barbell Bench Press", "Back Squat", "Barbell Row", "Deadlift", "Overhead Press")
            val sets = listOf(WorkoutSet(10, 60), WorkoutSet(8, 65), WorkoutSet(6, 70))
            visitor.logWorkoutOf(HistoryTexts.dateTime("2026-03-08", "08:00"), exercises, sets)
            // (logging out and in shows only what the API holds)
            visitor.logOutAndIn(email, "Lift2026")

            // When March 2026 is shown, with 2026-03-08 selected
            visitor.showMonthOf("2026-03-08")
            val march = (1..31).map { "2026-03-${it.toString().padStart(2, '0')}" }
            visitor.dayCellOf("2026-03-08").first().waitFor()
            visitor.click(WorkoutTexts.dayCell("2026-03-08"))
            visitor.screenshot("calendar-march-wide")

            // Then the whole month and the whole workout of 2026-03-08 are visible side by side without scrolling
            visitor.assertWorkoutListedInPanel(exercises, sets, width, height)
            visitor.assertMonthInsideWindow(march, width, height)
            visitor.assertMonthAndPanelSideBySide(march)
        }
}

package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.addSet
import io.github.tbgardner.fitness.acceptance.e2e.support.clickByMouse
import io.github.tbgardner.fitness.acceptance.e2e.support.deviceTimeZone
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logOutAndIn
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.previousCell
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.showMonthOf
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.e2e.support.useTimeZone
import io.github.tbgardner.fitness.acceptance.e2e.support.workoutOfSelectedDay
import org.junit.Test
import kotlin.test.assertTrue

/**
 * The calendar, the PR dashboard and editing (SPEC-001/US-8.AC-1, US-10.AC-2), the full web app against dev (TST-001 levels: e2e),
 * on the browser's real clock: dates that matter are well in the past (TST-001 test_data "Other data").
 */
class HistoryE2eTest {
    @Test
    fun `tc_8_1_3 a workout logged on 1 March at 23_30 local time has its dot on 1 March`() = e2eTest("TC-8.1.3") { accounts, newVisitor ->
        // Given device time zone UTC+2 and a logged-in user
        val email = accounts.fixedEmail("lifter@example.com")
        val visitor = newVisitor("TC-8.1.3")
        visitor.useTimeZone(deviceTimeZone)
        visitor.logInAsFixed(accounts, email, "Lift2026")
        visitor.seeSignedIn()

        // When a workout is logged on 1 March at 23:30 local time (a past March, since the clock is the real one)
        visitor.logWorkout("Barbell Bench Press", 10, "60", HistoryTexts.dateTime("2026-03-01", "23:30"))
        visitor.logOutAndIn(email, "Lift2026")

        // Then its dot appears on 1 March, not 2 March
        visitor.showMonthOf("2026-03-01")
        visitor.seeDotInside("2026-03-01", HistoryTexts.CHEST_DOT)
        visitor.seeNoDotInside("2026-03-02", HistoryTexts.CHEST_DOT)
        visitor.screenshot("calendar-march-with-dot-on-the-first")
    }

    @Test
    fun `tc_10_2_1 an edited workout with the squat PR shows the edited data on the calendar, PRs and previous performance`() =
        e2eTest("TC-10.2.1") { accounts, newVisitor ->
            // Given a saved workout that holds the squat PR: Back Squat 100 kg × 5, logged now
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-10.2.1")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            val squat = "Back Squat"
            visitor.logWorkout(squat, 5, "100", dateTime = null)
            val today = visitor.today()

            // When it is edited (8 reps, moved to 5 March 2026) and saved
            visitor.click(WorkoutTexts.dayCell(today))
            // The workout's group is what can be pressed, not the texts inside it
            visitor.workoutOfSelectedDay().clickByMouse()
            visitor.fill(WorkoutTexts.reps(squat, 1), "8")
            visitor.fill(ExerciseTexts.DATE_TIME, HistoryTexts.dateTime("2026-03-05", "10:00"))
            visitor.screenshot("workout-edited")
            visitor.saveWorkout()
            visitor.logOutAndIn(email, "Lift2026")

            // Then the calendar shows the edited data: no dot today, a legs dot on 5 March 2026
            visitor.seeNoDotInside(today, HistoryTexts.LEGS_DOT)
            visitor.showMonthOf("2026-03-05")
            visitor.seeDotInside("2026-03-05", HistoryTexts.LEGS_DOT)
            visitor.screenshot("calendar-with-edited-workout")
            // and the PR dashboard shows the squat PR of the edited set: 8 × 100, score 800
            visitor.click(Texts.PRS)
            visitor.page.getByText(HistoryTexts.setPattern(8, 100).toPattern()).first().waitFor()
            visitor.see("800")
            visitor.screenshot("pr-dashboard-with-edited-pr")
            // and previous performance shows the edited set
            visitor.click(Texts.CALENDAR)
            visitor.startNewWorkout()
            visitor.openExerciseSearch()
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, squat)
            visitor.choose(squat)
            visitor.addSet(squat)
            assertTrue(HistoryTexts.setPattern(8, 100).containsMatchIn(visitor.previousCell(1)), "previous performance shows 8 × 100")
            visitor.screenshot("previous-performance-with-edited-set")
        }
}

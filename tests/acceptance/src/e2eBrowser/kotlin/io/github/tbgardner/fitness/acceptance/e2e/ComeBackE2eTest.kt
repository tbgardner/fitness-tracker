package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.ComeBackTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.SetToLog
import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.addSet
import io.github.tbgardner.fitness.acceptance.e2e.support.continueWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.dayCellLabel
import io.github.tbgardner.fitness.acceptance.e2e.support.daysAgo
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.enterUnsavedWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.openPrsAndReturnToCalendar
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarMonth
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.seeSetsInOrder
import io.github.tbgardner.fitness.acceptance.e2e.support.seeStartButton
import io.github.tbgardner.fitness.acceptance.e2e.support.selectDay
import io.github.tbgardner.fitness.acceptance.e2e.support.startButton
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.e2e.support.waitUntil
import io.github.tbgardner.fitness.acceptance.e2e.support.waitUntilSaveEnded
import io.github.tbgardner.fitness.acceptance.e2e.support.workoutOfSelectedDay
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Coming back to an unsaved workout (CP-005/US-1.AC-1) and the end of a save (CP-005/US-3.AC-2), the full web app against dev
 * (TST-005 level: e2e), on the browser's real clock. The date of a case is moved to the same distance from the day of the run: the
 * day of the run (TST-005 test_data). Each test uses a fixed account, which has no data (FLC-046). No sign-up.
 */
class ComeBackE2eTest {
    private val password = "Lift2026"
    private val sets = listOf(SetToLog(5, "100"), SetToLog(5, "105"))

    private fun comeBackCase(example: String, leave: (Visitor, String) -> Unit) = e2eTest("TC-1.1.1") { accounts, newVisitor ->
        // Given a new workout dated 18:05 with Back Squat, 5 × 100 and 5 × 105, not saved
        val email = accounts.fixedEmail("lifter@example.com")
        val visitor = newVisitor("TC-1.1.1-$example")
        visitor.logInAsFixed(accounts, email, password)
        // The day before the run, so that the date is never in the future (TST-005 test_data)
        val dateTime = "${visitor.daysAgo(1)} 18:05"
        visitor.enterUnsavedWorkout("Back Squat", sets, dateTime)
        visitor.screenshot("workout-entered")

        // When the user leaves it in the way shown and returns to the calendar on the same device
        leave(visitor, email)
        visitor.seeCalendarMonth()

        // Then the button says "Continue workout"
        visitor.seeStartButton(ComeBackTexts.CONTINUE_WORKOUT)
        visitor.screenshot("continue-workout")
        // Choosing it opens the workout with the date and time, Back Squat and the sets 5 × 100 and 5 × 105
        visitor.continueWorkout()
        assertEquals(dateTime, visitor.field(ExerciseTexts.DATE_TIME).inputValue(), "the date and time")
        visitor.see("Back Squat")
        sets.forEachIndexed { index, set ->
            val n = index + 1
            assertEquals(set.reps.toString(), visitor.field(WorkoutTexts.reps("Back Squat", n)).inputValue(), "set $n reps")
            assertEquals(set.weight, visitor.field(WorkoutTexts.weight("Back Squat", n)).inputValue().removeSuffix(".0"), "set $n weight")
        }
        visitor.screenshot("workout-as-entered")
    }

    @Test
    fun `tst_005_tc_1_1_1 after PRs in the navigation the button says Continue workout and the workout is as entered`() =
        comeBackCase("prs") { visitor, _ -> visitor.openPrsAndReturnToCalendar() }

    @Test
    fun `tst_005_tc_1_1_1 after the tab is closed and opened again the button says Continue workout and the workout is as entered`() =
        comeBackCase("tab") { visitor, email -> visitor.closeTabAndLogInAgain(email, password) }

    @Test
    fun `tst_005_tc_3_2_1 when the server confirms the save the saving mark goes and the day shows the legs dot and 5 × 100`() =
        e2eTest("TC-3.2.1") { accounts, newVisitor ->
            // Given a workout of the day of the run with Back Squat, 5 × 100, that is being saved
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-3.2.1")
            visitor.logInAsFixed(accounts, email, password)
            val day = visitor.today()
            visitor.startNewWorkout()
            visitor.click(WorkoutTexts.ADD_EXERCISE)
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, "Back Squat")
            visitor.choose("Back Squat")
            visitor.addSet("Back Squat")
            visitor.fill(WorkoutTexts.reps("Back Squat", 1), "5")
            visitor.fill(WorkoutTexts.weight("Back Squat", 1), "100")
            visitor.click(WorkoutTexts.SAVE_WORKOUT)

            // When the server confirms it
            val sawSaving = visitor.waitUntilSaveEnded(day)
            // Evidence only, not asserted: a short-lived mark against dev would make the case flaky (TC-3.1.1 proves it appears)
            println("TC-3.2.1: the saving mark was ${if (sawSaving) "" else "not "}seen before the server confirmed")

            // Then the saving mark goes
            assertFalse(visitor.dayCellLabel(day).contains(ComeBackTexts.SAVING), "the day cell has no saving mark")
            assertEquals(0, visitor.page.getByText(ComeBackTexts.SAVING_WORKOUT).count(), "no \"${ComeBackTexts.SAVING_WORKOUT}\" is shown")
            // the day shows the dot for legs and the set 5 × 100
            visitor.seeDotInside(day, "Legs dot")
            visitor.selectDay(day)
            visitor.seeSetsInOrder(visitor.workoutOfSelectedDay(), listOf("5 × 100"))
            // and the button says "Log workout"
            visitor.waitUntil("the button \"Log workout\" is shown and enabled") {
                visitor.startButton(WorkoutTexts.LOG_WORKOUT).let { it.count() > 0 && it.last().isEnabled }
            }
            assertEquals(0, visitor.startButton(ComeBackTexts.CONTINUE_WORKOUT).count(), "no button says \"Continue workout\"")
            visitor.screenshot("saved-on-the-calendar")
        }
}

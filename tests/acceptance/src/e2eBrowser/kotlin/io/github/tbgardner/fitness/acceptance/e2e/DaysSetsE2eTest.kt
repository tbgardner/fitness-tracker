package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.SetToLog
import io.github.tbgardner.fitness.acceptance.e2e.support.clickByMouse
import io.github.tbgardner.fitness.acceptance.e2e.support.daysAgo
import io.github.tbgardner.fitness.acceptance.e2e.support.dropSetsOfSelectedDay
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logOutAndIn
import io.github.tbgardner.fitness.acceptance.e2e.support.logSets
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDropOn
import io.github.tbgardner.fitness.acceptance.e2e.support.seeSetsInOrder
import io.github.tbgardner.fitness.acceptance.e2e.support.selectDay
import io.github.tbgardner.fitness.acceptance.e2e.support.showMonthOf
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.e2e.support.workoutOfSelectedDay
import org.junit.Test
import kotlin.test.assertEquals

/**
 * A day's sets on the calendar and the drop set (CP-005/US-4.AC-3, US-5.AC-2, US-7.AC-1), the full web app against dev
 * (TST-005 level: e2e), on the browser's real clock. A date of a case is moved to the same distance from the day of the run, so
 * that none is in the future (TST-005 test_data). Each test uses its own fixed account, which has no data (FLC-046).
 */
class DaysSetsE2eTest {
    private val password = "Lift2026"

    @Test
    fun `tst_005_tc_4_3_1 a Pull-Up of 6 reps with added weight 10 is saved and shown as 6 × 10`() =
        e2eTest("TC-4.3.1") { accounts, newVisitor ->
            // Given a new workout with Pull-Up
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-4.3.1")
            visitor.logInAsFixed(accounts, email, password)

            // When the user enters 6 reps with added weight 10, and saves
            visitor.logSets("Pull-Up", listOf(SetToLog(6, "10")), bodyweight = true)
            visitor.screenshot("pull-up-saved")
            visitor.logOutAndIn(email, password)

            // Then the set is saved and shown as "6 × 10"
            visitor.selectDay(visitor.today())
            visitor.seeSetsInOrder(visitor.workoutOfSelectedDay(), listOf("6 × 10"))
            visitor.screenshot("pull-up-on-the-calendar")
        }

    private val dropSets = listOf(SetToLog(8, "60"), SetToLog(6, "40", drop = true), SetToLog(5, "30", drop = true))
    private val dropTexts = listOf("8 × 60", "6 × 40", "5 × 30")

    private fun dropSetCase(example: String, look: (io.github.tbgardner.fitness.acceptance.e2e.support.Visitor) -> Unit) =
        e2eTest("TC-5.2.1") { accounts, newVisitor ->
            // Given Lat Pulldown with 8 × 60 and its drops 6 × 40 and 5 × 30, saved
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-5.2.1-$example")
            visitor.logInAsFixed(accounts, email, password)
            visitor.logSets("Lat Pulldown", dropSets)
            visitor.logOutAndIn(email, password)

            // When the user looks at the workout in the place shown
            look(visitor)
        }

    @Test
    fun `tst_005_tc_5_2_1 the workout opened again shows one drop set of three, 8 × 60, 6 × 40, 5 × 30`() =
        dropSetCase("opened-again") { visitor ->
            visitor.selectDay(visitor.today())
            visitor.workoutOfSelectedDay().clickByMouse()
            val exercise = "Lat Pulldown"
            visitor.field(WorkoutTexts.reps(exercise, 3)).waitFor()
            // Then the three sets are shown together as a drop set, in the order 8 × 60, 6 × 40, 5 × 30
            visitor.seeDropOn(exercise, 2)
            visitor.seeDropOn(exercise, 3)
            listOf(8 to "60", 6 to "40", 5 to "30").forEachIndexed { index, (reps, weight) ->
                val n = index + 1
                val shownReps = visitor.field(WorkoutTexts.reps(exercise, n)).inputValue()
                val shownWeight = visitor.field(WorkoutTexts.weight(exercise, n)).inputValue().removeSuffix(".0")
                assertEquals(reps.toString(), shownReps, "set $n reps")
                assertEquals(weight, shownWeight, "set $n weight")
            }
            visitor.screenshot("drop-set-opened-again")
        }

    @Test
    fun `tst_005_tc_5_2_1 the selected day shows one drop set of three, 8 × 60, 6 × 40, 5 × 30`() = dropSetCase("calendar-day") { visitor ->
        visitor.selectDay(visitor.today())
        // Then the three sets are shown together as a drop set, in the order 8 × 60, 6 × 40, 5 × 30
        val drops = visitor.dropSetsOfSelectedDay()
        drops.first().waitFor()
        assertEquals(1, drops.count(), "one drop set")
        visitor.seeSetsInOrder(drops.first(), dropTexts)
        visitor.seeSetsInOrder(visitor.workoutOfSelectedDay(), dropTexts)
        visitor.screenshot("drop-set-on-the-calendar")
    }

    private fun daySetsCase(example: String, width: Int, height: Int) = e2eTest("TC-7.1.1") { accounts, newVisitor ->
        // Given a workout of 2026-12-22 18:30 with Back Squat, 5 × 100 and 5 × 105, on the web app at this width
        // (the date moved to 3 days before the day of the run, the same distance as in the case)
        val email = accounts.fixedEmail("lifter@example.com")
        val visitor = newVisitor("TC-7.1.1-$example")
        visitor.setWindowSize(width, height)
        visitor.logInAsFixed(accounts, email, password)
        val day = visitor.daysAgo(3)
        visitor.logSets("Back Squat", listOf(SetToLog(5, "100"), SetToLog(5, "105")), dateTime = "$day 18:30")
        visitor.logOutAndIn(email, password)

        // When the user selects the day
        visitor.showMonthOf(day)
        visitor.selectDay(day)

        // Then the workout is listed with 18:30, Back Squat and the sets 5 × 100 and 5 × 105 in this order
        val workout = visitor.workoutOfSelectedDay()
        assertEquals("Workout 18:30", workout.getAttribute("aria-label"), "the workout's time")
        workout.getByText("18:30").first().waitFor()
        workout.getByText("Back Squat", com.microsoft.playwright.Locator.GetByTextOptions().setExact(true)).first().waitFor()
        visitor.seeSetsInOrder(workout, listOf("5 × 100", "5 × 105"))
        visitor.screenshot("day-sets-$example")
        // and it can be opened
        workout.clickByMouse()
        visitor.field(WorkoutTexts.reps("Back Squat", 1)).waitFor()
        visitor.screenshot("day-workout-opened-$example")
    }

    @Test
    fun `tst_005_tc_7_1_1 on the web app 400 px wide the day lists the workout with 18_30, Back Squat and its sets`() =
        daySetsCase("web-400", 400, 800)

    @Test
    fun `tst_005_tc_7_1_1 on the web app 1280 px wide the day lists the workout with 18_30, Back Squat and its sets`() =
        daySetsCase("web-1280", 1280, 800)
}

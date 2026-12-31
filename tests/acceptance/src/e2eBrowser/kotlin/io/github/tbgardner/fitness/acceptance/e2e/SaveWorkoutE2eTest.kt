package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.clickByMouse
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logOutAndIn
import io.github.tbgardner.fitness.acceptance.e2e.support.nextSet
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.e2e.support.usePhoneWindow
import io.github.tbgardner.fitness.acceptance.e2e.support.workoutOfSelectedDay
import org.junit.Test
import kotlin.test.assertEquals

/**
 * Save from the top bar (CP-010/US-3.AC-1), the browser row of TC-3.1.2 (TST-010 level: e2e): the full web app against dev in a
 * window 400 px wide, on the browser's real clock. The Android row is in the Android module's SaveWorkoutE2eTest. The test uses a
 * fixed account with no data, and signs up no one (FLC-046).
 */
class SaveWorkoutE2eTest {
    @Test
    fun `tst_010_tc_3_1_2 a saved workout of Back Squat 5 × 100 and 5 × 105 opened again has both sets in this order, 400 px wide`() =
        e2eTest("TC-3.1.2") { accounts, newVisitor ->
            // Given the app on dev, with an account of its own data, in a window 400 px wide
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TC-3.1.2")
            visitor.usePhoneWindow()
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()

            // When the user logs Back Squat with 5 × 100 and 5 × 105, chooses "Save workout" and opens the workout again
            val day = visitor.today()
            val exercise = "Back Squat"
            val sets = listOf(5 to "100", 5 to "105")
            visitor.startNewWorkout()
            visitor.openExerciseSearch()
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
            visitor.choose(exercise)
            sets.forEachIndexed { index, (reps, weight) ->
                val n = index + 1
                visitor.nextSet(exercise, n)
                visitor.fill(WorkoutTexts.reps(exercise, n), reps.toString())
                visitor.fill(WorkoutTexts.weight(exercise, n), weight)
            }
            visitor.screenshot("workout-entered")
            visitor.saveWorkout()
            // The user logs out and in again, so that what is shown is what the API holds
            visitor.logOutAndIn(email, "Lift2026")
            visitor.click(WorkoutTexts.dayCell(day))
            visitor.workoutOfSelectedDay().clickByMouse()
            visitor.field(WorkoutTexts.reps(exercise, 2)).waitFor()

            // Then it has both sets, in this order
            sets.forEachIndexed { index, (reps, weight) ->
                val n = index + 1
                assertEquals(reps.toString(), visitor.fieldText(WorkoutTexts.reps(exercise, n)), "set $n reps")
                assertEquals(weight, visitor.fieldText(WorkoutTexts.weight(exercise, n)).removeSuffix(".0"), "set $n weight")
            }
            visitor.screenshot("workout-opened-again")
        }
}

package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals

/**
 * Save from the top bar (CP-010/US-3.AC-1), the Android row of TC-3.1.2 (TST-010 level: e2e): the full app on the Android emulator
 * against dev, on its real clock. The browser row is in the browser module's SaveWorkoutE2eTest. The test uses a fixed account
 * with no data, and signs up no one (FLC-046).
 */
class SaveWorkoutE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    // In the merged tree, as [AndroidApp.typeInto]: the label is a node inside the field, so only there the field has it.
    private fun fieldText(label: String): String = rule.onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))
        .fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    @Test
    fun tst_010_tc_3_1_2_aSavedWorkoutOfBackSquat5x100And5x105OpenedAgainHasBothSetsInThisOrderAndroid() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "SaveWorkoutE2eTest.tc_3_1_2").use { account ->
            AndroidApp(rule).use { app ->
                // Given the app on dev, with an account of its own data
                app.open()
                app.assertLoginScreenShown()
                app.logIn(account.email, account.password)
                app.assertLoggedIn()

                // When the user logs Back Squat with 5 × 100 and 5 × 105, chooses "Save workout" and opens the workout again
                val day = LocalDate.now()
                val exercise = "Back Squat"
                val sets = listOf(5 to "100", 5 to "105")
                app.startNewWorkout()
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
                app.chooseResult(exercise)
                sets.forEachIndexed { index, (reps, weight) ->
                    val n = index + 1
                    app.press(WorkoutTexts.addSet(exercise))
                    app.typeInto(WorkoutTexts.reps(exercise, n), reps.toString())
                    app.typeInto(WorkoutTexts.weight(exercise, n), weight)
                }
                app.screenshot("TC-3.1.2", "android-workout-entered")
                app.saveWorkout()
                // The user logs out and in again, so that what is shown is what the API holds
                app.signOut()
                app.assertLoginScreenShown()
                app.logIn(account.email, account.password)
                app.see(HistoryTexts.CALENDAR)
                app.selectDay(day.toString())
                app.openWorkoutOfSelectedDay()
                app.see(WorkoutTexts.reps(exercise, 2))

                // Then it has both sets, in this order
                sets.forEachIndexed { index, (reps, weight) ->
                    val n = index + 1
                    assertEquals(reps.toString(), fieldText(WorkoutTexts.reps(exercise, n)), "set $n reps")
                    assertEquals(weight, fieldText(WorkoutTexts.weight(exercise, n)).removeSuffix(".0"), "set $n weight")
                }
                app.screenshot("TC-3.1.2", "android-workout-opened-again")
            }
        }
    }
}

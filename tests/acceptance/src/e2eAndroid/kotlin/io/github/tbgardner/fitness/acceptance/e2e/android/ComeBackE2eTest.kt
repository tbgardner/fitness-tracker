package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Coming back to an unsaved workout (CP-005/US-1.AC-1) and the end of a save (CP-005/US-3.AC-2), the full app on the Android
 * emulator against dev (TST-005 level: e2e), on its real clock. The date of a case is moved to the same distance from the day of
 * the run: the day of the run (TST-005 test_data). Each test uses a fixed account, which has no data (FLC-046). No sign-up.
 */
class ComeBackE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    private fun startButton(name: String) = hasText(name) and hasClickAction()

    private fun logIn(app: AndroidApp, account: TestAccount) {
        app.open()
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.assertLoggedIn()
    }

    // In the merged tree, as [AndroidApp.typeInto]: the label is a node inside the field, so only there the field has it.
    private fun fieldText(label: String): String = rule.onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))
        .fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun comeBackCase(example: String, leave: (AndroidApp) -> Unit) {
        TestAccount.fixed("lifter@example.com", "Lift2026", "ComeBackE2eTest.tc_1_1_1_$example").use { account ->
            AndroidApp(rule).use { app ->
                // Given a new workout dated 18:05 with Back Squat, 5 × 100 and 5 × 105, not saved
                logIn(app, account)
                // The day before the run, so that the date is never in the future (TST-005 test_data)
                val dateTime = "${LocalDate.now().minusDays(1)} 18:05"
                app.startNewWorkout()
                app.typeInto(HistoryTexts.DATE_TIME, dateTime)
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, "Back Squat")
                app.chooseResult("Back Squat")
                listOf(5 to "100", 5 to "105").forEachIndexed { index, (reps, weight) ->
                    val n = index + 1
                    app.press(WorkoutTexts.addSet("Back Squat"))
                    app.typeInto(WorkoutTexts.reps("Back Squat", n), reps.toString())
                    app.typeInto(WorkoutTexts.weight("Back Squat", n), weight)
                }
                app.screenshot("TC-1.1.1", "android-workout-entered-$example")

                // When the user leaves it in the way shown and returns to the calendar on the same device
                leave(app)
                app.seeCalendarMonth()

                // Then the button says "Continue workout"
                rule.waitUntil("the button \"Continue workout\" is shown", 10_000) {
                    rule.onAllNodes(startButton(CONTINUE_WORKOUT)).fetchSemanticsNodes().isNotEmpty()
                }
                assertTrue(
                    rule.onAllNodes(startButton(WorkoutTexts.LOG_WORKOUT)).fetchSemanticsNodes().isEmpty(),
                    "no button says \"${WorkoutTexts.LOG_WORKOUT}\"",
                )
                app.screenshot("TC-1.1.1", "android-continue-workout-$example")
                // Choosing it opens the workout with the date and time, Back Squat and the sets 5 × 100 and 5 × 105
                rule.scrollToAndClickLast(startButton(CONTINUE_WORKOUT))
                app.see(WorkoutTexts.reps("Back Squat", 1))
                assertEquals(dateTime, fieldText(HistoryTexts.DATE_TIME), "the date and time")
                app.see("Back Squat")
                listOf(5 to "100", 5 to "105").forEachIndexed { index, (reps, weight) ->
                    val n = index + 1
                    assertEquals(reps.toString(), fieldText(WorkoutTexts.reps("Back Squat", n)), "set $n reps")
                    assertEquals(weight, fieldText(WorkoutTexts.weight("Back Squat", n)).removeSuffix(".0"), "set $n weight")
                }
                app.screenshot("TC-1.1.1", "android-workout-as-entered-$example")
            }
        }
    }

    @Test
    fun tst_005_tc_1_1_1_afterPRsInTheNavigationTheButtonSaysContinueWorkoutAndTheWorkoutIsAsEntered() = comeBackCase("prs") { app ->
        // The open workout has no navigation (CP-010/US-1): the user goes back first, and the workout stays as a draft (FLC-231).
        app.goBack()
        app.press(HistoryTexts.PRS)
        app.press(HistoryTexts.CALENDAR)
    }

    // The row "closes the mobile app and opens it again" really ends the app's process, so it is in e2eAndroidBlackbox
    // (ComeBackBlackboxE2eTest): a test of this module runs in the app's own process and cannot end it (REV-TASK-28-r1 F-1).

    @Test
    fun tst_005_tc_3_2_1_whenTheServerConfirmsTheSaveTheSavingMarkGoesAndTheDayShowsTheLegsDotAnd5x100() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "ComeBackE2eTest.tc_3_2_1").use { account ->
            AndroidApp(rule).use { app ->
                // Given a workout of the day of the run with Back Squat, 5 × 100, that is being saved
                logIn(app, account)
                val day = LocalDate.now().toString()
                app.startNewWorkout()
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, "Back Squat")
                app.chooseResult("Back Squat")
                app.press(WorkoutTexts.addSet("Back Squat"))
                app.typeInto(WorkoutTexts.reps("Back Squat", 1), "5")
                app.typeInto(WorkoutTexts.weight("Back Squat", 1), "100")
                app.pressSaveWithoutWaiting()

                // When the server confirms it
                var sawSaving = false
                rule.waitUntil("the day cell of $day has no saving mark", 20_000) {
                    rule.onAllNodes(dayCellMatcher(day), useUnmergedTree = false).fetchSemanticsNodes().any { node ->
                        val label = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
                        if (label.contains(", Saving")) sawSaving = true
                        label.isNotEmpty() && !label.contains(", Saving") && !label.contains(", Not saved")
                    }
                }

                // Evidence only, not asserted: a short-lived mark against dev would make the case flaky (TC-3.1.1 proves it appears)
                println("TC-3.2.1: the saving mark was ${if (sawSaving) "" else "not "}seen before the server confirmed")
                // Then the saving mark goes. The day cell has no mark before the save starts either, so this waits too (FLC-163).
                rule.waitUntil("no \"Saving workout…\" is shown", 20_000) {
                    rule.onAllNodes(hasText("Saving workout…") or hasContentDescription("Saving workout…")).fetchSemanticsNodes().isEmpty()
                }
                // the day shows the dot for legs and the set 5 × 100
                app.seeInsideDay(day, "Legs dot")
                app.selectDay(day)
                app.seeSetOfSelectedDay("5 × 100")
                // and the button says "Log workout"
                rule.waitUntil("the button \"Log workout\" is shown and enabled", 10_000) {
                    rule.onAllNodes(startButton(WorkoutTexts.LOG_WORKOUT) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                assertTrue(
                    rule.onAllNodes(startButton(CONTINUE_WORKOUT)).fetchSemanticsNodes().isEmpty(),
                    "no button says \"Continue workout\"",
                )
                app.screenshot("TC-3.2.1", "android-saved-on-the-calendar")
            }
        }
    }

    private companion object {
        const val CONTINUE_WORKOUT = "Continue workout"
    }
}

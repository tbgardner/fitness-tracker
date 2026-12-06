@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The words of the calendar, the PR dashboard and the edit screen that DES-001 §3.2 and the Spec do not give: proposals
 * (PLAN-001/TASK-23 Q-TASK-23-1). The ui level and the other e2e levels have their own copies; one answer is applied to all of them.
 */
object HistoryTexts {
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val PREVIOUS_MONTH = "Previous month"
    const val LEGS_DOT = "Legs dot"
    const val DATE_TIME = "Date and time" // DES-001 §3.2

    /** The "Date and time" field takes "yyyy-MM-dd HH:mm" (PLAN-001/TASK-21 Q-TASK-21-1 proposal). */
    fun dateTime(isoDate: String, time: String) = "$isoDate $time"

    fun previousOfSet(number: Int) = "Previous performance set $number"

    fun setPattern(reps: Int, weightKg: Int) = Regex("""\b$reps\s*×\s*$weightKg(\.0+)?\b""")
}

private fun ComposeUiTest.tap(label: String) {
    val control = (hasText(label) or hasContentDescription(label)) and hasClickAction()
    waitUntil("the control \"$label\" is shown", 10_000) { onAllNodes(control).fetchSemanticsNodes().isNotEmpty() }
    onNode(control).performClick()
    waitForIdle()
}

private fun ComposeUiTest.dotsInside(isoDate: String, dot: String) = onAllNodes(
    hasContentDescription(WorkoutTexts.dayCell(isoDate)) and
        androidx.compose.ui.test.hasAnyDescendant(hasText(dot) or hasContentDescription(dot)),
    useUnmergedTree = true,
).fetchSemanticsNodes().size

private fun textMatching(regex: Regex) = SemanticsMatcher("shows text matching $regex") { node ->
    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { regex.containsMatchIn(it.text) }
}

/**
 * Editing a workout (SPEC-001/US-10.AC-2), the full app on the iOS simulator against dev (TST-001 levels: e2e, nightly), on its real
 * clock. TC-8.1.3 (device time zone UTC+2) has no iOS test: a simulator's time zone is the host's and a test can't set it.
 */
class HistoryE2eTest {
    private fun ComposeUiTest.logWorkout(app: IosApp, exercise: String, reps: Int, weightKg: String) {
        app.press(WorkoutTexts.LOG_WORKOUT)
        app.press(WorkoutTexts.ADD_EXERCISE)
        app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
        app.chooseResult(exercise)
        app.press(WorkoutTexts.addSet(exercise))
        app.typeInto(WorkoutTexts.reps(exercise, 1), reps.toString())
        app.typeInto(WorkoutTexts.weight(exercise, 1), weightKg)
        app.press(WorkoutTexts.SAVE_WORKOUT)
        app.see(HistoryTexts.CALENDAR)
    }

    @Test
    fun tc_10_2_1_anEditedWorkoutWithTheSquatPrShowsTheEditedDataOnTheCalendarPrsAndPreviousPerformance() = runComposeUiTest {
        withAccount("lifter@example.com", "Lift2026") { account ->
            // Given a saved workout that holds the squat PR: Back Squat 100 kg × 5, logged now
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            app.enterCode(account.awaitNewestCode(null).code)
            app.assertLoggedIn()
            val squat = "Back Squat"
            logWorkout(app, squat, 5, "100")
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())

            // When it is edited (8 reps, moved to 5 March 2026) and saved
            tap(WorkoutTexts.dayCell(today.toString()))
            tap(squat)
            app.typeInto(WorkoutTexts.reps(squat, 1), "8")
            app.typeInto(HistoryTexts.DATE_TIME, HistoryTexts.dateTime("2026-03-05", "10:00"))
            app.screenshot("TC-10.2.1", "ios-workout-edited")
            app.press(WorkoutTexts.SAVE_WORKOUT)
            app.see(HistoryTexts.CALENDAR)
            app.press("Log out")
            app.assertLoginScreenShown()
            app.logIn(account.email, account.password)
            app.see(HistoryTexts.CALENDAR)

            // Then the calendar shows the edited data: no dot today, a legs dot on 5 March 2026
            app.see(WorkoutTexts.dayCell(today.toString()))
            assertEquals(0, dotsInside(today.toString(), HistoryTexts.LEGS_DOT), "today shows no legs dot")
            val months = (today.year - 2026) * 12 + (today.monthNumber - 3)
            repeat(months) { tap(HistoryTexts.PREVIOUS_MONTH) }
            app.seeInside(WorkoutTexts.dayCell("2026-03-05"), HistoryTexts.LEGS_DOT)
            app.screenshot("TC-10.2.1", "ios-calendar-with-edited-workout")
            // and the PR dashboard shows the squat PR of the edited set: 8 × 100, score 800
            tap(HistoryTexts.PRS)
            val pr = textMatching(HistoryTexts.setPattern(8, 100))
            waitUntil("the squat PR shows 8 × 100", 10_000) { onAllNodes(pr, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            app.see("800")
            app.screenshot("TC-10.2.1", "ios-pr-dashboard-with-edited-pr")
            // and previous performance shows the edited set
            tap(HistoryTexts.CALENDAR)
            app.press(WorkoutTexts.LOG_WORKOUT)
            app.press(WorkoutTexts.ADD_EXERCISE)
            app.typeInto(WorkoutTexts.SEARCH_EXERCISES, squat)
            app.chooseResult(squat)
            app.press(WorkoutTexts.addSet(squat))
            val cell = hasContentDescription(HistoryTexts.previousOfSet(1))
            waitUntil("the previous-performance cell shows 8 × 100", 10_000) {
                onAllNodes(
                    cell and textMatching(HistoryTexts.setPattern(8, 100)),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes().isNotEmpty()
            }
            app.screenshot("TC-10.2.1", "ios-previous-performance-with-edited-set")
        }
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.TimeZone
import kotlin.test.assertEquals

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

/**
 * The calendar, the PR dashboard and editing (SPEC-001/US-8.AC-1, US-10.AC-2), the full app on the Android emulator against dev
 * (TST-001 levels: e2e).
 */
class HistoryE2eTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private fun tap(label: String) {
        val control = (hasText(label) or hasContentDescription(label)) and hasClickAction()
        rule.waitUntil("the control \"$label\" is shown", 10_000) { rule.onAllNodes(control).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(control).performClick()
        rule.waitForIdle()
    }

    /** Logs one workout with one exercise and one set, dated [dateTime] or now when null, and saves it. */
    private fun logWorkout(app: AndroidApp, exercise: String, reps: Int, weightKg: String, dateTime: String?) {
        app.press(WorkoutTexts.LOG_WORKOUT)
        if (dateTime != null) app.typeInto(HistoryTexts.DATE_TIME, dateTime)
        app.press(WorkoutTexts.ADD_EXERCISE)
        app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
        app.chooseResult(exercise)
        app.press(WorkoutTexts.addSet(exercise))
        app.typeInto(WorkoutTexts.reps(exercise, 1), reps.toString())
        app.typeInto(WorkoutTexts.weight(exercise, 1), weightKg)
        app.saveWorkout()
    }

    /** Logs out and in again, so that what follows shows only what the API holds. */
    private fun logOutAndIn(app: AndroidApp, account: TestAccount) {
        app.press(ScreenText.LOG_OUT)
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.see(HistoryTexts.CALENDAR)
    }

    /** Shows the month of [isoDate] on the calendar, which opens on the current month. */
    private fun showMonthOf(isoDate: String) {
        val target = LocalDate.parse(isoDate)
        val now = LocalDate.now()
        repeat((now.year - target.year) * 12 + (now.monthValue - target.monthValue)) { tap(HistoryTexts.PREVIOUS_MONTH) }
    }

    private fun dotsInside(isoDate: String, dot: String) = rule.onAllNodes(
        hasContentDescription(WorkoutTexts.dayCell(isoDate)) and hasAnyDescendant(hasText(dot) or hasContentDescription(dot)),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().size

    private fun waitForNode(what: String, matcher: SemanticsMatcher) {
        rule.waitUntil(what, 10_000) { rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun textMatching(regex: Regex) = SemanticsMatcher("shows text matching $regex") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { regex.containsMatchIn(it.text) }
    }

    @Test
    fun tc_8_1_3_aWorkoutLoggedOn1MarchAt2330LocalTimeHasItsDotOn1March() {
        val deviceZone = TimeZone.getDefault()
        TestAccount("lifter@example.com", "Lift2026").use { account ->
            AndroidApp(rule).use { app ->
                try {
                    // Given device time zone UTC+2 ("Etc/GMT-2": the sign of the Etc zones is reversed) and a logged-in user
                    TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT-2"))
                    app.open()
                    app.signUp(account.email, account.password)
                    app.enterCode(account.awaitNewestCode(null).code)
                    app.assertLoggedIn()

                    // When a workout is logged on 1 March at 23:30 local time (a past March, since the clock is the real one)
                    logWorkout(app, "Barbell Bench Press", 10, "60", HistoryTexts.dateTime("2026-03-01", "23:30"))
                    logOutAndIn(app, account)

                    // Then its dot appears on 1 March, not 2 March
                    showMonthOf("2026-03-01")
                    app.seeInside(WorkoutTexts.dayCell("2026-03-01"), WorkoutTexts.CHEST_DOT)
                    app.see(WorkoutTexts.dayCell("2026-03-02"))
                    assertEquals(0, dotsInside("2026-03-02", WorkoutTexts.CHEST_DOT), "2026-03-02 shows no chest dot")
                    app.screenshot("TC-8.1.3", "android-calendar-march-with-dot-on-the-first")
                } finally {
                    TimeZone.setDefault(deviceZone)
                }
            }
        }
    }

    @Test
    fun tc_10_2_1_anEditedWorkoutWithTheSquatPrShowsTheEditedDataOnTheCalendarPrsAndPreviousPerformance() {
        TestAccount("lifter@example.com", "Lift2026").use { account ->
            AndroidApp(rule).use { app ->
                // Given a saved workout that holds the squat PR: Back Squat 100 kg × 5, logged now
                app.open()
                app.signUp(account.email, account.password)
                app.enterCode(account.awaitNewestCode(null).code)
                app.assertLoggedIn()
                val squat = "Back Squat"
                logWorkout(app, squat, 5, "100", dateTime = null)
                val today = LocalDate.now().toString()

                // When it is edited (8 reps, moved to 5 March 2026) and saved
                // A screenshot after each tap shows where it led, for the case that the edit screen does not open (FLC-021)
                tap(WorkoutTexts.dayCell(today))
                app.screenshot("TC-10.2.1", "android-day-opened")
                tap(squat)
                app.screenshot("TC-10.2.1", "android-workout-tapped")
                val repsLabel = WorkoutTexts.reps(squat, 1)
                val repsField = hasSetTextAction() and (hasText(repsLabel) or hasContentDescription(repsLabel))
                rule.waitUntil("the edit screen is open: the reps field is shown", 20_000) {
                    rule.onAllNodes(repsField).fetchSemanticsNodes().isNotEmpty()
                }
                app.screenshot("TC-10.2.1", "android-edit-screen")
                app.typeInto(WorkoutTexts.reps(squat, 1), "8")
                app.typeInto(HistoryTexts.DATE_TIME, HistoryTexts.dateTime("2026-03-05", "10:00"))
                app.screenshot("TC-10.2.1", "android-workout-edited")
                app.saveWorkout()
                logOutAndIn(app, account)

                // Then the calendar shows the edited data: no dot today, a legs dot on 5 March 2026
                app.see(WorkoutTexts.dayCell(today))
                assertEquals(0, dotsInside(today, HistoryTexts.LEGS_DOT), "today shows no legs dot")
                showMonthOf("2026-03-05")
                app.seeInside(WorkoutTexts.dayCell("2026-03-05"), HistoryTexts.LEGS_DOT)
                app.screenshot("TC-10.2.1", "android-calendar-with-edited-workout")
                // and the PR dashboard shows the squat PR of the edited set: 8 × 100, score 800
                tap(HistoryTexts.PRS)
                val pr = textMatching(HistoryTexts.setPattern(8, 100))
                waitForNode("the squat PR shows 8 × 100", pr)
                app.see("800")
                app.screenshot("TC-10.2.1", "android-pr-dashboard-with-edited-pr")
                // and previous performance shows the edited set
                tap(HistoryTexts.CALENDAR)
                app.press(WorkoutTexts.LOG_WORKOUT)
                app.press(WorkoutTexts.ADD_EXERCISE)
                app.typeInto(WorkoutTexts.SEARCH_EXERCISES, squat)
                app.chooseResult(squat)
                app.press(WorkoutTexts.addSet(squat))
                val cell = hasContentDescription(HistoryTexts.previousOfSet(1))
                waitForNode("the previous-performance cell shows 8 × 100", cell and textMatching(HistoryTexts.setPattern(8, 100)))
                app.screenshot("TC-10.2.1", "android-previous-performance-with-edited-set")
            }
        }
    }
}

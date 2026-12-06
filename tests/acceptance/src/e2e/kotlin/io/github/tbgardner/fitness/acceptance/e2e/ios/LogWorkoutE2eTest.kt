@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The labels of the log-workout screen: proposals until the screen task answers (PLAN-001/TASK-20 Q-TASK-20-1). */
object WorkoutTexts {
    const val LOG_WORKOUT = "Log workout"
    const val ADD_EXERCISE = "Add exercise"
    const val SEARCH_EXERCISES = "Search exercises"
    const val SAVE_WORKOUT = "Save workout"
    const val CHEST_DOT = "Chest dot"

    /** The calendar cell of a day, by its accessibility label; [isoDate] is yyyy-MM-dd (REV-TASK-20-r1 F-1, Q-TASK-20-1). */
    fun dayCell(isoDate: String) = "Calendar day $isoDate"

    fun addSet(exercise: String) = "Add set to $exercise"

    fun reps(exercise: String, set: Int) = "$exercise set $set reps"

    fun weight(exercise: String, set: Int) = "$exercise set $set weight (kg)"
}

/** Log a workout (SPEC-001/US-4.AC-1), the full app on the iOS simulator against dev (TST-001 levels: e2e, nightly), on its real clock. */
class LogWorkoutE2eTest {
    @Test
    fun tc_4_1_1_aSavedWorkoutShowsAChestDotOnTodayInTheCalendar() = runComposeUiTest {
        withAccount("lifter@example.com", "Lift2026") { account ->
            // Given a logged-in user, on the device's real clock
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            app.enterCode(account.awaitNewestCode(null).code)
            app.assertLoggedIn()

            // When they log Barbell Bench Press with sets 60 kg × 10, 65 kg × 8, 70 kg × 6 and save
            val exercise = "Barbell Bench Press"
            app.press(WorkoutTexts.LOG_WORKOUT)
            app.press(WorkoutTexts.ADD_EXERCISE)
            app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
            app.chooseResult(exercise)
            listOf(10 to "60", 8 to "65", 6 to "70").forEachIndexed { index, (reps, weight) ->
                app.press(WorkoutTexts.addSet(exercise))
                app.typeInto(WorkoutTexts.reps(exercise, index + 1), reps.toString())
                app.typeInto(WorkoutTexts.weight(exercise, index + 1), weight)
            }
            app.screenshot("TC-4.1.1", "ios-workout-entered")
            app.press(WorkoutTexts.SAVE_WORKOUT)

            // Then the workout is stored (the user logs out and in again, so the calendar shows only what the API holds)
            app.see("Calendar")
            app.press("Log out")
            app.assertLoginScreenShown()
            app.logIn(account.email, account.password)
            // and today shows a chest dot on the calendar: inside today's day cell, today being the device's date
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
            app.seeInside(WorkoutTexts.dayCell(today), WorkoutTexts.CHEST_DOT)
            app.screenshot("TC-4.1.1", "ios-calendar-with-chest-dot")
        }
    }
}

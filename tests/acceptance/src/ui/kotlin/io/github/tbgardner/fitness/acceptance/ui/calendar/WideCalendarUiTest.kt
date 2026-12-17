@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.MARCH_2026_NOW
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ROW
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.dayPanelBounds
import io.github.tbgardner.fitness.acceptance.ui.support.dayPanelButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.dayPanelShows
import io.github.tbgardner.fitness.acceptance.ui.support.dayPanelTexts
import io.github.tbgardner.fitness.acceptance.ui.support.exercisesVisibleInPanel
import io.github.tbgardner.fitness.acceptance.ui.support.monthAndPanelSideBySide
import io.github.tbgardner.fitness.acceptance.ui.support.monthFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.numberedExercise
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutInDayPanel
import io.github.tbgardner.fitness.acceptance.ui.support.scrollDayPanelToEnd
import io.github.tbgardner.fitness.acceptance.ui.support.selectDay
import io.github.tbgardner.fitness.acceptance.ui.support.selectedDays
import io.github.tbgardner.fitness.acceptance.ui.support.startWideCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDayPanelText
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.acceptance.ui.support.workoutWithSets
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Month and day side by side in a wide browser window (SPEC-002/US-6), on the shared screens with the Cognito client and the API
 * faked (TST-002 ui). The window width and height are set in the test, with the web entry point's allowWide flag (D-4); the fixed
 * clock puts "today" in March 2026 for the cases of that month and on 2026-12-15 for TC-6.4.1. The words are DES-002 §3.2's:
 * the group "Day panel", "Log workout", the day cells' selected state. TC-6.1.1 is the e2e case (HistoryWideE2eTest).
 */
class WideCalendarUiTest {
    /** The 5 exercises of 3 sets each of TC-6.1.x (TC-6.1.1's workout). */
    private val fiveExercises = listOf(BENCH, SQUAT, ROW, numberedExercise(1), numberedExercise(2))

    @Test
    fun `tst_002_tc_6_1_2 at 1024 px the month and the day's workout are side by side`() = runComposeUiTest {
        // Given the same user and workout (2026-03-08, 5 exercises of 3 sets), in a browser window of 1024 × 800 px
        val api = FakeHistoryApi(workouts = mutableListOf(workoutWithSets(1, "2026-03-08", fiveExercises)))
        startWideCalendarApp(api, widthDp = WindowWidth.WIDE, heightDp = 800, now = MARCH_2026_NOW)

        // When March 2026 is shown with 2026-03-08 selected
        waitForMonth("March 2026", "2026-03")
        waitForDot("2026-03-08", MuscleGroup.CHEST)
        selectDay("2026-03-08", byAction = true)
        assertEquals(listOf("2026-03-08"), selectedDays(), "the selected day")
        fiveExercises.forEach { waitForDayPanelText(it.second) }

        // Then the month and the day's workout are side by side
        assertTrue(monthAndPanelSideBySide(), "the day cells and the group \"${NavigationTexts.DAY_PANEL}\" are side by side")
        fiveExercises.forEach { assertTrue(dayPanelShows(it.second), "the day panel lists ${it.second}") }
    }

    @Test
    fun `tst_002_tc_6_2_1 clicking 2026-03-10 lists its workout next to the month and the workout can be opened`() = runComposeUiTest {
        // Given the wide layout with March 2026 shown and workouts on 2026-03-08 (Barbell Bench Press) and 2026-03-10 (Back Squat)
        val api = FakeHistoryApi(
            workouts = mutableListOf(workoutOn(1, "2026-03-08", BENCH), workoutOn(2, "2026-03-10", SQUAT)),
        )
        startWideCalendarApp(api, widthDp = WindowWidth.WIDE, heightDp = 800, now = MARCH_2026_NOW)
        waitForMonth("March 2026", "2026-03")
        waitForDot("2026-03-08", MuscleGroup.CHEST)
        waitForDot("2026-03-10", MuscleGroup.LEGS)

        // When the user clicks 2026-03-10
        selectDay("2026-03-10")

        // Then the workout with Back Squat is listed next to the month, the 2026-03-08 workout is not
        waitForDayPanelText(FakeExercises.BACK_SQUAT)
        assertTrue(monthAndPanelSideBySide(), "the day panel is next to the month")
        assertFalse(dayPanelShows(FakeExercises.BENCH_PRESS), "the 2026-03-08 workout (${FakeExercises.BENCH_PRESS}) is not in the day panel")
        // and the workout can be opened to view or edit
        openWorkoutInDayPanel(FakeExercises.BACK_SQUAT)
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
    }

    @Test
    fun `tst_002_tc_6_3_1 in a window 400 px wide the phone layout is used`() = runComposeUiTest {
        // Given a logged-in user in a browser window 400 px wide, on Calendar
        startWideCalendarApp(FakeHistoryApi(), widthDp = WindowWidth.PHONE)

        // When the screen is shown
        waitForMonth("December 2026", "2026-12")

        // Then the phone layout is used: the month and the selected day's workout are not side by side
        assertFalse(monthAndPanelSideBySide(), "the month and the day panel are not side by side")
    }

    @Test
    fun `tst_002_tc_6_3_2 in a window 1023 px wide the phone layout is used`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1023 px wide, on Calendar
        startWideCalendarApp(FakeHistoryApi(), widthDp = WindowWidth.JUST_BELOW_WIDE)

        // When the screen is shown
        waitForMonth("December 2026", "2026-12")

        // Then the phone layout is used: the month and the selected day's workout are not side by side
        assertFalse(monthAndPanelSideBySide(), "the month and the day panel are not side by side")
    }

    @Test
    fun `tst_002_tc_6_4_1 a freshly opened Calendar shows the current month with today selected and its workout only`() =
        runComposeUiTest {
            // Given a logged-in user in the wide layout, today is 2026-12-15, with a workout on 2026-12-15 and one on 2026-12-10
            val api = FakeHistoryApi(
                workouts = mutableListOf(workoutOn(1, "2026-12-15", BENCH), workoutOn(2, "2026-12-10", SQUAT)),
            )

            // When they have just opened Calendar
            startWideCalendarApp(api, widthDp = WindowWidth.WIDE, heightDp = 800)
            waitForMonth("December 2026", "2026-12")
            waitForDot("2026-12-15", MuscleGroup.CHEST)
            waitForDot("2026-12-10", MuscleGroup.LEGS)

            // Then December 2026 is shown with 2026-12-15 selected
            assertEquals(listOf("2026-12-15"), selectedDays(), "the selected day")
            // and the day panel shows the workout of 2026-12-15 only
            waitForDayPanelText(FakeExercises.BENCH_PRESS)
            assertFalse(dayPanelShows(FakeExercises.BACK_SQUAT), "the workout of 2026-12-10 (${FakeExercises.BACK_SQUAT}) is not in the day panel")
        }

    @Test
    fun `tst_002_tc_6_5_1 a workout of 40 exercises scrolls in the day panel while the month stays visible`() = runComposeUiTest {
        // Given a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 40 exercises
        val forty = listOf(BENCH, SQUAT, ROW) + (1..37).map(::numberedExercise)
        assertEquals(40, forty.size)
        val api = FakeHistoryApi(workouts = mutableListOf(workoutWithSets(1, "2026-03-08", forty)))
        startWideCalendarApp(api, widthDp = WindowWidth.WIDER, heightDp = 800, now = MARCH_2026_NOW)
        waitForMonth("March 2026", "2026-03")
        waitForDot("2026-03-08", MuscleGroup.CHEST)

        // When March 2026 is shown with 2026-03-08 selected
        selectDay("2026-03-08", byAction = true)
        waitForDayPanelText(forty.first().second)
        assertEquals(listOf("2026-03-08"), selectedDays(), "the selected day")

        // Then the month stays fully visible and the day panel scrolls to show the whole workout down to the 40th exercise
        val names = forty.map { it.second }
        val seen = mutableSetOf<String>()
        scrollDayPanelToEnd { where ->
            assertTrue(monthFullyVisible(days = 31), "$where: the whole month stays visible")
            seen += exercisesVisibleInPanel(names)
        }
        assertEquals(names.toSet(), seen, "every exercise down to the 40th (${names.last()}) was shown in the day panel")
        assertTrue(names.last() in exercisesVisibleInPanel(names), "the 40th exercise is shown at the end of the scroll")
    }

    @Test
    fun `tst_002_tc_6_6_1 a day with no workout shows only a Log workout button in the day panel`() = runComposeUiTest {
        // Given a logged-in user in the wide layout with 2026-03-12 selected, a day with no workout
        startWideCalendarApp(FakeHistoryApi(), widthDp = WindowWidth.WIDE, heightDp = 800, now = MARCH_2026_NOW)
        waitForMonth("March 2026", "2026-03")
        selectDay("2026-03-12", byAction = true)
        assertEquals(listOf("2026-03-12"), selectedDays(), "the selected day")

        // When the day panel is shown
        assertTrue(dayPanelBounds() != null, "the group \"${NavigationTexts.DAY_PANEL}\" is shown")

        // Then it shows a "Log workout" button and no other new text
        assertTrue(dayPanelButtonShown(NavigationTexts.LOG_WORKOUT), "the day panel has a button \"${NavigationTexts.LOG_WORKOUT}\"")
        assertEquals(listOf(NavigationTexts.LOG_WORKOUT), dayPanelTexts(), "the only text in the day panel")
    }
}

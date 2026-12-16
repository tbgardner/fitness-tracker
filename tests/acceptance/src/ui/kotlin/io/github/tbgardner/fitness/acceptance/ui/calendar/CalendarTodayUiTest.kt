@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellParts
import io.github.tbgardner.fitness.acceptance.ui.support.emptyMonthButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.emptyMonthMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.todayCells
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Today's mark and the empty month on Calendar (SPEC-002/US-5), on the shared screens with the Cognito client and the API faked
 * (TST-002 ui). The words are DES-002 §3.2's: the cell label's last part ", Today", the group "Empty month", the message "No
 * workouts this month" and its "Log workout" button. The time and the time zone are set with the fixed clock (D-6).
 */
class CalendarTodayUiTest {
    private fun next(times: Int, action: () -> Unit) = repeat(times) { action() }

    @Test
    fun `tst_002_tc_5_1_1 today's day cell is marked, by more than colour, and no other cell is`() = runComposeUiTest {
        // Given today is 2026-12-15 in the user's time zone
        startCalendarApp(FakeHistoryApi())

        // When the Calendar shows December 2026
        waitForMonth("December 2026", "2026-12")

        // Then the day cell of 15 December is marked as today, in words that don't rely on colour, and no other cell is
        assertEquals(listOf("2026-12-15"), todayCells(), "the only day cell marked as today")
        assertEquals(
            listOf("Calendar day 2026-12-15", CalendarTexts.TODAY),
            dayCellParts().getValue("2026-12-15"),
            "the label of today's cell",
        )
    }

    @Test
    fun `tc_5_1_2 at 23 30 in UTC+2 the day cell of that day is today`() = runComposeUiTest {
        // Given the user's time zone is UTC+2, and the time is 2026-12-15 23:30 there (2026-12-15 21:30 UTC)
        startCalendarApp(FakeHistoryApi(), now = Instant.parse("2026-12-15T21:30:00Z"), zone = FixedTime.UTC_PLUS_2)

        // When the Calendar shows December 2026
        waitForMonth("December 2026", "2026-12")

        // Then the day cell of 15 December is marked as today
        assertTrue("2026-12-15" in todayCells(), "the day cell of 15 December is marked as today")
    }

    @Test
    fun `tc_5_1_3 today's cell with a workout shows its dots and the today mark`() = runComposeUiTest {
        // Given today is 2026-12-15 and the user has a workout on 2026-12-15 with Barbell Bench Press
        val api = FakeHistoryApi(workouts = mutableListOf(workoutOn(1, "2026-12-15", BENCH)))
        startCalendarApp(api)

        // When the Calendar shows December 2026
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-15", MuscleGroup.CHEST)

        // Then the day cell of 15 December shows the muscle-group dots of that workout and the today mark
        assertEquals(
            listOf("Calendar day 2026-12-15", CalendarTexts.dot(MuscleGroup.CHEST), CalendarTexts.TODAY),
            dayCellParts().getValue("2026-12-15"),
            "the label of today's cell: the chest dot and Today",
        )
    }

    @Test
    fun `tst_002_tc_5_2_1 no day cell is marked as today in November 2026 or January 2027`() = runComposeUiTest {
        // Given today is 2026-12-15
        startCalendarApp(FakeHistoryApi())
        waitForMonth("December 2026", "2026-12")

        // When the Calendar shows November 2026
        pressControl(HistoryTexts.PREVIOUS_MONTH)
        waitForMonth("November 2026", "2026-11")
        // Then no day cell is marked as today
        assertEquals(emptyList(), todayCells(), "November 2026: the day cells marked as today")

        // When the Calendar shows January 2027
        next(2) { pressControl(HistoryTexts.NEXT_MONTH) }
        waitForMonth("January 2027", "2027-01")
        // Then no day cell is marked as today
        assertEquals(emptyList(), todayCells(), "January 2027: the day cells marked as today")
    }

    @Test
    fun `tst_002_tc_5_3_1 a month with no workout shows the message with a Log workout button next to it`() = runComposeUiTest {
        // Given the user has no workout in March 2027
        startCalendarApp(FakeHistoryApi())
        waitForMonth("December 2026", "2026-12")

        // When the Calendar shows March 2027
        next(3) { pressControl(HistoryTexts.NEXT_MONTH) }
        waitForMonth("March 2027", "2027-03")

        // Then the message "No workouts this month" is shown, with a "Log workout" button next to it
        assertTrue(
            emptyMonthMessageShown(),
            "\"${CalendarTexts.EMPTY_MONTH_MESSAGE}\" is shown in the group \"${NavigationTexts.EMPTY_MONTH}\"",
        )
        assertTrue(
            emptyMonthButtonShown(),
            "\"${NavigationTexts.LOG_WORKOUT}\" is a button of the group \"${NavigationTexts.EMPTY_MONTH}\"",
        )
    }

    @Test
    fun `tst_002_tc_5_3_2 a new user sees today marked and the message in the same month`() = runComposeUiTest {
        // Given a new user with no workout at all, and today is 2026-12-15
        startCalendarApp(FakeHistoryApi())

        // When the Calendar shows December 2026
        waitForMonth("December 2026", "2026-12")

        // Then the day cell of 15 December is marked as today and the message "No workouts this month" is shown
        assertTrue("2026-12-15" in todayCells(), "the day cell of 15 December is marked as today")
        assertTrue(emptyMonthMessageShown(), "\"${CalendarTexts.EMPTY_MONTH_MESSAGE}\" is shown")
    }

    @Test
    fun `tst_002_tc_5_4_1 a month with a workout does not show the message`() = runComposeUiTest {
        // Given the user has one workout in December 2026, on 2026-12-01
        startCalendarApp(FakeHistoryApi(workouts = mutableListOf(workoutOn(1, "2026-12-01", BENCH))))

        // When the Calendar shows December 2026 (with the workout loaded)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-01", MuscleGroup.CHEST)

        // Then the message "No workouts this month" is not shown
        assertNotShownText(CalendarTexts.EMPTY_MONTH_MESSAGE)
    }

    @Test
    fun `tc_5_4_2 a workout on the last day of December keeps December from the message and not January`() = runComposeUiTest {
        // Given the user's only workout is on 2026-12-31 and none in January 2027
        startCalendarApp(FakeHistoryApi(workouts = mutableListOf(workoutOn(1, "2026-12-31", BENCH))))

        // When the Calendar shows December 2026 (with the workout loaded)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-31", MuscleGroup.CHEST)
        // Then December 2026 does not show "No workouts this month"
        assertNotShownText(CalendarTexts.EMPTY_MONTH_MESSAGE)

        // When the Calendar shows January 2027
        pressControl(HistoryTexts.NEXT_MONTH)
        waitForMonth("January 2027", "2027-01")
        // Then January 2027 shows it
        assertTrue(emptyMonthMessageShown(), "January 2027 shows \"${CalendarTexts.EMPTY_MONTH_MESSAGE}\"")
    }

    @Test
    fun `tc_5_5_1 an empty month still shows its days, weekday headers, month buttons and legend`() = runComposeUiTest {
        // Given the user has no workout in March 2027
        startCalendarApp(FakeHistoryApi())
        waitForMonth("December 2026", "2026-12")

        // When the Calendar shows March 2027
        next(3) { pressControl(HistoryTexts.NEXT_MONTH) }
        waitForMonth("March 2027", "2027-03")
        assertTrue(emptyMonthMessageShown(), "the month is shown as an empty month")

        // Then the month's days, the weekday headers, "Previous month", "Next month" and the legend are shown
        assertEquals((1..31).map { "2027-03-${it.toString().padStart(2, '0')}" }, dayCellParts().keys.sorted(), "the 31 days of March 2027")
        HistoryTexts.WEEKDAYS.forEach { assertShownText(it) }
        assertButtonShown(HistoryTexts.PREVIOUS_MONTH)
        assertButtonShown(HistoryTexts.NEXT_MONTH)
        assertShownText(HistoryTexts.LEGEND)
        MuscleGroup.entries.forEach { assertShownText(HistoryTexts.group(it)) }
    }
}

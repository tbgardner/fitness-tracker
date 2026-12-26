@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.DayTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FORTY_EXERCISE_NAMES
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.arrowButtons
import io.github.tbgardner.fitness.acceptance.ui.support.assertExactlyOneLogWorkoutButton
import io.github.tbgardner.fitness.acceptance.ui.support.assertLineClearOfLogWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.assertLogWorkoutAtBottomRight
import io.github.tbgardner.fitness.acceptance.ui.support.assertOrderedLeftToRight
import io.github.tbgardner.fitness.acceptance.ui.support.assertTitleBetweenArrows
import io.github.tbgardner.fitness.acceptance.ui.support.buttonsInside
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellMatcher
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellParts
import io.github.tbgardner.fitness.acceptance.ui.support.emptyMonthMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.scrollDayPanelToEnd
import io.github.tbgardner.fitness.acceptance.ui.support.scrollScreenToEnd
import io.github.tbgardner.fitness.acceptance.ui.support.selectDay
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.startWideCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.textDrawn
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDayPanelText
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOfFortyExercises
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The calendar's header, its empty month and day and its one "Log workout" button (CP-005/US-3.AC-9, US-8; TST-005 TC-3.9.1,
 * TC-8.1.1 to TC-8.5.1, level ui), on the shared screens with the API faked. The clock is 2026-12-25 18:05, except in the
 * cases of March 2027 and March 2026, which set it inside that month. The words are those of ARCH-005 §3.2: the buttons with the
 * labels "Previous month" and "Next month", "No workouts this month", "No workouts on this day" and "Log workout". The
 * implementing tasks of the calendar are PLAN-005/TASK-22 and TASK-23; until they are merged these tests fail because the
 * behaviour is missing.
 */
class CalendarHeaderUiTest {
    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
    )

    /** From December 2026, which the fixed clock shows, to [year]-[month] by the arrows of the header. */
    private fun androidx.compose.ui.test.ComposeUiTest.goToMonth(year: Int, month: Int) {
        var y = 2026
        var m = 12
        while (y * 12 + m != year * 12 + month) {
            val forward = y * 12 + m < year * 12 + month
            pressControl(if (forward) HistoryTexts.NEXT_MONTH else HistoryTexts.PREVIOUS_MONTH)
            m += if (forward) 1 else -1
            if (m == 13) {
                m = 1
                y++
            } else if (m == 0) {
                m = 12
                y--
            }
            waitForMonth("${monthNames[m - 1]} $y", "$y-${m.toString().padStart(2, '0')}")
        }
    }

    // ---- CP-005/US-3.AC-9: the month's view ---------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_3_9_1 Calendar shows December 2026 with weeks from Monday, arrows for the months and a legend`() = runComposeUiTest {
        // Given a logged-in user, today is 2026-12-25
        // When they open Calendar
        startCalendarApp(FakeHistoryApi(), now = FixedTime.DRAFT_NOW)

        // Then December 2026 is shown
        waitForMonth("December 2026", "2026-12")
        // weeks start on Monday: the headers run from Monday, and 2026-12-07 (a Monday) is in the column of "Mon"
        assertOrderedLeftToRight(HistoryTexts.WEEKDAYS)
        fun columnOf(isoDate: String, header: String) {
            val cell = onNode(dayCellMatcher(isoDate)).fetchSemanticsNode().boundsInRoot
            val title = onAllNodes(
                androidx.compose.ui.test.hasText(header),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().first().boundsInRoot
            assertTrue(
                kotlin.math.abs(cell.center.x - title.center.x) <= cell.width / 2,
                "$isoDate is in the column of \"$header\" (cell $cell, header $title)",
            )
        }
        columnOf("2026-12-07", "Mon")
        columnOf("2026-12-01", "Tue")
        // there are controls for the previous and the next month
        assertEquals(1, arrowButtons(HistoryTexts.PREVIOUS_MONTH).size, "a control for the previous month")
        assertEquals(1, arrowButtons(HistoryTexts.NEXT_MONTH).size, "a control for the next month")
        // and a colour legend
        assertTrue(
            onAllNodes(hasContentDescription(HistoryTexts.LEGEND), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "the colour legend is shown",
        )
    }

    // ---- CP-005/US-8.AC-1: the arrows ---------------------------------------------------------------------------------------

    private suspend fun androidx.compose.ui.test.ComposeUiTest.arrowCase(label: String, expectedTitle: String, expectedPrefix: String) {
        // Given the calendar shows December 2026
        startCalendarApp(FakeHistoryApi(), now = FixedTime.DRAFT_NOW)
        waitForMonth("December 2026", "2026-12")

        // When the user looks at the header
        // Then "December 2026" stands between two arrow buttons without the words "Previous month" and "Next month"
        assertTitleBetweenArrows("December 2026")
        assertTrue(!textDrawn(HistoryTexts.PREVIOUS_MONTH), "the words \"${HistoryTexts.PREVIOUS_MONTH}\" are not drawn")
        assertTrue(!textDrawn(HistoryTexts.NEXT_MONTH), "the words \"${HistoryTexts.NEXT_MONTH}\" are not drawn")

        // When the user chooses the arrow
        pressControl(label)

        // Then it opens the month shown
        waitForMonth(expectedTitle, expectedPrefix)
    }

    @Test
    fun `tst_005_tc_8_1_1 the left arrow opens November 2026`() = runComposeUiTest {
        arrowCase(HistoryTexts.PREVIOUS_MONTH, "November 2026", "2026-11")
    }

    @Test
    fun `tst_005_tc_8_1_1 the right arrow opens January 2027`() = runComposeUiTest {
        arrowCase(HistoryTexts.NEXT_MONTH, "January 2027", "2027-01")
    }

    @Test
    fun `tst_005_tc_8_1_2 a screen reader reads the two arrow buttons as Previous month and Next month`() = runComposeUiTest {
        // Given the calendar shows December 2026, and the user has a screen reader
        startCalendarApp(FakeHistoryApi(), now = FixedTime.DRAFT_NOW)
        waitForMonth("December 2026", "2026-12")

        // When they reach the two arrow buttons
        // Then they are read as "Previous month" and "Next month": two buttons with these accessibility labels, left to right
        val previous = arrowButtons("Previous month")
        val next = arrowButtons("Next month")
        assertEquals(1, previous.size, "one button is read as \"Previous month\"")
        assertEquals(1, next.size, "one button is read as \"Next month\"")
        assertTrue(
            previous.single().boundsInRoot.right <= next.single().boundsInRoot.left,
            "\"Previous month\" comes before \"Next month\"",
        )
    }

    // ---- CP-005/US-8.AC-2, AC-3: a month without a workout ------------------------------------------------------------------

    @Test
    fun `tst_005_tc_8_2_1 an empty month says so without a button of its own and the screen has one Log workout button`() =
        runComposeUiTest {
            // Given a user without a workout in March 2027
            // When the calendar shows March 2027
            startCalendarApp(FakeHistoryApi(), now = FixedTime.DRAFT_NOW)
            waitForMonth("December 2026", "2026-12")
            goToMonth(2027, 3)

            // Then "No workouts this month" is shown without a button of its own
            waitUntil("\"No workouts this month\" is shown", 5_000) { emptyMonthMessageShown() }
            assertEquals(
                emptyList(),
                buttonsInside(NavigationTexts.EMPTY_MONTH).map {
                    it.config
                },
                "the empty month has no button of its own",
            )
            // and the screen has exactly one "Log workout" button
            assertExactlyOneLogWorkoutButton()
        }

    @Test
    fun `tst_005_tc_8_3_1 an empty month still shows its days, weekday headers, title, arrows and legend`() = runComposeUiTest {
        // Given a user without a workout in March 2027
        // When the calendar shows March 2027
        startCalendarApp(FakeHistoryApi(), now = FixedTime.DRAFT_NOW)
        waitForMonth("December 2026", "2026-12")
        goToMonth(2027, 3)
        waitUntil("\"No workouts this month\" is shown", 5_000) { emptyMonthMessageShown() }

        // Then the days 1 to 31 are shown
        val days = dayCellParts().keys.filter { it.startsWith("2027-03-") }.sorted()
        assertEquals((1..31).map { "2027-03-${it.toString().padStart(2, '0')}" }, days, "the day cells of the month")
        // the weekday headers from Monday
        assertOrderedLeftToRight(HistoryTexts.WEEKDAYS)
        // "March 2027" between the two arrow buttons
        assertTitleBetweenArrows("March 2027")
        // and the legend
        assertTrue(
            onAllNodes(hasContentDescription(HistoryTexts.LEGEND), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "the legend is shown",
        )
    }

    // ---- CP-005/US-8.AC-4: a day without a workout in the wide layout --------------------------------------------------------

    private suspend fun androidx.compose.ui.test.ComposeUiTest.emptyDayCase(day: String, otherWorkout: String) {
        // Given a user in the wide layout, without a workout on the day shown (they have one on another day of the month)
        val api = FakeHistoryApi(workouts = mutableListOf(workoutOn(1, otherWorkout, BENCH)))
        startWideCalendarApp(api, widthDp = WindowWidth.WIDER, heightDp = 800, now = FixedTime.DRAFT_NOW)
        waitForMonth("December 2026", "2026-12")
        // the clock stays at 2026-12-25 18:05: the month of the day is reached by the arrows
        if (day.startsWith("2026-03")) goToMonth(2026, 3)
        waitForDot(otherWorkout, MuscleGroup.CHEST)

        // When they select that day
        selectDay(day)

        // Then the day panel says that the day has no workout, without a button of its own
        waitForDayPanelText(DayTexts.EMPTY_DAY)
        assertEquals(emptyList(), buttonsInside(NavigationTexts.DAY_PANEL).map { it.config }, "the day panel has no button of its own")
        // and the screen has exactly one "Log workout" button
        assertExactlyOneLogWorkoutButton()
    }

    @Test
    fun `tst_005_tc_8_4_1 the day panel of 2026-03-12 says the day has no workout and the screen has one button`() = runComposeUiTest {
        emptyDayCase("2026-03-12", "2026-03-08")
    }

    @Test
    fun `tst_005_tc_8_4_1 the day panel of the future day 2026-12-31 says the day has no workout and the screen has one button`() =
        runComposeUiTest {
            emptyDayCase("2026-12-31", "2026-12-20")
        }

    // ---- CP-005/US-8.AC-5: the button at the bottom right ------------------------------------------------------------------

    @Test
    fun `tst_005_tc_8_5_1 on a phone the Log workout button stays at the bottom right and the last line scrolls clear of it`() =
        runComposeUiTest {
            // Given a selected day with 40 exercises, so that the content scrolls, on a phone
            val api = FakeHistoryApi(workouts = mutableListOf(workoutOfFortyExercises(1, "2026-12-22")))
            startCalendarApp(api, now = FixedTime.DRAFT_NOW, widthDp = WindowWidth.PHONE, heightDp = 800)
            waitForMonth("December 2026", "2026-12")
            waitForDot("2026-12-22", MuscleGroup.CORE)
            openDay("2026-12-22")
            waitUntil("the sets of the day are loaded", 5_000) { shown("1 × 100") }

            // When the user scrolls from the top to the end
            // Then the one "Log workout" button stays at the bottom right
            scrollScreenToEnd { where -> assertLogWorkoutAtBottomRight(where) }
            // and at the end the last line is clear of it
            assertLineClearOfLogWorkout("40 × 110")
        }

    @Test
    fun `tst_005_tc_8_5_1 in the web app of 1280 by 800 the Log workout button stays at the bottom right, the last line is clear`() =
        runComposeUiTest {
            // Given a selected day with 40 exercises, so that the content scrolls, in the web app of 1280 × 800 px
            val api = FakeHistoryApi(workouts = mutableListOf(workoutOfFortyExercises(1, "2026-12-22")))
            startWideCalendarApp(api, widthDp = WindowWidth.WIDER, heightDp = 800, now = FixedTime.DRAFT_NOW)
            waitForMonth("December 2026", "2026-12")
            waitForDot("2026-12-22", MuscleGroup.CORE)
            selectDay("2026-12-22")
            waitForDayPanelText(FORTY_EXERCISE_NAMES.first())

            // When the user scrolls from the top to the end
            // Then the one "Log workout" button stays at the bottom right
            scrollDayPanelToEnd { where -> assertLogWorkoutAtBottomRight(where) }
            // and at the end the last line is clear of it
            assertLineClearOfLogWorkout("40 × 110")
        }
}

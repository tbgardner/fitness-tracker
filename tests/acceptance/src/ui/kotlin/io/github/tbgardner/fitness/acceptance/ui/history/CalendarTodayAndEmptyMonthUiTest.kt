@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FakeWorkoutApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.TODAY_ISO
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertEmptyMonthHoldsMessageAndButton
import io.github.tbgardner.fitness.acceptance.ui.support.assertLegendShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertLogWorkoutFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoWorkoutsMessageNotShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoWorkoutsMessageShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertWeekdayHeadersShown
import io.github.tbgardner.fitness.acceptance.ui.support.cellsMarkedToday
import io.github.tbgardner.fitness.acceptance.ui.support.contrastRatio
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellLabels
import io.github.tbgardner.fitness.acceptance.ui.support.enterSet
import io.github.tbgardner.fitness.acceptance.ui.support.loadAppMessages
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.nextMonth
import io.github.tbgardner.fitness.acceptance.ui.support.previousMonth
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.scrollRange
import io.github.tbgardner.fitness.acceptance.ui.support.scrollScreenBy
import io.github.tbgardner.fitness.acceptance.ui.support.setAppContent
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendar
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkoutFromCalendar
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDayCell
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDots
import io.github.tbgardner.fitness.acceptance.ui.support.workoutWithGroups
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The calendar's dots, its button, its today mark and its empty month (SPEC-002/US-1.AC-3, US-3, US-5), on the shared screens
 * with the Cognito client and the API faked (TST-002 ui). The fixed clock makes today 2026-12-15 in UTC+2 (D-6); the labels
 * are DES-002 §3.2's. Until the calendar screen of PLAN-002 is built, the tests that need its new words fail because they are
 * missing.
 */
class CalendarTodayAndEmptyMonthUiTest {
    /** A short window, in dp: whatever the calendar draws (the month, its legend, the day's workouts) is taller, so the screen needs scrolling. */
    private val shortWindowHeight = 480

    private val chestWorkoutSets = listOf(SetDto(reps = 5, weightKg = 100.0))

    private fun benchPressWorkout(id: String, at: String) =
        savedWorkout(id, at, Triple("barbell-bench-press", FakeExercises.BENCH_PRESS, MuscleGroup.CHEST), sets = chestWorkoutSets)

    @Test
    fun `tst_002_tc_1_3_1 a day with six muscle groups shows six distinct dots in order, each with contrast to the cell`() =
        runComposeUiTest {
            // Given a day on which the user trained chest, back, legs, shoulders, arms and core
            val api = FakeHistoryApi(
                workouts = mutableListOf(
                    workoutWithGroups(
                        "00000000-0000-4000-8000-000000000101",
                        "2026-12-10T08:00:00+02:00",
                        listOf(
                            FakeExercises.BENCH_PRESS to MuscleGroup.CHEST,
                            FakeExercises.BARBELL_ROW to MuscleGroup.BACK,
                            FakeExercises.BACK_SQUAT to MuscleGroup.LEGS,
                            "Overhead Press" to MuscleGroup.SHOULDERS,
                            "Barbell Curl" to MuscleGroup.ARMS,
                            "Cable Crunch" to MuscleGroup.CORE,
                        ),
                    ),
                ),
            )

            // When the Calendar shows that month
            startCalendar(api)
            waitForDots("2026-12-10")

            // Then the day shows six dots in the order chest, back, legs, shoulders, arms, core
            val dots = listOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core")
            assertEquals(CalendarTexts.dayLabel("2026-12-10", dots), dayCellLabels()["2026-12-10"], "the cell shows six dots in that order")

            // no two of the six colours are the same
            val colours = AppTheme.muscleGroups
            assertEquals(6, colours.size, "the theme has a colour for each of the six muscle groups")
            assertEquals(6, colours.toSet().size, "no two of the six dot colours are the same")

            // and each dot's colour differs from the day cell's background (the theme's surface, D-6) by a contrast of at least 3:1
            colours.forEachIndexed { index, colour ->
                val ratio = contrastRatio(colour, AppTheme.surface)
                assertTrue(ratio >= 3.0, "the ${dots[index]} dot has a contrast of at least 3:1 to the day cell, but $ratio:1")
            }
        }

    @Test
    fun `tst_002_tc_3_1_1 the Log workout button is fully visible at every scroll position`() = runComposeUiTest {
        // Given a logged-in user on Calendar in a month with 20 days that each list a workout, so that the screen needs scrolling
        val api = FakeHistoryApi(
            workouts = (1..20).map { day ->
                val date = LocalDate(2026, 12, day)
                benchPressWorkout("00000000-0000-4000-8000-" + (200 + day).toString().padStart(12, '0'), "${date}T08:00:00+02:00")
            }.toMutableList(),
        )
        startCalendar(api, heightDp = shortWindowHeight)
        waitForDayCell("2026-12-20")
        assertTrue(scrollRange() > 0f, "the calendar needs scrolling in a window $shortWindowHeight dp high")

        // When they scroll to the end of the screen and back to the start
        // Then a "Log workout" button is fully visible at every scroll position
        assertLogWorkoutFullyVisible("at the start")
        val step = 120f
        var position = 0f
        var guard = 0
        while (position < scrollRange() && guard++ < 100) {
            position = scrollScreenBy(step)
            assertLogWorkoutFullyVisible("at scroll position $position")
        }
        assertEquals(scrollRange(), position, "the screen was scrolled to its end")
        guard = 0
        while (position > 0f && guard++ < 100) {
            position = scrollScreenBy(-step)
            assertLogWorkoutFullyVisible("at scroll position $position on the way back")
        }
        assertEquals(0f, position, "the screen was scrolled back to its start")
        assertLogWorkoutFullyVisible("back at the start")
    }

    @Test
    fun `tst_002_tc_3_2_1 choosing Log workout opens a new workout with the date and time of now`() = runComposeUiTest {
        // Given a logged-in user on Calendar (12:00 on 2026-12-15 in UTC+2)
        val api = FakeWorkoutApi()
        loadAppMessages()
        setAppContent(
            FakeCognitoClient(),
            api.client(),
            widthDp = WindowWidth.PHONE,
            clock = FixedTime.clock(FixedTime.noonOf(FixedTime.TODAY, FixedTime.UTC_PLUS_2)),
            timeZone = FixedTime.UTC_PLUS_2,
        )
        logInAs("user@example.com", "Lift2026")

        // When they choose "Log workout"
        startNewWorkoutFromCalendar()

        // Then a new workout opens with the date and time of now: what the screen offers is what is stored when the user saves
        // it unchanged (the Spec gives no display format, so the performedAt the API receives is read, as TST-001 TC-4.2.1 does)
        val bench = FakeExercises.BENCH_PRESS
        addExercise(bench)
        addSet(bench)
        enterSet(bench, 1, 10, "60")
        saveWorkout()
        waitUntil("the workout reached the API", 5_000) { api.createdWorkouts.isNotEmpty() }
        val performedAt = api.createdWorkouts.single().performedAt
        assertEquals("2026-12-15", performedAt.localDate.toString(), "the date is today")
        assertEquals("12:00", performedAt.dateTime.time.toString().take(5), "the time is 12:00")
        assertEquals(2 * 3600, performedAt.offset.totalSeconds, "the offset is the user's, UTC+2")
    }

    @Test
    fun `tst_002_tc_5_1_1 today's day cell is marked by more than colour and no other cell is marked`() = runComposeUiTest {
        // Given today is 2026-12-15 in the user's time zone
        // When the Calendar shows December 2026
        startCalendar(FakeHistoryApi())
        waitForDayCell("2026-12-31")

        // Then the day cell of 15 December is marked as today, by a mark that is not colour alone (the label's part ", Today")
        val label = dayCellLabels()[TODAY_ISO]
        assertTrue(label != null && label.endsWith(CalendarTexts.TODAY_SUFFIX), "the cell of $TODAY_ISO is marked \"Today\": $label")
        // and no other day cell is marked
        assertEquals(listOf(TODAY_ISO), cellsMarkedToday(), "only the cell of $TODAY_ISO is marked as today")
    }

    @Test
    fun `tc_5_1_2 the day cell of 15 December is today at 23 30 in UTC plus 2`() = runComposeUiTest {
        // Given the user's time zone is UTC+2, and the time is 2026-12-15 23:30 there (2026-12-15 21:30 UTC)
        // When the Calendar shows December 2026
        startCalendar(FakeHistoryApi(), now = Instant.parse("2026-12-15T21:30:00Z"), zone = FixedTime.UTC_PLUS_2)
        waitForDayCell("2026-12-31")

        // Then the day cell of 15 December is marked as today
        assertTrue(TODAY_ISO in cellsMarkedToday(), "the cell of $TODAY_ISO is marked as today")
    }

    @Test
    fun `tc_5_1_3 today with a workout shows its dots and the today mark`() = runComposeUiTest {
        // Given today is 2026-12-15 and the user has a workout on 2026-12-15 with Barbell Bench Press
        val api =
            FakeHistoryApi(workouts = mutableListOf(benchPressWorkout("00000000-0000-4000-8000-000000000151", "2026-12-15T08:00:00+02:00")))

        // When the Calendar shows December 2026
        startCalendar(api)
        waitForDots(TODAY_ISO)

        // Then the day cell of 15 December shows the muscle-group dots of that workout and the today mark
        assertEquals(CalendarTexts.dayLabel(TODAY_ISO, listOf("Chest"), today = true), dayCellLabels()[TODAY_ISO])
    }

    @Test
    fun `tst_002_tc_5_2_1 no day cell is marked as today in November 2026 or January 2027`() = runComposeUiTest {
        // Given today is 2026-12-15
        startCalendar(FakeHistoryApi())

        // When the Calendar shows November 2026
        previousMonth()
        waitForDayCell("2026-11-30")
        // Then no day cell is marked as today
        assertEquals(emptyList(), cellsMarkedToday(), "no cell of November 2026 is marked as today")

        // When the Calendar shows January 2027
        nextMonth()
        waitForDayCell("2026-12-31")
        nextMonth()
        waitForDayCell("2027-01-31")
        // Then no day cell is marked as today
        assertEquals(emptyList(), cellsMarkedToday(), "no cell of January 2027 is marked as today")
    }

    @Test
    fun `tst_002_tc_5_3_1 an empty month shows No workouts this month with a Log workout button next to it`() = runComposeUiTest {
        // Given the user has no workout in March 2027
        startCalendar(FakeHistoryApi())

        // When the Calendar shows March 2027
        showMarch2027()

        // Then the message "No workouts this month" is shown, with a "Log workout" button next to it
        assertNoWorkoutsMessageShown()
        assertEmptyMonthHoldsMessageAndButton()
    }

    @Test
    fun `tst_002_tc_5_3_2 a new user's December shows today's cell marked and the empty message`() = runComposeUiTest {
        // Given a new user with no workout at all, and today is 2026-12-15
        // When the Calendar shows December 2026
        startCalendar(FakeHistoryApi())
        waitForDayCell("2026-12-31")

        // Then the day cell of 15 December is marked as today and the message "No workouts this month" is shown
        assertTrue(TODAY_ISO in cellsMarkedToday(), "the cell of $TODAY_ISO is marked as today")
        assertNoWorkoutsMessageShown()
    }

    @Test
    fun `tst_002_tc_5_4_1 a month with a workout does not show No workouts this month`() = runComposeUiTest {
        // Given the user has one workout in December 2026, on 2026-12-01
        val api =
            FakeHistoryApi(workouts = mutableListOf(benchPressWorkout("00000000-0000-4000-8000-000000000541", "2026-12-01T08:00:00+02:00")))

        // When the Calendar shows December 2026
        startCalendar(api)
        waitForDots("2026-12-01")

        // Then the message "No workouts this month" is not shown
        assertNoWorkoutsMessageNotShown()
    }

    @Test
    fun `tc_5_4_2 a workout on 31 December leaves December without the message and January with it`() = runComposeUiTest {
        // Given the user's only workout is on 2026-12-31 and none in January 2027
        val api =
            FakeHistoryApi(workouts = mutableListOf(benchPressWorkout("00000000-0000-4000-8000-000000000542", "2026-12-31T08:00:00+02:00")))

        // When the Calendar shows December 2026
        startCalendar(api)
        waitForDots("2026-12-31")
        // Then December 2026 does not show "No workouts this month"
        assertNoWorkoutsMessageNotShown()

        // When the Calendar shows January 2027
        nextMonth()
        waitForDayCell("2027-01-31")
        // Then January 2027 shows it
        assertNoWorkoutsMessageShown()
    }

    @Test
    fun `tst_002_tc_5_5_1 an empty month still shows its days, weekday headers, month buttons and legend`() = runComposeUiTest {
        // Given the user has no workout in March 2027
        startCalendar(FakeHistoryApi())

        // When the Calendar shows March 2027
        showMarch2027()

        // Then the month's days, the weekday headers, "Previous month", "Next month" and the legend are shown
        val days = dayCellLabels().keys.filter { it.startsWith("2027-03-") }
        assertEquals((1..31).map { "2027-03-" + it.toString().padStart(2, '0') }, days, "the 31 days of March 2027 are shown")
        assertWeekdayHeadersShown()
        assertButtonShown(HistoryTexts.PREVIOUS_MONTH)
        assertButtonShown(HistoryTexts.NEXT_MONTH)
        assertLegendShown()
    }

    /** From December 2026 (today's month) to March 2027 with "Next month", and waits for its days. */
    private fun androidx.compose.ui.test.ComposeUiTest.showMarch2027() {
        repeat(3) {
            nextMonth()
        }
        waitForDayCell("2027-03-31")
    }
}

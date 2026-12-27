@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.assertLogWorkoutFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellParts
import io.github.tbgardner.fitness.acceptance.ui.support.scrollToEndAndBack
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The dots (SPEC-002/US-1.AC-3) and the "Log workout" button (US-3) on Calendar, on the shared screens with the Cognito client and
 * the API faked (TST-002 ui). Colour and contrast are asserted on the AppTheme tokens that the screens read, not on pixels (TST-002
 * strategy, ui).
 */
class CalendarButtonAndDotsUiTest {
    /** The WCAG contrast ratio of two colours (sRGB relative luminance), as UXD-002's check computes it. */
    private fun contrast(a: Color, b: Color): Double {
        val high = maxOf(a.luminance(), b.luminance()).toDouble()
        val low = minOf(a.luminance(), b.luminance()).toDouble()
        return (high + 0.05) / (low + 0.05)
    }

    @Test
    fun `tst_002_tc_1_3_1 six dots in the order of the muscle groups, six different colours, each 3 to 1 against the cell`() =
        runComposeUiTest {
            // Given a day on which the user trained chest, back, legs, shoulders, arms and core
            val exercises =
                arrayOf(
                    BENCH,
                    Triple("barbell-row", FakeExercises.BARBELL_ROW, MuscleGroup.BACK),
                    Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
                    Triple("overhead-press", "Overhead Press", MuscleGroup.SHOULDERS),
                    Triple("barbell-curl", "Barbell Curl", MuscleGroup.ARMS),
                    Triple("plank", "Plank", MuscleGroup.CORE),
                )
            startCalendarApp(FakeHistoryApi(workouts = mutableListOf(workoutOn(1, "2026-12-10", *exercises))))

            // When the Calendar shows that month
            waitForMonth("December 2026", "2026-12")
            waitForDot("2026-12-10", MuscleGroup.CORE)

            // Then the day shows six dots in the order chest, back, legs, shoulders, arms, core
            val dots = dayCellParts().getValue("2026-12-10").drop(1).filter { it != CalendarTexts.TODAY }
            assertEquals(
                listOf(
                    MuscleGroup.CHEST,
                    MuscleGroup.BACK,
                    MuscleGroup.LEGS,
                    MuscleGroup.SHOULDERS,
                    MuscleGroup.ARMS,
                    MuscleGroup.CORE,
                ).map(CalendarTexts::dot),
                dots,
                "the dots of the day, in order",
            )

            // no two of the six colours are the same (the theme's colours of the muscle groups, which the dots are drawn in)
            val colours = AppTheme.muscleGroups
            assertEquals(6, colours.size, "the theme has one colour per muscle group")
            assertEquals(6, colours.distinct().size, "no two of the six colours are the same")

            // each dot's colour differs from the day cell's background (the theme's surface) by a contrast of at least 3:1
            colours.forEachIndexed { index, colour ->
                val ratio = contrast(colour, AppTheme.surface)
                assertTrue(ratio >= 3.0, "the dot of ${MuscleGroup.entries[index]} has a contrast of $ratio:1 against the cell, below 3:1")
            }
        }

    @Test
    fun `tst_002_tc_3_1_1 the Log workout button is fully visible at every scroll position`() = runComposeUiTest {
        // Given a logged-in user on Calendar in a month with 20 days that each list a workout, so that the screen needs scrolling
        // (the window is short, as a screen that needs scrolling is)
        val workouts = (1..20).map { day -> workoutOn(day, "2026-12-${day.toString().padStart(2, '0')}", BENCH) }
        startCalendarApp(FakeHistoryApi(workouts = workouts.toMutableList()), widthDp = WindowWidth.PHONE, heightDp = 360)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-20", MuscleGroup.CHEST)

        // When they scroll to the end of the screen and back to the start
        // Then a "Log workout" button is fully visible at every scroll position
        scrollToEndAndBack { where -> assertLogWorkoutFullyVisible(where) }
    }
}

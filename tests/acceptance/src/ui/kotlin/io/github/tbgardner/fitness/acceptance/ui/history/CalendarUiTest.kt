@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertOrderedLeftToRight
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startHistoryApp
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The workout calendar (SPEC-001/US-8.AC-3, AC-4), on the shared screens with the Cognito client and the API faked (TST-001
 * levels: ui). The labels are DES-001 §3.2's and the proposals in HistoryTexts (PLAN-001/TASK-23 Q-TASK-23-1). The implementing
 * task is the calendar screen's; until it is merged these tests fail because the screen is missing.
 */
class CalendarUiTest {
    private val now = Instant.parse("2027-03-10T16:00:00Z") // 10 March 2027, 18:00 at UTC+2

    @Test
    fun `tc_8_3_1 the calendar opens on the current month, weeks start on Monday, with month controls and a legend`() = runComposeUiTest {
        // Given today is 10 March 2027
        val api = FakeHistoryApi()
        startHistoryApp(api, now)

        // When the calendar opens
        waitUntil("the calendar is shown", 5_000) {
            onAllNodes(hasText(HistoryTexts.monthTitle("March", 2027)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Then it shows March 2027
        assertShownText(HistoryTexts.monthTitle("March", 2027))
        // with weeks starting on Monday: the weekday headers run Monday to Sunday from left to right
        assertOrderedLeftToRight(HistoryTexts.WEEKDAYS)
        // with previous/next month controls
        assertButtonShown(HistoryTexts.PREVIOUS_MONTH)
        assertButtonShown(HistoryTexts.NEXT_MONTH)
        // and a colour legend naming every muscle group, in the order of SPEC-001/BR-5
        val inLegend = hasAnyAncestor(hasContentDescription(HistoryTexts.LEGEND) or hasText(HistoryTexts.LEGEND))
        MuscleGroup.entries.forEach { group ->
            val entries = onAllNodes(hasText(HistoryTexts.group(group)) and inLegend, useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue(entries.isNotEmpty(), "the legend has an entry for ${HistoryTexts.group(group)}")
        }
    }

    @Test
    fun `tc_8_4_1 tapping a day lists its workouts with their exercises and a workout opens for viewing or editing`() = runComposeUiTest {
        // Given two workouts on 3 March
        val sets = listOf(SetDto(reps = 5, weightKg = 100.0))
        val api =
            FakeHistoryApi(
                workouts =
                mutableListOf(
                    savedWorkout(
                        "00000000-0000-4000-8000-000000000031",
                        "2027-03-03T08:00:00+02:00",
                        Triple("barbell-bench-press", FakeExercises.BENCH_PRESS, MuscleGroup.CHEST),
                        Triple("barbell-row", FakeExercises.BARBELL_ROW, MuscleGroup.BACK),
                        sets = sets,
                    ),
                    savedWorkout(
                        "00000000-0000-4000-8000-000000000032",
                        "2027-03-03T18:00:00+02:00",
                        Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
                        sets = sets,
                    ),
                ),
            )
        startHistoryApp(api, now)

        // When the user taps 3 March
        openDay("2027-03-03")

        // Then both workouts are listed with their exercises
        assertShownText("08:00")
        assertShownText(FakeExercises.BENCH_PRESS)
        assertShownText(FakeExercises.BARBELL_ROW)
        assertShownText("18:00")
        assertShownText(FakeExercises.BACK_SQUAT)

        // When the user taps the second workout
        openWorkoutAt("18:00")

        // Then it opens for viewing or editing: the workout screen with its saved set
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
        assertEquals("5", valueOf(WorkoutTexts.reps(FakeExercises.BACK_SQUAT, 1)), "the saved reps of set 1")
        assertEquals("100", valueOf(WorkoutTexts.weight(FakeExercises.BACK_SQUAT, 1)).removeSuffix(".0"), "the saved weight of set 1")
    }
}

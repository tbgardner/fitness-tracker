@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertColumnsFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertLineInPreviousColumn
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertThreeColumns
import io.github.tbgardner.fitness.acceptance.ui.support.enterSet
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithExercise
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Previous performance in its own column on the log-workout screen (SPEC-002/US-4), on the shared screens with the Cognito client and
 * the API faked (TST-002 ui). The previous performance comes from the user's earlier workouts of the fake API. A month with a
 * workout shows one "Log workout" button, which opens the new workout. The labels are DES-002 §3.2's.
 */
class PreviousPerformanceColumnUiTest {
    private val bench = FakeExercises.BENCH_PRESS

    /** The user's earlier workout of 2026-12-08 with the bench press and [sets]. */
    private fun earlier(vararg sets: Pair<Int, Double>) = savedWorkout(
        "00000000-0000-4000-8000-0000000000a1",
        "2026-12-08T08:00:00+02:00",
        Triple("barbell-bench-press", bench, MuscleGroup.CHEST),
        sets = sets.map { (reps, weight) -> SetDto(reps = reps, weightKg = weight) },
    )

    @Test
    fun `tst_002_tc_4_1_1 each set row has three columns and the previous sets show in the first with their date`() = runComposeUiTest {
        // Given the user's most recent earlier workout, on 2026-12-08, has Barbell Bench Press 5 × 105 kg and 5 × 100 kg
        val api = FakeHistoryApi(workouts = mutableListOf(earlier(5 to 105.0, 5 to 100.0)), derivePrevious = true)
        startCalendarApp(api)
        waitForMonth("December 2026", "2026-12")

        // When they add Barbell Bench Press to a new workout
        startWorkoutWithExercise(bench)
        addSet(bench)
        addSet(bench)
        enterSet(bench, 1, 5, "105")
        enterSet(bench, 2, 5, "100")

        // Then each set row has three separate columns: previous performance, reps and weight
        assertThreeColumns(bench, 1)
        assertThreeColumns(bench, 2)
        // set 1 shows "5 × 105" and set 2 shows "5 × 100" in the previous-performance column
        assertEquals("5 × 105", textOfLabelled(ExerciseTexts.previousOfSet(1)).removeSuffix(" kg"), "previous performance of set 1")
        assertEquals("5 × 100", textOfLabelled(ExerciseTexts.previousOfSet(2)).removeSuffix(" kg"), "previous performance of set 2")
        // the date 2026-12-08 is shown (DES-001 §3.2: "<day> <month name>")
        assertShownText("8 December")
    }

    @Test
    fun `tst_002_tc_4_2_1 four sets against three previous ones are aligned by set number, set 4 has an empty cell`() = runComposeUiTest {
        // Given previous performance has 3 sets
        val api = FakeHistoryApi(workouts = mutableListOf(earlier(5 to 100.0, 5 to 105.0, 3 to 110.0)), derivePrevious = true)
        startCalendarApp(api)
        waitForMonth("December 2026", "2026-12")
        startWorkoutWithExercise(bench)

        // When the user enters 4 sets
        listOf(5 to "100", 5 to "105", 3 to "110", 2 to "110").forEachIndexed { index, (reps, weight) ->
            addSet(bench)
            enterSet(bench, index + 1, reps, weight)
        }

        // Then the rows are aligned by set number and sets 1 to 3 show their previous performance
        listOf("5 × 100", "5 × 105", "3 × 110").forEachIndexed { index, expected ->
            val cell = textOfLabelled(ExerciseTexts.previousOfSet(index + 1))
            assertTrue(
                cell.removeSuffix(" kg") == expected,
                "the previous-performance cell of row ${index + 1} shows $expected, but shows \"$cell\"",
            )
        }
        // and set 4 has an empty cell in the previous-performance column
        assertEquals("", textOfLabelled(ExerciseTexts.previousOfSet(4)), "the previous-performance cell of row 4 is empty")
    }

    @Test
    fun `tst_002_tc_4_3_1 an exercise never logged before shows First time logging this exercise`() = runComposeUiTest {
        // Given the user has never logged Barbell Row before the workout's date (another exercise was logged in the month)
        val api = FakeHistoryApi(workouts = mutableListOf(workoutOn(1, "2026-12-08", SQUAT)), derivePrevious = true)
        startCalendarApp(api)
        waitForMonth("December 2026", "2026-12")

        // When they add Barbell Row
        startWorkoutWithExercise(FakeExercises.BARBELL_ROW)
        val row = FakeExercises.BARBELL_ROW
        addSet(row)
        waitUntil("the previous-performance column answers", 5_000) { shown(CalendarTexts.FIRST_TIME) }

        // Then the previous-performance column shows "First time logging this exercise"
        assertShownText(CalendarTexts.FIRST_TIME)
        assertLineInPreviousColumn(CalendarTexts.FIRST_TIME, row, 1)
    }

    @Test
    fun `tst_002_tc_4_4_1 at 360 dp a set row with 5 × 105 shows its three columns in full`() = runComposeUiTest {
        // Given a phone 360 dp wide and a set row with previous performance "5 × 105"
        val api = FakeHistoryApi(workouts = mutableListOf(earlier(5 to 105.0)), derivePrevious = true)
        startCalendarApp(api, widthDp = WindowWidth.NARROW)
        waitForMonth("December 2026", "2026-12")

        // When the log-workout screen is shown
        startWorkoutWithExercise(bench)
        addSet(bench)
        enterSet(bench, 1, 5, "105")

        // Then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways
        assertTrue(textOfLabelled(ExerciseTexts.previousOfSet(1)).contains("5 × 105"), "the row has the previous performance 5 × 105")
        assertColumnsFullyVisible(bench, 1)
    }

    @Test
    fun `tst_002_tc_4_4_2 at 360 dp a set row with 5 × 1000 shows its three columns in full`() = runComposeUiTest {
        // Given a phone 360 dp wide and a set row with previous performance "5 × 1000"
        val api = FakeHistoryApi(workouts = mutableListOf(earlier(5 to 1000.0)), derivePrevious = true)
        startCalendarApp(api, widthDp = WindowWidth.NARROW)
        waitForMonth("December 2026", "2026-12")

        // When the log-workout screen is shown
        startWorkoutWithExercise(bench)
        addSet(bench)
        enterSet(bench, 1, 5, "1000")

        // Then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways
        assertTrue(textOfLabelled(ExerciseTexts.previousOfSet(1)).contains("5 × 1000"), "the row has the previous performance 5 × 1000")
        assertColumnsFullyVisible(bench, 1)
    }
}

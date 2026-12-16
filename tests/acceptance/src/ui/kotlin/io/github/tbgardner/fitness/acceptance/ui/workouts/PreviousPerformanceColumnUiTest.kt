@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeApi
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertColumnsFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertFirstTimeLineInPreviousColumn
import io.github.tbgardner.fitness.acceptance.ui.support.assertPreviousShows
import io.github.tbgardner.fitness.acceptance.ui.support.assertRowsAlignedBySetNumber
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertThreeSeparateColumns
import io.github.tbgardner.fitness.acceptance.ui.support.enterSets
import io.github.tbgardner.fitness.acceptance.ui.support.previousText
import io.github.tbgardner.fitness.acceptance.ui.support.startLogWorkoutWith
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime

/**
 * Previous performance in its own column (SPEC-002/US-4), on the shared log-workout screen with the clients faked (TST-002 ui).
 * The labels are DES-002 §3.2's: "Previous performance set <n>" with the text "<reps> × <weight>", and the line
 * "First time logging this exercise" above the set rows. Until the restyled log-workout screen is built, the tests that need the
 * three columns fail because they are not there.
 */
class PreviousPerformanceColumnUiTest {
    private val bench = FakeExercises.BENCH_PRESS

    private fun previousWorkout(vararg sets: SetDto) =
        PreviousPerformanceDto("00000000-0000-4000-8000-000000000401", PerformedAt.parse("2026-12-08T08:00:00+02:00"), sets.toList())

    @Test
    fun `tst_002_tc_4_1_1 each set row has previous performance, reps and weight columns and the previous date`() = runComposeUiTest {
        // Given the user's most recent earlier workout, on 2026-12-08, has Barbell Bench Press set 1 of 5 reps × 105 kg and set 2 of 5 reps × 100 kg
        val api = FakeApi(previousWorkout(SetDto(reps = 5, weightKg = 105.0), SetDto(reps = 5, weightKg = 100.0)))

        // When they add Barbell Bench Press to a new workout
        startLogWorkoutWith(api, WindowWidth.PHONE)
        addExercise(bench)
        addSet(bench)
        addSet(bench)

        // Then each set row has three separate columns: previous performance, reps and weight
        assertThreeSeparateColumns(bench, 1)
        assertThreeSeparateColumns(bench, 2)
        // set 1 shows "5 × 105" and set 2 shows "5 × 100" in the previous-performance column
        assertPreviousShows(1, 5, 105)
        assertPreviousShows(2, 5, 100)
        // the date 2026-12-08 is shown (DES-001 §3.2: "<day> <month>")
        assertShownText("8 December")
    }

    @Test
    fun `tst_002_tc_4_2_1 rows are aligned by set number and set 4 has an empty previous-performance cell`() = runComposeUiTest {
        // Given previous performance has 3 sets and the user enters 4 sets
        val api =
            FakeApi(
                previousWorkout(SetDto(reps = 5, weightKg = 100.0), SetDto(reps = 5, weightKg = 105.0), SetDto(reps = 3, weightKg = 110.0)),
            )
        startLogWorkoutWith(api, WindowWidth.PHONE)
        addExercise("Back Squat")

        // When the sets are shown
        enterSets("Back Squat", listOf(100 to 5, 105 to 5, 110 to 3, 110 to 2))

        // Then the rows are aligned by set number
        assertRowsAlignedBySetNumber("Back Squat", 4)
        // sets 1 to 3 show their previous performance
        assertPreviousShows(1, 5, 100)
        assertPreviousShows(2, 5, 105)
        assertPreviousShows(3, 3, 110)
        // and set 4 has an empty cell in the previous-performance column
        assertEquals("", previousText(4), "the previous-performance cell of set 4 is empty")
        assertThreeSeparateColumns("Back Squat", 4)
    }

    @Test
    fun `tst_002_tc_4_3_1 an exercise never logged shows First time logging this exercise in the previous column`() = runComposeUiTest {
        // Given the user has never logged Barbell Row before the workout's date
        val api = FakeApi(previous = null)

        // When they add Barbell Row
        startLogWorkoutWith(api, WindowWidth.PHONE)
        addExercise(FakeExercises.BARBELL_ROW)
        addSet(FakeExercises.BARBELL_ROW)

        // Then the previous-performance column shows "First time logging this exercise"
        assertFirstTimeLineInPreviousColumn(FakeExercises.BARBELL_ROW)
        assertEquals("", previousText(1), "the cell of set 1 has no previous set")
    }

    @Test
    fun `tst_002_tc_4_4_1 at 360 dp the three columns of a row with 5 x 105 are fully visible without scrolling sideways`() =
        runComposeUiTest {
            // Given a phone 360 dp wide and a set row with previous performance "5 × 105"
            val api = FakeApi(previousWorkout(SetDto(reps = 5, weightKg = 105.0)))

            // When the log-workout screen is shown
            startLogWorkoutWith(api, WindowWidth.NARROW)
            addExercise(bench)
            addSet(bench)

            // Then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways
            assertPreviousShows(1, 5, 105)
            assertColumnsFullyVisible(bench, 1)
        }

    @Test
    fun `tst_002_tc_4_4_2 at 360 dp the three columns of a row with 5 x 1000 are fully visible without scrolling sideways`() =
        runComposeUiTest {
            // Given a phone 360 dp wide and a set row with previous performance "5 × 1000"
            val api = FakeApi(previousWorkout(SetDto(reps = 5, weightKg = 1000.0)))

            // When the log-workout screen is shown
            startLogWorkoutWith(api, WindowWidth.NARROW)
            addExercise(bench)
            addSet(bench)

            // Then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways
            assertPreviousShows(1, 5, 1000)
            assertColumnsFullyVisible(bench, 1)
        }
}

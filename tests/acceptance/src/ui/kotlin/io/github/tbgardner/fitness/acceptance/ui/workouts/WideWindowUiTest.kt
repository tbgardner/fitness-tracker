@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.ROW
import io.github.tbgardner.fitness.acceptance.ui.support.ResizableWindowApp
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoEmptyColumnWiderThan
import io.github.tbgardner.fitness.acceptance.ui.support.assertPickerColumnAtRight
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetsVisibleWithoutScrolling
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertWorkoutFullyInDayPanel
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.monthAndPanelSideBySide
import io.github.tbgardner.fitness.acceptance.ui.support.monthFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.numberedExercise
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutInDayPanelByAction
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.selectDay
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDayPanelText
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.acceptance.ui.support.wideWorkoutLayoutShown
import io.github.tbgardner.fitness.acceptance.ui.support.workoutWithSets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The wide window (CP-005/US-9; TST-005 TC-9.1.1, TC-9.2.1, TC-9.3.1, level ui), on the shared screens with the API faked and the
 * clock at 2026-12-25 18:05. The wide cases set the test window to 1280 × 800 dp (the web entry point's wide flag set). The words
 * are those of ARCH-005 §3.2 and D-9: the group "Day panel", the sets as "<reps> × <weight>", the field "Search exercises" of the
 * exercise picker that the wide workout screen shows at the right. Until the implementing tasks of PLAN-005 are merged these
 * tests fail because the behaviour is missing.
 */
class WideWindowUiTest {
    private val day = "2026-12-25"

    @Test
    fun `tst_005_tc_9_1_1 a workout of 2 exercises with 3 sets each is visible without scrolling in the wide layout`() = runComposeUiTest {
        // Given a browser window of 1280 × 800 px, and a workout with 2 exercises of 3 sets each
        val api = DraftApi(workouts = mutableListOf(workoutWithSets(1, day, listOf(BENCH, SQUAT))))
        val app = RestartableApp(this, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        val lifts = listOf(Lift(FakeExercises.BENCH_PRESS), Lift.BACK_SQUAT)

        // When the user opens the workout
        selectDay(day)
        openWorkoutInDayPanelByAction(FakeExercises.BENCH_PRESS)
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
        waitUntil("the sets are shown", 5_000) { onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().size >= 12 }

        // Then both exercises with all 6 sets are visible without scrolling
        val sets = assertSetsVisibleWithoutScrolling(lifts, sets = 3)
        assertEquals(6, sets.size, "the number of sets shown")
        // in the wide layout for workouts: the cards in two columns and the exercise picker at the right
        val first = sets.getValue(lifts[0] to 1)
        val second = sets.getValue(lifts[1] to 1)
        assertTrue(
            second.left >= sets.getValue(lifts[0] to 3).right - 0.5f,
            "the second exercise is in the column at the right of the first",
        )
        assertTrue(
            second.top < sets.getValue(lifts[0] to 3).bottom,
            "the two columns start at the same height (first set of each: $first, $second)",
        )
        assertTrue(wideWorkoutLayoutShown(), "the wide layout of the workout is shown")
        assertPickerColumnAtRight(sets.values)
    }

    @Test
    fun `tst_005_tc_9_2_1 the whole month and the whole workout of 5 exercises are side by side without scrolling`() = runComposeUiTest {
        // Given a browser window of 1280 × 800 px on Calendar, and a day with a workout of 5 exercises with 3 sets each
        val five = listOf(BENCH, SQUAT, ROW, numberedExercise(1), numberedExercise(2))
        val api = DraftApi(workouts = mutableListOf(workoutWithSets(1, day, five)))
        val app = RestartableApp(this, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        waitForMonth("December 2026", "2026-12")

        // When the user selects the day
        selectDay(day)
        five.forEach { waitForDayPanelText(it.second) }

        // Then the whole month and the whole workout are visible side by side without scrolling
        assertTrue(monthFullyVisible(days = 31), "the whole month is visible")
        assertTrue(monthAndPanelSideBySide(), "the month and the day panel are side by side")
        assertWorkoutFullyInDayPanel(five.map { it.second }, mapOf("10 × 60" to 5, "8 × 65" to 5, "6 × 70" to 5))
        // and no empty column beside them is wider than 80 px
        assertNoEmptyColumnWiderThan(80f)
    }

    @Test
    fun `tst_005_tc_9_3_1 making the window 400 px wide shows the phone layout and keeps the workout`() =
        resizingKeepsTheWorkout(WindowWidth.PHONE, wide = false)

    @Test
    fun `tst_005_tc_9_3_1 making the window 1023 px wide shows the phone layout and keeps the workout`() =
        resizingKeepsTheWorkout(WindowWidth.JUST_BELOW_WIDE, wide = false)

    @Test
    fun `tst_005_tc_9_3_1 making the window 1024 px wide shows the wide layout and keeps the workout`() =
        resizingKeepsTheWorkout(WindowWidth.WIDE, wide = true)

    private fun resizingKeepsTheWorkout(width: Int, wide: Boolean) = runComposeUiTest {
        // Given a new workout with Back Squat, 5 × 100, being entered in a window 1280 px wide
        val lift = Lift.BACK_SQUAT
        val api = DraftApi()
        val app = ResizableWindowApp(this, initialWidthDp = WindowWidth.WIDER)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        startWorkoutWithAnyLayout(lift)
        fill(lift, 1, "5", "100")
        assertTrue(wideWorkoutLayoutShown(), "the wide layout is used at 1280 px")

        // When the user makes the window $width px wide
        app.resizeTo(width)

        // Then the layout shown is used (${if (wide) "wide" else "phone"} layout at $width px)
        assertEquals(wide, wideWorkoutLayoutShown(), "the wide layout is shown at $width px: $wide")
        // and Back Squat, 5 × 100, is still there
        assertShownText(FakeExercises.BACK_SQUAT)
        assertEquals("5", repsOf(lift, 1), "reps of set 1 at $width px")
        assertEquals("100", weightOf(lift, 1), "weight of set 1 at $width px")
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }
}

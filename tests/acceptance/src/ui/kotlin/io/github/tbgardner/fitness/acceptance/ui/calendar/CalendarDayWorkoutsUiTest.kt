@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FORTY_EXERCISE_NAMES
import io.github.tbgardner.fitness.acceptance.ui.support.FORTY_EXERCISE_SET_TEXTS
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutGroup
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.scrollScreenToEnd
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startCalendarApp
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.acceptance.ui.support.textsInWindow
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.acceptance.ui.support.waitForWorkoutGroup
import io.github.tbgardner.fitness.acceptance.ui.support.waitForWorkoutGroupText
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.acceptance.ui.support.workoutGroupReading
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOfFortyExercises
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The sets of a selected day on the calendar (CP-005/US-7.AC-1, AC-2, US-4.AC-4; TST-005 TC-7.1.2, TC-7.1.3, TC-7.2.1, TC-4.4.1,
 * level ui), on the shared screens with the API faked and the clock at 2026-12-25 18:05, on a phone (400 dp wide, the layout of
 * US-7.AC-1 "at any width"). The words are those of ARCH-005 §3.2: the group "Workout <HH:mm>" and the text of a set. The
 * implementing task of the day's workouts is PLAN-005/TASK-23; until it is merged these tests fail because the behaviour is
 * missing.
 */
class CalendarDayWorkoutsUiTest {
    private val pullUp = Triple("weighted-pull-up", FakeExercises.PULL_UP, MuscleGroup.BACK)

    @Test
    fun `tst_005_tc_7_1_2 two workouts of one day are listed with time, exercise and set, and the one of 18 30 opens`() = runComposeUiTest {
        // Given two workouts on 2026-12-22, at 07:30 with Back Squat, 5 × 100, and at 18:30 with Barbell Bench Press, 8 × 70
        val api = FakeHistoryApi(
            workouts = mutableListOf(
                savedWorkout(
                    "00000000-0000-4000-8000-000000000701",
                    "2026-12-22T07:30:00+02:00",
                    SQUAT,
                    sets = listOf(SetDto(5, 100.0)),
                ),
                savedWorkout(
                    "00000000-0000-4000-8000-000000000702",
                    "2026-12-22T18:30:00+02:00",
                    BENCH,
                    sets = listOf(SetDto(8, 70.0)),
                ),
            ),
        )
        startCalendarApp(api, now = FixedTime.DRAFT_NOW, heightDp = 800)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-22", MuscleGroup.LEGS)

        // When the user selects the day
        openDay("2026-12-22")
        waitForWorkoutGroupText("07:30", "5 × 100")
        waitForWorkoutGroupText("18:30", "8 × 70")

        // Then both are listed, each with its own time, exercise and set
        val morning = workoutGroupReading("07:30")!!
        assertTrue(FakeExercises.BACK_SQUAT in morning, "the workout of 07:30 lists Back Squat: $morning")
        assertTrue("5 × 100" in morning, "the workout of 07:30 lists the set 5 × 100: $morning")
        assertTrue(FakeExercises.BENCH_PRESS !in morning, "the workout of 07:30 does not list Barbell Bench Press: $morning")
        val evening = workoutGroupReading("18:30")!!
        assertTrue(FakeExercises.BENCH_PRESS in evening, "the workout of 18:30 lists Barbell Bench Press: $evening")
        assertTrue("8 × 70" in evening, "the workout of 18:30 lists the set 8 × 70: $evening")
        assertTrue(FakeExercises.BACK_SQUAT !in evening, "the workout of 18:30 does not list Back Squat: $evening")

        // When the user opens the one of 18:30
        openWorkoutGroup("18:30")

        // Then the workout with Barbell Bench Press opens
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
        assertShownText(FakeExercises.BENCH_PRESS)
        assertNotShownText(FakeExercises.BACK_SQUAT)
    }

    @Test
    fun `tst_005_tc_7_1_3 a workout of 40 exercises of 3 sets each can be reached by scrolling`() = runComposeUiTest {
        // Given a workout of 2026-12-22 with 40 exercises of 3 sets each
        val api = FakeHistoryApi(workouts = mutableListOf(workoutOfFortyExercises(1, "2026-12-22")))
        startCalendarApp(api, now = FixedTime.DRAFT_NOW, widthDp = WindowWidth.PHONE, heightDp = 800)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-22", MuscleGroup.CORE)

        // When the user selects the day
        openDay("2026-12-22")
        waitUntil("the sets of the workout are loaded", 5_000) { shown(FORTY_EXERCISE_SET_TEXTS.first()) }

        // Then all 40 exercises with all their sets can be reached by scrolling
        val seen = mutableSetOf<String>()
        scrollScreenToEnd { seen += textsInWindow() }
        assertEquals(emptyList(), FORTY_EXERCISE_NAMES.filter { it !in seen }, "the exercises that scrolling never reached")
        assertEquals(emptyList(), FORTY_EXERCISE_SET_TEXTS.filter { it !in seen }, "the sets that scrolling never reached")
    }

    @Test
    fun `tst_005_tc_7_2_1 sets that cannot be loaded leave the workout listed with Back Squat and an error, and it can be opened`() =
        runComposeUiTest {
            // Given a workout of 2026-12-22 with Back Squat, whose sets cannot be loaded
            val api =
                FakeHistoryApi(
                    workouts = mutableListOf(
                        savedWorkout(
                            "00000000-0000-4000-8000-000000000703",
                            "2026-12-22T08:00:00+02:00",
                            SQUAT,
                            sets = listOf(SetDto(5, 100.0)),
                        ),
                    ),
                )
            api.failWorkoutDetails = true
            startCalendarApp(api, now = FixedTime.DRAFT_NOW, heightDp = 800)
            waitForMonth("December 2026", "2026-12")
            waitForDot("2026-12-22", MuscleGroup.LEGS)

            // When the user selects the day
            openDay("2026-12-22")

            // Then the workout is listed with Back Squat, an error message is shown (the existing load error message)
            waitForWorkoutGroup("08:00")
            assertTrue(FakeExercises.BACK_SQUAT in workoutGroupReading("08:00")!!, "the workout of 08:00 lists Back Squat")
            val message = getString(Res.string.auth_error_unexpected)
            waitUntil("the error message \"$message\" is shown", 5_000) { shown(message) }
            assertNotShownText("5 × 100")

            // and the workout can still be opened while its sets still cannot be loaded
            openWorkoutGroup("08:00")
            waitUntil("the opened workout is shown", 5_000) { shown(WorkoutTexts.DATE_TIME) }
            assertShownText(FakeExercises.BACK_SQUAT)
        }

    // ---- CP-005/US-4.AC-4: a bodyweight set with added weight 0 reads "8 reps" ----------------------------------------------

    private fun pullUpWorkout(id: Int, at: String) =
        savedWorkout("00000000-0000-4000-8000-${id.toString().padStart(12, '0')}", at, pullUp, sets = listOf(SetDto(8, 0.0)))

    @Test
    fun `tst_005_tc_4_4_1 the selected day on the calendar reads 8 reps for a Pull-Up set with added weight 0`() = runComposeUiTest {
        // Given a saved Pull-Up set of 8 reps with added weight 0
        val api = FakeHistoryApi(workouts = mutableListOf(pullUpWorkout(1, "2026-12-22T08:00:00+02:00")))
        startCalendarApp(api, now = FixedTime.DRAFT_NOW, heightDp = 800)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-22", MuscleGroup.BACK)

        // When the user looks at it on the selected day
        openDay("2026-12-22")
        waitForWorkoutGroupText("08:00", "8 reps")

        // Then it reads "8 reps", with no weight
        val reading = workoutGroupReading("08:00")!!
        assertTrue(FakeExercises.PULL_UP in reading, "the workout lists Pull-Up: $reading")
        assertTrue(reading.none { "×" in it || "kg" in it }, "no weight is shown: $reading")
    }

    @Test
    fun `tst_005_tc_4_4_1 the saved workout reads 8 reps for a Pull-Up set with added weight 0`() = runComposeUiTest {
        // Given a saved Pull-Up set of 8 reps with added weight 0
        val api = FakeHistoryApi(workouts = mutableListOf(pullUpWorkout(1, "2026-12-22T08:00:00+02:00")))
        startCalendarApp(api, now = FixedTime.DRAFT_NOW, heightDp = 800)
        waitForMonth("December 2026", "2026-12")
        waitForDot("2026-12-22", MuscleGroup.BACK)

        // When the user looks at the saved workout
        openDay("2026-12-22")
        openWorkoutGroup("08:00")
        val lift = Lift.PULL_UP
        waitForField(lift.reps(1))

        // Then (TST-005 v2) the reps field of set 1 holds 8 and its added-weight field holds 0; no "8 × 0" and no "× <weight>" text is shown
        assertEquals("8", repsOf(lift, 1), "the reps of set 1")
        assertEquals("0", weightOf(lift, 1), "the added weight of set 1")
        assertNotShownText("8 × 0")
        assertNotShownText("×")
    }

    @Test
    fun `tst_005_tc_4_4_1 previous performance in a new workout reads 8 reps for a Pull-Up set with added weight 0`() = runComposeUiTest {
        // Given a saved Pull-Up set of 8 reps with added weight 0, in the user's latest earlier workout
        val api = FakeHistoryApi(workouts = mutableListOf(pullUpWorkout(1, "2026-12-01T08:00:00+02:00")), derivePrevious = true)
        startCalendarApp(api, now = FixedTime.DRAFT_NOW, heightDp = 800)
        waitForMonth("December 2026", "2026-12")

        // When the user adds Pull-Up to a new workout and looks at the previous performance
        startWorkoutWith(Lift.PULL_UP, sets = 1)
        val label = ExerciseTexts.previousOfSet(1)
        waitUntil("the previous performance of set 1 is shown", 5_000) {
            runCatching { textOfLabelled(label) }.getOrDefault("").isNotEmpty()
        }

        // Then it reads "8 reps", with no weight
        assertEquals("8 reps", textOfLabelled(label), "previous performance of set 1")
    }
}

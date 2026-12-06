@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeWorkoutApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedClock
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertEntryCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.assertFieldShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShownAs
import io.github.tbgardner.fitness.acceptance.ui.support.assertOnWorkoutScreen
import io.github.tbgardner.fitness.acceptance.ui.support.enterSet
import io.github.tbgardner.fitness.acceptance.ui.support.entryCount
import io.github.tbgardner.fitness.acceptance.ui.support.messageCount
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startLoggedInApp
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Log a workout (SPEC-001/US-4.AC-2, AC-5, AC-6, AC-7, AC-10, AC-11), on the shared screens with the Cognito client and the API
 * faked (TST-001 levels: ui). The labels of the screen are in WorkoutTexts (PLAN-001/TASK-20 Q-TASK-20-1). The implementing task
 * is PLAN-001/TASK-41; until it is merged these tests fail because the screen is missing.
 */
class LogWorkoutUiTest {
    @Test
    fun `tc_4_2_1 a new workout is dated now in the user's time zone`() = runComposeUiTest {
        // Given device time zone UTC+2 and current time 18:30 local (16:30 UTC on 2026-11-19)
        val api = FakeWorkoutApi()
        val clock = FixedClock(now = Instant.parse("2026-11-19T16:30:00Z"))
        startLoggedInApp(api, clock)

        // When the user starts a new workout
        startNewWorkout()

        // Then its date/time is today, 18:30: what the screen offers is what is stored when the user saves it unchanged.
        // The Spec gives no display format, so the date/time is read from the workout the API receives (performedAt,
        // DES-001 D-8), not from the text of the field (PLAN-001/REV-TASK-20-r1 F-2).
        val bench = FakeExercises.BENCH_PRESS
        addExercise(bench)
        addSet(bench)
        enterSet(bench, 1, 10, "60")
        saveWorkout()
        waitUntil("the workout reached the API", 5_000) { api.createdWorkouts.isNotEmpty() }
        val performedAt = api.createdWorkouts.single().performedAt
        assertEquals("2026-11-19", performedAt.localDate.toString(), "the date is today")
        assertEquals("18:30", performedAt.dateTime.time.toString().take(5), "the time is 18:30")
        assertEquals(2 * 3600, performedAt.offset.totalSeconds, "the offset is the device's, UTC+2")
    }

    @Test
    fun `tc_4_5_1 saving a workout with no exercises or an exercise with no sets is blocked`() = runComposeUiTest {
        // Given a new workout
        val api = FakeWorkoutApi()
        startLoggedInApp(api)
        startNewWorkout()

        // When the user saves (a) with no exercises
        val missingExerciseBefore = messageCount("exercise")
        saveWorkout()

        // Then saving is blocked with a message naming what is missing: an exercise
        assertTrue(messageCount("exercise") > missingExerciseBefore, "(a) a message names the missing exercise")
        assertEquals(0, api.createCalls, "(a) nothing was sent to the API")
        assertOnWorkoutScreen()

        // When the user saves (b) with one exercise that has no sets
        addExercise(FakeExercises.BENCH_PRESS)
        val missingSetBefore = messageCount("set")
        saveWorkout()

        // Then saving is blocked with a message naming what is missing: a set
        assertTrue(messageCount("set") > missingSetBefore, "(b) a message names the missing set")
        assertEquals(0, api.createCalls, "(b) nothing was sent to the API")
        assertOnWorkoutScreen()
    }

    @Test
    fun `tc_4_6_1 adding an exercise already in the workout opens the existing entry`() = runComposeUiTest {
        // Given a workout containing Barbell Bench Press with 2 sets
        val api = FakeWorkoutApi()
        startLoggedInApp(api)
        startNewWorkout()
        val bench = FakeExercises.BENCH_PRESS
        addExercise(bench)
        addSet(bench)
        enterSet(bench, 1, 10, "60")
        addSet(bench)
        enterSet(bench, 2, 8, "65")

        // When the user adds Barbell Bench Press again
        addExercise(bench)

        // Then there is still one Barbell Bench Press entry and it is opened for adding a third set
        assertEntryCountOf(bench, 1)
        assertEquals("10", valueOf(WorkoutTexts.reps(bench, 1)), "set 1 is still in the entry")
        assertEquals("8", valueOf(WorkoutTexts.reps(bench, 2)), "set 2 is still in the entry")
        assertFieldShown(WorkoutTexts.SEARCH_EXERCISES, shown = false) // the picker is closed
        // the entry is open for a third set: adding one works there, in the same single entry
        addSet(bench)
        assertFieldShown(WorkoutTexts.reps(bench, 3))
        assertEntryCountOf(bench, 1)
    }

    @Test
    fun `tc_4_7_1 a save without a connection reports the error and keeps everything entered`() = runComposeUiTest {
        // Given a workout with 3 exercises entered and no connection
        val api = FakeWorkoutApi()
        startLoggedInApp(api)
        startNewWorkout()
        val entered =
            listOf(
                Triple(FakeExercises.BENCH_PRESS, 10, "60"),
                Triple(FakeExercises.BARBELL_ROW, 8, "50"),
                Triple(FakeExercises.BACK_SQUAT, 5, "100"),
            )
        entered.forEach { (exercise, reps, weight) ->
            addExercise(exercise)
            addSet(exercise)
            enterSet(exercise, 1, reps, weight)
            addSet(exercise)
            enterSet(exercise, 2, reps - 1, weight)
        }
        api.offline = true

        // When the user saves
        val before = messageCount("not saved")
        saveWorkout()
        waitForIdle()

        // Then an error says it was not saved
        assertTrue(messageCount("not saved") > before, "an error says the workout was not saved")
        // and all 3 exercises and their sets are still on screen
        assertOnWorkoutScreen()
        entered.forEach { (exercise, reps, weight) ->
            assertEntryCountOf(exercise, 1)
            assertEquals(reps.toString(), valueOf(WorkoutTexts.reps(exercise, 1)), "$exercise set 1 reps")
            assertEquals(weight, valueOf(WorkoutTexts.weight(exercise, 1)), "$exercise set 1 weight")
            assertEquals((reps - 1).toString(), valueOf(WorkoutTexts.reps(exercise, 2)), "$exercise set 2 reps")
            assertEquals(weight, valueOf(WorkoutTexts.weight(exercise, 2)), "$exercise set 2 weight")
        }
    }

    @Test
    fun `tc_4_10_1 a 41st exercise is not added`() = runComposeUiTest {
        // Given a workout with 40 exercises
        val api = FakeWorkoutApi()
        startLoggedInApp(api)
        startNewWorkout()
        (1..40).forEach { addExercise(FakeExercises.numbered(it)) }
        val all41 = (1..41).map { FakeExercises.numbered(it) }
        assertEquals(40, entryCount(all41.take(40)), "the workout has 40 exercises")

        // When the user tries to add a 41st
        addExercise(FakeExercises.numbered(41))

        // Then it is not added and "A workout can have at most 40 exercises" is shown
        assertMessageShownAs(WorkoutTexts.TOO_MANY_EXERCISES)
        assertEquals(40, entryCount(all41), "the 41st exercise was not added")
        assertFieldShown(WorkoutTexts.reps(FakeExercises.numbered(41), 1), shown = false)
    }

    @Test
    fun `tc_4_11_1 a 51st set is not added`() = runComposeUiTest {
        // Given a workout exercise with 50 sets
        val api = FakeWorkoutApi()
        startLoggedInApp(api)
        startNewWorkout()
        val bench = FakeExercises.BENCH_PRESS
        addExercise(bench)
        repeat(50) { addSet(bench) }
        assertFieldShown(WorkoutTexts.reps(bench, 50))

        // When the user tries to add a 51st set
        addSet(bench)

        // Then it is not added and "An exercise can have at most 50 sets" is shown
        assertMessageShownAs(WorkoutTexts.TOO_MANY_SETS)
        assertFieldShown(WorkoutTexts.reps(bench, 51), shown = false)
        assertFieldShown(WorkoutTexts.weight(bench, 51), shown = false)
    }
}

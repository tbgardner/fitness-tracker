package io.github.tbgardner.fitness.acceptance.workouts

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SQUAT = "back-squat"
private const val BENCH = "barbell-bench-press"
private const val HIP_THRUST = "hip-thrust"

private fun at(text: String) = PerformedAt.parse(text)

private fun workout(performedAt: String, vararg exercises: WorkoutExerciseInputDto) = WorkoutInputDto(at(performedAt), exercises.toList())

private fun sets(vararg repsAndWeight: Pair<Int, Double>) = repsAndWeight.map { SetDto(it.first, it.second) }

/** Logging a workout over the HTTP API (SPEC-001/US-4, US-5; DES-001.openapi.yaml createWorkout, getWorkout, listWorkouts). */
class LogWorkoutTest {
    @Test
    fun tc_4_3_1_setsAreShownInTheOrderTheyWereEntered() = apiTest {
        // Given a workout saved with squat sets 100 × 5, 105 × 5, 110 × 3 in that order
        val saved = api.createWorkout(
            workout("2026-06-01T10:00:00Z", WorkoutExerciseInputDto(SQUAT, sets(5 to 100.0, 5 to 105.0, 3 to 110.0))),
        )

        // When the workout is reopened
        val reopened = api.getWorkout(saved.id)

        // Then the sets are shown as set 1: 100 × 5, set 2: 105 × 5, set 3: 110 × 3
        assertEquals(1, reopened.exercises.size, "one exercise")
        assertEquals(SQUAT, reopened.exercises.single().exerciseId)
        assertEquals(
            listOf(SetDto(5, 100.0), SetDto(5, 105.0), SetDto(3, 110.0)),
            reopened.exercises.single().sets,
            "set 1, set 2 and set 3 in the order they were entered",
        )
    }

    @Test
    fun tc_4_4_3_aSetOf101RepsIsRejectedAndNotStored() = apiTest {
        // Given a client that skips its own validation
        val day = LocalDate(2026, 6, 2)

        // When it sends a workout with a set of 101 reps
        expectRejected(422, "a set of 101 reps") {
            api.createWorkout(workout("2026-06-02T10:00:00Z", WorkoutExerciseInputDto(SQUAT, sets(101 to 100.0))))
        }

        // Then the workout is rejected and not stored
        assertEquals(emptyList(), api.listWorkouts(day, day), "no workout is stored")
    }

    @Test
    fun tc_4_6_2_aWorkoutListingTheSameExerciseTwiceIsRejectedAndNotStored() = apiTest {
        // Given a client that skips its own validation
        val day = LocalDate(2026, 6, 3)

        // When it sends a workout listing Barbell Bench Press twice
        expectRejected(422, "Barbell Bench Press twice") {
            api.createWorkout(
                workout(
                    "2026-06-03T10:00:00Z",
                    WorkoutExerciseInputDto(BENCH, sets(5 to 60.0)),
                    WorkoutExerciseInputDto(BENCH, sets(5 to 65.0)),
                ),
            )
        }

        // Then the workout is rejected and not stored
        assertEquals(emptyList(), api.listWorkouts(day, day), "no workout is stored")
    }

    @Test
    fun tc_4_8_1_aWorkoutInThePastIsStoredAndOnTheCalendarOnThatDate() = apiTest {
        // Given current date 10 March 2027: the dev API's clock can't be set by a test. Open question Q-TASK-18-1 asks how this given is met;
        // until it is answered the test runs on the real clock, with a workout date in the past.
        val day = LocalDate(2025, 1, 15)

        // When the user saves a workout dated 15 January 2025, 10:00
        val saved = api.createWorkout(workout("2025-01-15T10:00:00Z", WorkoutExerciseInputDto(SQUAT, sets(5 to 100.0))))

        // Then it is stored and appears on the calendar on 15 January 2025
        assertEquals(day, saved.localDate, "the workout's local date")
        assertEquals(day, api.getWorkout(saved.id).localDate, "it is stored")
        assertEquals(listOf(saved.id), api.listWorkouts(day, day).map { it.id }, "it appears on the calendar on 15 January 2025")
    }

    @Test
    fun tc_4_10_2_aWorkoutWithExactly40ExercisesIsStored() = apiTest {
        // Given a workout with exactly 40 exercises, one set each
        val ids = api.listExercises().filter { it.source == ExerciseSource.CATALOGUE }.map { it.id }.take(40)
        assertEquals(40, ids.size, "given: the catalogue offers at least 40 exercises")
        val input = workout("2026-06-04T10:00:00Z", *ids.map { WorkoutExerciseInputDto(it, sets(5 to 50.0)) }.toTypedArray())

        // When it is saved
        val saved = api.createWorkout(input)

        // Then it is stored
        val stored = api.getWorkout(saved.id)
        assertEquals(ids, stored.exercises.map { it.exerciseId }, "all 40 exercises are stored")
        assertTrue(stored.exercises.all { it.sets.size == 1 }, "one set each")
    }

    @Test
    fun tc_4_11_2_anExerciseWithExactly50SetsIsStored() = apiTest {
        // Given a workout with one exercise that has exactly 50 sets
        val fifty = List(50) { SetDto(5, 50.0 + it) }
        val input = WorkoutInputDto(at("2026-06-05T10:00:00Z"), listOf(WorkoutExerciseInputDto(SQUAT, fifty)))

        // When it is saved
        val saved = api.createWorkout(input)

        // Then it is stored
        assertEquals(fifty, api.getWorkout(saved.id).exercises.single().sets, "all 50 sets are stored")
    }

    @Test
    fun tc_5_3_1_hipThrustNeverLoggedHasNoPreviousPerformance() = apiTest {
        // Given the user has never logged Hip Thrust
        val before = at("2026-06-06T10:00:00Z")

        // When they add Hip Thrust to a workout
        val result = api.getPreviousPerformance(HIP_THRUST, before)

        // Then the previous-performance column shows "First time logging this exercise" (the text is a UI string: the API's answer is none)
        assertNull(result.previous, "no previous performance")
    }

    @Test
    fun tc_5_3_2_hipThrustLoggedOnlyLaterHasNoPreviousPerformance() = apiTest {
        // Given Hip Thrust logged only on 1 March
        api.createWorkout(workout("2026-03-01T10:00:00Z", WorkoutExerciseInputDto(HIP_THRUST, sets(8 to 80.0))))
        val february = api.createWorkout(workout("2026-02-01T10:00:00Z", WorkoutExerciseInputDto(SQUAT, sets(5 to 100.0))))

        // When the user edits a workout dated 1 February and adds Hip Thrust
        val result = api.getPreviousPerformance(HIP_THRUST, february.performedAt, excludeWorkoutId = february.id)

        // Then the previous-performance column shows "First time logging this exercise"
        assertNull(result.previous, "no previous performance before 1 February")
    }
}

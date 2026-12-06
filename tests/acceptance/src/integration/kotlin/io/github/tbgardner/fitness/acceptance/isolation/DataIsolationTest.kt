package io.github.tbgardner.fitness.acceptance.isolation

import io.github.tbgardner.fitness.acceptance.support.ApiUser
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.asOtherUser
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.acceptance.support.log
import io.github.tbgardner.fitness.acceptance.support.workoutInput
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SQUAT = "back-squat"
private const val WORKED_AT = "2025-03-10T10:00:00Z"
private val WORKED_ON = LocalDate(2025, 3, 10)

/** Data isolation between users (SPEC-001/US-2.AC-4, SPEC-001/US-7.AC-2), through the HTTP API of DES-001.openapi.yaml. */
class DataIsolationTest {
    /** Runs [block] with user A (the test's own user) and user B, who has already logged workout W. */
    private fun withAAndBWorkout(block: suspend (a: ApiUser, b: ApiUser, w: io.github.tbgardner.fitness.shared.api.WorkoutDto) -> Unit) =
        apiTest("user.a@example.com") {
            val a = this
            asOtherUser("user.b@example.com") {
                val w = log(WORKED_AT, exerciseInput(SQUAT, 5 to 100.0))
                block(a, this, w)
            }
        }

    @Test
    fun tc_2_4_1_otherUsersWorkoutIsNotFound() = withAAndBWorkout { a, _, w ->
        // Given user A is logged in; user B has workout W
        // When A requests W
        val e = expectRejected(404, "A requests W") { a.api.getWorkout(w.id) }

        // Then the response is not found and contains none of B's data
        assertEquals(ErrorCode.NOT_FOUND, e.error?.code)
        val text = e.error?.message.orEmpty() + e.message.orEmpty()
        assertFalse(text.contains(w.id), "the answer names W")
        assertFalse(text.contains(SQUAT), "the answer names B's exercise")
    }

    @Test
    fun tc_2_4_2_otherUsersWorkoutCannotBeChangedOrDeleted() = withAAndBWorkout { a, b, w ->
        // Given user A is logged in; user B has workout W
        // When A tries to change W and then to delete W
        val change = workoutInput("2025-03-11T10:00:00Z", exerciseInput(SQUAT, 1 to 20.0))

        // Then both requests return not found
        val updated = expectRejected(404, "A changes W") { a.api.updateWorkout(w.id, change) }
        assertEquals(ErrorCode.NOT_FOUND, updated.error?.code)
        val deleted = expectRejected(404, "A deletes W") { a.api.deleteWorkout(w.id) }
        assertEquals(ErrorCode.NOT_FOUND, deleted.error?.code)

        // And W is unchanged for B
        assertEquals(w, b.api.getWorkout(w.id), "W is unchanged for B")
    }

    @Test
    fun tc_2_4_3_otherUsersDataIsNotListed() = withAAndBWorkout { a, b, w ->
        // Given user A is logged in; user B has logged workouts, and a custom exercise
        val custom = b.create("Landmine Press", "shoulders")
        b.log("2025-03-10T12:00:00Z", exerciseInput(custom.id, 8 to 40.0))
        assertTrue(b.api.listPersonalRecords().isNotEmpty(), "given: B has PRs")

        // When A lists workouts, PRs and exercises
        val workouts = a.api.listWorkouts(WORKED_ON, WORKED_ON)
        val records = a.api.listPersonalRecords()
        val exercises = a.api.listExercises()

        // Then none of B's workouts, PRs or custom exercises appear
        assertTrue(workouts.isEmpty(), "A's workouts of that day: $workouts")
        assertFalse(workouts.any { it.id == w.id })
        assertTrue(records.isEmpty(), "A's PRs: $records")
        assertTrue(exercises.none { it.source == ExerciseSource.CUSTOM }, "A's custom exercises")
        assertFalse(exercises.any { it.id == custom.id || it.name == "Landmine Press" })
    }

    @Test
    fun tc_7_2_1_otherUsersCustomExerciseIsNotListedOrFound() = apiTest("user.a@example.com") {
        // Given user A created Landmine Press
        val landmine = create("Landmine Press", "shoulders")

        asOtherUser("user.b@example.com") {
            // When user B lists exercises and requests previous performance for A's Landmine Press id
            val listed = api.listExercises()
            val e = expectRejected(404, "B requests previous performance") {
                api.getPreviousPerformance(landmine.id, PerformedAt.parse(WORKED_AT))
            }

            // Then Landmine Press is not listed and the request returns not found
            assertTrue(listed.none { it.id == landmine.id || it.name == "Landmine Press" }, "B's exercise list")
            assertEquals(ErrorCode.NOT_FOUND, e.error?.code)
        }
    }
}

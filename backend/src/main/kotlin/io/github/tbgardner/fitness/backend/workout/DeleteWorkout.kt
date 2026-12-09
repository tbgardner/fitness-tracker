package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.Operation

/** How often the deletion is tried again when another request changed the workout in between. */
private const val ATTEMPTS = 3

/**
 * `deleteWorkout` — DELETE /workouts/{workoutId} (DES-001 AP-2, AP-3, D-6): deletes the caller's workout and its performance
 * items in one transaction, so calendar, PRs and previous performance no longer show it (SPEC-001/US-11.AC-1, BR-9). Another
 * user's workout is not found (SPEC-001/US-2.AC-4).
 */
class DeleteWorkout(private val workouts: WorkoutStore) {
    fun operation() = Operation("deleteWorkout", "DELETE /workouts/{workoutId}") { request ->
        val userId = request.caller.userId
        val id = workoutIdOf(request)
        repeat(ATTEMPTS) {
            val previous = workouts.find(userId, id) ?: throw ApiError.notFound()
            if (workouts.delete(userId, previous) == ChangeResult.DONE) return@Operation ApiResponse(204, "")
        }
        error("the workout was changed by other requests in every attempt")
    }
}

package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.ApiRequest
import io.github.tbgardner.fitness.backend.api.Operation

/** The form of the ids createWorkout gives out (`format: uuid`). */
private val WORKOUT_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/** The `workoutId` of the path. Anything else can't be a stored id, and a very long one would not even be a valid key. */
internal fun workoutIdOf(request: ApiRequest): String =
    request.pathParameters["workoutId"]?.takeIf(WORKOUT_ID::matches) ?: throw ApiError.notFound()

/**
 * `getWorkout` — GET /workouts/{workoutId} (DES-001 AP-2). The key holds the caller's user id, so another user's workout is not
 * found, exactly like one that does not exist (§8 NFR-2, SPEC-001/US-2.AC-4).
 */
class GetWorkout(private val visibleExercises: VisibleExercises, private val workouts: WorkoutStore) {
    fun operation() = Operation("getWorkout", "GET /workouts/{workoutId}") { request ->
        val userId = request.caller.userId
        val (workout, setTimes) = workouts.findTimed(userId, workoutIdOf(request)) ?: throw ApiError.notFound()
        val ids = workout.exercises.map { it.exerciseId }
        val exercises = visibleExercises.find(userId, ids)
        // Only while account deletion sweeps the user's data can a custom exercise be gone before the workout that uses it.
        if (!exercises.keys.containsAll(ids)) throw ApiError.notFound()
        workoutResponse(200, workout, exercises, setTimes)
    }
}

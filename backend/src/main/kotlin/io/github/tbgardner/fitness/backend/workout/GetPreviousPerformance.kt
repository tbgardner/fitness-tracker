package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.PerformedAt

/**
 * `getPreviousPerformance` — GET /exercises/{exerciseId}/previous-performance (SPEC-001/BR-3, DES-001 AP-4). An exercise the
 * caller can't see is not found: another user's custom exercise is answered like one that does not exist (§8 NFR-2).
 *
 * The contract declares no answer for a missing or unreadable `before`, so it is an unexpected failure, which the router
 * answers (PLAN-001/TASK-40 Q-TASK-40-1).
 */
class GetPreviousPerformance(private val visibleExercises: VisibleExercises, private val workouts: WorkoutStore) {
    fun operation() = Operation("getPreviousPerformance", "GET /exercises/{exerciseId}/previous-performance") { request ->
        val userId = request.caller.userId
        val exerciseId = request.pathParameters["exerciseId"] ?: throw ApiError.notFound()
        if (exerciseId !in visibleExercises.find(userId, listOf(exerciseId))) throw ApiError.notFound()
        val before = PerformedAt.parse(requireNotNull(request.queryParameters["before"]) { "no before" })
        val previous = workouts.previousPerformance(userId, exerciseId, before, request.queryParameters["excludeWorkoutId"])
        val result =
            previous?.let { item ->
                PreviousPerformanceDto(item.workoutId, item.performedAt, item.sets.map { SetDto(it.reps, it.weightKg) })
            }
        jsonResponse(200, PreviousPerformanceResultDto.serializer(), PreviousPerformanceResultDto(result))
    }
}

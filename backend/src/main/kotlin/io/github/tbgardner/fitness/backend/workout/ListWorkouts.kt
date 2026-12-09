package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.builtins.ListSerializer

/** `to` is at most this many days after `from` (DES-001.openapi.yaml, listWorkouts). */
private const val MAX_RANGE_DAYS = 62

private const val INVALID_INPUT_MESSAGE = "Invalid input"

/**
 * `listWorkouts` — GET /workouts?from&to (DES-001 AP-1, D-8): the caller's workouts whose local date is in [from, to], both
 * inclusive, as summaries ordered by the UTC instant of `performedAt`. The key holds the caller's user id (§8 NFR-2). Each
 * summary carries the workout's main muscle groups in the dot order of SPEC-001/BR-5 (SPEC-001/US-8.AC-1).
 */
class ListWorkouts(private val visibleExercises: VisibleExercises, private val workouts: WorkoutStore) {
    fun operation() = Operation("listWorkouts", "GET /workouts") { request ->
        val userId = request.caller.userId
        val from = dateOf(request.queryParameters["from"], "from")
        val to = dateOf(request.queryParameters["to"], "to")
        if (to < from || to > from.plus(DatePeriod(days = MAX_RANGE_DAYS))) {
            throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "to")
        }
        val found = workouts.listByLocalDate(userId, from, to).sortedBy { it.performedAt.instant }
        val names = visibleExercises.find(userId, found.flatMap { w -> w.exercises.map { it.exerciseId } }.distinct())
        val summaries =
            found.map { workout ->
                WorkoutSummaryDto(
                    id = workout.id,
                    performedAt = workout.performedAt,
                    localDate = workout.localDate,
                    mainMuscleGroups = workout.mainMuscleGroups,
                    // A custom exercise can be gone only while account deletion sweeps the user's data.
                    exerciseNames = workout.exercises.mapNotNull { names[it.exerciseId]?.name },
                )
            }
        jsonResponse(200, ListSerializer(WorkoutSummaryDto.serializer()), summaries)
    }

    private fun dateOf(value: String?, field: String): LocalDate = try {
        LocalDate.parse(requireNotNull(value))
    } catch (e: IllegalArgumentException) {
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, field)
    }
}

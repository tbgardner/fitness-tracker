package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.calculation.personalRecords
import kotlinx.serialization.builtins.ListSerializer

/**
 * `listPersonalRecords` — GET /personal-records (DES-001 AP-5, D-6): one PR per exercise with at least one logged set, computed
 * on every request from all the caller's performance items with the shared module (SPEC-001/BR-1, BR-2, BR-9). The key holds the
 * caller's user id (§8 NFR-2). The entries are ordered by exercise name, so the answer is the same for the same data.
 */
class ListPersonalRecords(private val visibleExercises: VisibleExercises, private val workouts: WorkoutStore) {
    fun operation() = Operation("listPersonalRecords", "GET /personal-records") { request ->
        val userId = request.caller.userId
        val records = personalRecords(workouts.performanceItems(userId))
        val exercises = visibleExercises.find(userId, records.keys)
        val entries =
            records.values.mapNotNull { record ->
                // A custom exercise can be gone only while account deletion sweeps the user's data.
                val exercise = exercises[record.exerciseId] ?: return@mapNotNull null
                PersonalRecordDto(
                    exerciseId = exercise.id,
                    exerciseName = exercise.name,
                    mainMuscleGroup = exercise.mainMuscleGroup,
                    reps = record.set.reps,
                    weightKg = record.set.weightKg,
                    setScore = record.setScore,
                    workoutId = record.workoutId,
                    performedAt = record.performedAt,
                    setNumber = record.setNumber,
                )
            }
        jsonResponse(200, ListSerializer(PersonalRecordDto.serializer()), entries.sortedBy { it.exerciseName })
    }
}

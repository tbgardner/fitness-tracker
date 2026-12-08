package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.ExerciseStore
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.Workout

/** The exercises a user can log: the catalogue's and their own custom ones (SPEC-001/BR-6). */
class VisibleExercises(catalogue: Catalogue, private val exercises: ExerciseStore) {
    private val predefined = catalogue.exercises.associateBy { it.id }

    /** Those of [ids] that [userId] can see, by id. The user's own are read only when an id is not in the catalogue. */
    fun find(userId: String, ids: Collection<String>): Map<String, Exercise> {
        val custom = if (ids.all { it in predefined }) emptyMap() else exercises.list(userId).associateBy { it.id }
        return ids.mapNotNull { id -> (predefined[id] ?: custom[id])?.let { id to it } }.toMap()
    }
}

/** The schema `Workout`: each exercise with the name and main muscle group it has now ([exercises], by id). */
internal fun workoutResponse(status: Int, workout: Workout, exercises: Map<String, Exercise>): ApiResponse = jsonResponse(
    status,
    WorkoutDto.serializer(),
    WorkoutDto(
        id = workout.id,
        performedAt = workout.performedAt,
        localDate = workout.localDate,
        exercises = workout.exercises.map { logged ->
            val exercise = exercises.getValue(logged.exerciseId)
            WorkoutExerciseDto(logged.exerciseId, logged.sets.map { SetDto(it.reps, it.weightKg) }, exercise.name, exercise.mainMuscleGroup)
        },
        createdAt = workout.createdAt,
        updatedAt = workout.updatedAt,
    ),
)

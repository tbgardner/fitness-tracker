package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.ExerciseStore
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.Workout

/** The exercises a user can log: the catalogue's and their own custom ones (SPEC-001/BR-6). */
class VisibleExercises(catalogue: Catalogue, private val exercises: ExerciseStore) {
    private val predefined = catalogue.exercises.associateBy { it.id }

    /** The exercises of the workout that are bodyweight exercises (CP-005/BR-2, ARCH-005 D-3): only the catalogue's can be. */
    fun bodyweightIdsOf(input: WorkoutInputDto): Set<String> = input.exercises.map { it.exerciseId }.filterTo(mutableSetOf()) {
        predefined[it]?.bodyweight ==
            true
    }

    /** Those of [ids] that [userId] can see, by id. The user's own are read only when an id is not in the catalogue. */
    fun find(userId: String, ids: Collection<String>): Map<String, Exercise> {
        val custom = if (ids.all { it in predefined }) emptyMap() else exercises.list(userId).associateBy { it.id }
        return ids.mapNotNull { id -> (predefined[id] ?: custom[id])?.let { id to it } }.toMap()
    }
}

/** The schema `Workout`: each exercise with the name and main muscle group it has now ([exercises], by id). */
internal fun workoutResponse(
    status: Int,
    workout: Workout,
    exercises: Map<String, Exercise>,
    setTimes: SetTimes = emptyList(),
): ApiResponse = jsonResponse(
    status,
    WorkoutDto.serializer(),
    WorkoutDto(
        id = workout.id,
        performedAt = workout.performedAt,
        localDate = workout.localDate,
        exercises = workout.exercises.mapIndexed { e, logged ->
            val exercise = exercises.getValue(logged.exerciseId)
            WorkoutExerciseDto(
                logged.exerciseId,
                logged.sets.mapIndexed { s, it ->
                    SetDto(it.reps, it.weightKg, it.drop, setTimes.timeOf(e, s))
                },
                exercise.name,
                exercise.mainMuscleGroup,
                exercise.bodyweight,
            )
        },
        createdAt = workout.createdAt,
        updatedAt = workout.updatedAt,
    ),
)

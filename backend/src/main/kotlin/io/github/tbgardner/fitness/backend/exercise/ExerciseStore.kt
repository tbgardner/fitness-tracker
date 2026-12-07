package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.MuscleGroup

/** How a create of a custom exercise ended. Only [CREATED] stores anything. */
enum class CreateResult { CREATED, NO_PROFILE, NAME_TAKEN }

interface ExerciseStore {
    /** The custom exercises of [userId] (DES-001 AP-6). */
    fun list(userId: String): List<Exercise>

    /**
     * Stores [exercise] and locks [nameKey] in one transaction, which also checks that the user's profile exists (DES-001 AP-7,
     * §9 "Deleted accounts").
     */
    fun create(userId: String, exercise: Exercise, nameKey: String): CreateResult
}

/** The name of a muscle group in the catalogue file and in the table: its name in the API. */
internal val MuscleGroup.storedName: String get() = name.lowercase()

internal fun muscleGroupOf(storedName: String): MuscleGroup = MuscleGroup.entries.single { it.storedName == storedName }

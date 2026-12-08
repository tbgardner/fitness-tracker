package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.shared.model.Workout

interface WorkoutStore {
    /** The workout [workoutId] of [userId] (DES-001 AP-2), or null if that user has none with this id. */
    fun find(userId: String, workoutId: String): Workout?

    /**
     * Stores [workout] and one performance item per exercise (DES-001 D-6, AP-3) in one transaction, which also checks that the
     * user's profile exists (§9 "Deleted accounts"). False when there is no profile; nothing is stored in that case.
     */
    fun create(userId: String, workout: Workout): Boolean
}

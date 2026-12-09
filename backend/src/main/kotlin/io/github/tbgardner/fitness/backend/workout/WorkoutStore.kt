package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import kotlinx.datetime.LocalDate

interface WorkoutStore {
    /** The workout [workoutId] of [userId] (DES-001 AP-2), or null if that user has none with this id. */
    fun find(userId: String, workoutId: String): Workout?

    /** The workouts of [userId] whose local date is in [from]..[to], both inclusive (DES-001 AP-1), in no particular order. */
    fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout>

    /**
     * Stores [workout] and one performance item per exercise (DES-001 D-6, AP-3) in one transaction, which also checks that the
     * user's profile exists (§9 "Deleted accounts"). False when there is no profile; nothing is stored in that case.
     */
    fun create(userId: String, workout: Workout): Boolean

    /**
     * The previous performance of [exerciseId] for [userId] (SPEC-001/BR-3, DES-001 AP-4): the performance item of the latest
     * workout performed before [before] that is not [excludeWorkoutId], or null if there is none.
     */
    fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?): PerformanceItem?

    /** Every performance item of [userId] (DES-001 AP-5), in no particular order. */
    fun performanceItems(userId: String): List<PerformanceItem>
}

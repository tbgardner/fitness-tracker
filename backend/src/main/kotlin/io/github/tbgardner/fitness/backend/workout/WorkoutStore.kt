package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import kotlinx.datetime.LocalDate

/** The outcome of a transaction that changes an existing workout. */
enum class ChangeResult {
    DONE,

    /** The user has no profile (update only): nothing is stored. */
    NO_PROFILE,

    /** The stored workout is no longer the one that was read (changed or deleted since): nothing is stored. */
    CHANGED,
}

/** The outcome of a transaction that creates a workout. */
enum class WorkoutCreateResult {
    DONE,

    /** The user has no profile: nothing is stored. */
    NO_PROFILE,

    /** The user already has a workout with this id (ARCH-005 D-1): nothing is stored. */
    EXISTS,
}

interface WorkoutStore {
    /** The workout [workoutId] of [userId] (DES-001 AP-2), or null if that user has none with this id. */
    fun find(userId: String, workoutId: String): Workout?

    /** The workouts of [userId] whose local date is in [from]..[to], both inclusive (DES-001 AP-1), in no particular order. */
    fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout>

    /**
     * Stores [workout] and one performance item per exercise (DES-001 D-6, AP-3) in one transaction, which also checks that the
     * user's profile exists (§9 "Deleted accounts"). False when nothing is stored: there is no profile (or, for a store that checks
     * it, the id exists).
     */
    fun create(userId: String, workout: Workout): Boolean

    /**
     * Like [create], but only when the user has no workout with this id (ARCH-005 D-1, AP-1); [WorkoutCreateResult.EXISTS] otherwise.
     * The default looks first and then creates; a store that can do it in one transaction overrides it.
     */
    fun createOnce(userId: String, workout: Workout): WorkoutCreateResult = when {
        find(userId, workout.id) != null -> WorkoutCreateResult.EXISTS
        create(userId, workout) -> WorkoutCreateResult.DONE
        else -> WorkoutCreateResult.NO_PROFILE
    }

    /**
     * Replaces [previous] by [updated] (same id) in one transaction (DES-001 D-6, AP-3): the workout item, the performance items of
     * [previous] that [updated] does not overwrite are deleted, and those of [updated] are put. Also checks that the user's
     * profile exists (§9 "Deleted accounts") and that the stored workout is still [previous].
     */
    fun update(userId: String, previous: Workout, updated: Workout): ChangeResult

    /**
     * Deletes [previous] and its performance items in one transaction (DES-001 D-6, AP-3), if the stored workout is still
     * [previous]. [ChangeResult.NO_PROFILE] is never the result: the deletion needs no profile.
     */
    fun delete(userId: String, previous: Workout): ChangeResult

    /**
     * The previous performance of [exerciseId] for [userId] (SPEC-001/BR-3, DES-001 AP-4): the performance item of the latest
     * workout performed before [before] that is not [excludeWorkoutId], or null if there is none.
     */
    fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?): PerformanceItem?

    /** Every performance item of [userId] (DES-001 AP-5), in no particular order. */
    fun performanceItems(userId: String): List<PerformanceItem>
}

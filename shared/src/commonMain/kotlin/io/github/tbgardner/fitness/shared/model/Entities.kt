@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.model

import kotlinx.datetime.LocalDate
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Entities of DES-001 §5.1. The JSON shapes of the API are in io.github.tbgardner.fitness.shared.api.
// Limits (SPEC-001/BR-4, BR-11 …) are checked by the shared validators, not by these classes.

/** A user's profile. Created on first verified login. [userId] is the Cognito `sub`. */
data class Profile(
    val userId: String,
    val email: String,
    val privacyNoticeVersion: String,
    val privacyAcceptedAt: Instant,
    val createdAt: Instant,
)

/** An exercise: a catalogue exercise (id is a slug) or a custom one (id is a UUID). */
data class Exercise(
    val id: String,
    val name: String,
    val mainMuscleGroup: MuscleGroup,
    val secondaryMuscleGroup: MuscleGroup? = null,
    val source: ExerciseSource,
    /** ARCH-005 D-3: a bodyweight exercise, whose weight is the added weight and may be 0 (CP-005/BR-2). Never true for a custom one. */
    val bodyweight: Boolean = false,
)

/**
 * A logged workout. [exercises] is ordered. [mainMuscleGroups] is derived from the exercises' main muscle groups.
 * [localDate] is derived from [performedAt] (D-8).
 */
data class Workout(
    val id: String,
    val performedAt: PerformedAt,
    val exercises: List<WorkoutExercise>,
    val mainMuscleGroups: List<MuscleGroup>,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val localDate: LocalDate get() = performedAt.localDate
}

/** One exercise in a workout with its sets; one per exercise per workout (SPEC-001/BR-8). */
data class WorkoutExercise(val exerciseId: String, val sets: List<WorkoutSet>)

/**
 * A set (glossary: Set): [reps] 1–100, [weightKg] > 0 and ≤ 1000 with at most 2 decimals; for a bodyweight exercise it is the
 * added weight and may be 0 (CP-005/BR-2). [drop] marks a drop of the set before it (CP-005/BR-5, ARCH-005 D-2); the first set
 * of an exercise is never one. Its position in the list is the set number (SPEC-001/BR-4).
 * Named `WorkoutSet` so it does not hide Kotlin's `Set`.
 */
data class WorkoutSet(val reps: Int, val weightKg: Double, val drop: Boolean = false)

/** Internal per-exercise performance index (D-6). Written with each workout, never edited directly. */
data class PerformanceItem(val exerciseId: String, val workoutId: String, val performedAt: PerformedAt, val sets: List<WorkoutSet>)

@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.calculation

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlinx.datetime.LocalDate
import kotlin.math.round
import kotlin.time.ExperimentalTime

// Calculations of DES-001 §7 (D-1): SPEC-001/BR-1 setScore(), BR-2 personalRecord(), BR-3 previousPerformance() and
// BR-5 calendarDots(), written once and used by the clients and the backend. They are computed on read from current data
// (D-6, SPEC-001/BR-9): nothing here is stored.

private const val HUNDREDTHS_PER_KG = 100.0

/**
 * A set's score in hundredths of a kg: an exact whole number, so equal scores compare equal (SPEC-001/BR-2 ties).
 * A valid weight has at most 2 decimals (SPEC-001/BR-4), so rounding it to hundredths only removes the Double's
 * representation error (20.1 is 20.100000000000001…).
 */
private fun scoreInHundredths(set: WorkoutSet): Long = round(set.weightKg * HUNDREDTHS_PER_KG).toLong() * set.reps

/**
 * SPEC-001/BR-1: set score = weight (kg) × reps.
 *
 * Computed exactly in hundredths of a kg, then given as the nearest Double, so 20.1 kg × 3 is 60.3, not
 * 60.300000000000004.
 */
fun setScore(set: WorkoutSet): Double = scoreInHundredths(set) / HUNDREDTHS_PER_KG

/**
 * A personal record (SPEC-001/BR-2): the PR set of one exercise and where it was logged.
 * [setNumber] is the set's position in its workout exercise, starting at 1 (SPEC-001/BR-4).
 */
data class PersonalRecord(
    val exerciseId: String,
    val workoutId: String,
    val performedAt: PerformedAt,
    val setNumber: Int,
    val set: WorkoutSet,
) {
    /** SPEC-001/BR-1. */
    val setScore: Double get() = setScore(set)
}

/**
 * SPEC-001/BR-2 order: highest set score first; ties by earliest workout date/time (UTC instant, D-8), then lowest set number.
 * Two workouts at the same instant are not ordered by BR-2; the lowest workout id goes first, so the result never depends on
 * the order of the input (Q-TASK-8-1, decided by the agent, to confirm).
 */
private val prOrder: Comparator<PersonalRecord> =
    compareByDescending<PersonalRecord> { scoreInHundredths(it.set) }
        .thenBy { it.performedAt.instant }
        .thenBy { it.setNumber }
        .thenBy { it.workoutId }

/**
 * SPEC-001/BR-3 order: latest workout date/time first (UTC instant, D-8). Two workouts at the same instant are not ordered by
 * BR-3; the lowest workout id goes first (Q-TASK-8-1, decided by the agent, to confirm).
 */
private val previousOrder: Comparator<PerformanceItem> =
    compareByDescending<PerformanceItem> { it.performedAt.instant }
        .thenBy { it.workoutId }

/**
 * SPEC-001/BR-2: the PR of one exercise over all the user's [items] for it (one performance item per workout, D-6):
 * the set with the highest set score; ties go to the earliest workout date/time, then the lowest set number.
 *
 * Returns null when there is no set (an exercise with no remaining sets has no PR, SPEC-001/US-9.AC-4).
 * Throws [IllegalArgumentException] when [items] belong to more than one exercise; use [personalRecords] for that.
 */
fun personalRecord(items: Iterable<PerformanceItem>): PersonalRecord? {
    require(items.map { it.exerciseId }.distinct().size <= 1) { "personalRecord() takes the items of one exercise" }
    return items
        .flatMap { item ->
            item.sets.mapIndexed { index, set -> PersonalRecord(item.exerciseId, item.workoutId, item.performedAt, index + 1, set) }
        }.minWithOrNull(prOrder)
}

/**
 * SPEC-001/BR-2 for every exercise in [items] (AP-5: all the user's performance items): exercise id → PR.
 * Exercises without sets are left out (SPEC-001/US-9.AC-4).
 */
fun personalRecords(items: Iterable<PerformanceItem>): Map<String, PersonalRecord> = items
    .groupBy { it.exerciseId }
    .mapNotNull { (exerciseId, itemsOfExercise) -> personalRecord(itemsOfExercise)?.let { exerciseId to it } }
    .toMap()

/**
 * SPEC-001/BR-3: previous performance of exercise [exerciseId] for a workout performed at [before]: the performance item of
 * that exercise from the latest workout performed before it (by UTC instant, D-8), never the workout [excludeWorkoutId]
 * itself (AP-4). Later workouts are never used (SPEC-001/US-5.AC-4).
 *
 * Returns null when there is none ("First time logging this exercise", SPEC-001/US-5.AC-3).
 */
fun previousPerformance(
    items: Iterable<PerformanceItem>,
    exerciseId: String,
    before: PerformedAt,
    excludeWorkoutId: String? = null,
): PerformanceItem? = items
    .filter { it.exerciseId == exerciseId && it.workoutId != excludeWorkoutId && it.performedAt.instant < before.instant }
    .minWithOrNull(previousOrder)

/**
 * SPEC-001/BR-5 for one workout: the distinct main muscle groups of its [exercises], in the fixed dot order
 * (chest, back, legs, shoulders, arms, core). Secondary muscle groups are ignored (SPEC-001/US-8.AC-2).
 * This is the workout's `mainMuscleGroups`.
 */
fun mainMuscleGroups(exercises: Iterable<Exercise>): List<MuscleGroup> = inDotOrder(exercises.map { it.mainMuscleGroup })

/**
 * SPEC-001/BR-5: the calendar dots of each day with workouts: local date (D-8) → one dot per distinct main muscle group
 * trained that day, over all its workouts, in the fixed order chest, back, legs, shoulders, arms, core
 * (SPEC-001/US-8.AC-1, US-8.AC-2). Days without workouts are not in the map.
 */
fun calendarDots(workouts: Iterable<Workout>): Map<LocalDate, List<MuscleGroup>> = workouts
    .groupBy { it.localDate }
    .mapValues { (_, workoutsOfDay) -> inDotOrder(workoutsOfDay.flatMap { it.mainMuscleGroups }) }

/** Distinct muscle groups in the SPEC-001/BR-5 order, which is [MuscleGroup]'s declaration order. */
private fun inDotOrder(groups: Iterable<MuscleGroup>): List<MuscleGroup> = groups.distinct().sortedBy { it.ordinal }

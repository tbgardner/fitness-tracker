package io.github.tbgardner.fitness.acceptance.support

import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/*
 * A workout with set times under a made-up user id (PLAN-006/TASK-10; TST-006 integration: TC-8.3.1; ARCH-006 §5.2).
 *
 * The form is the one of the old-form helper (OldFormItems.kt: workout item and one performance item per exercise), with `finishedAt`
 * (S, UTC, whole seconds) in the sets of the workout item only. Performance items never carry it (ARCH-006 D-7). Like every
 * made-up-user helper it refuses an id without [MadeUpUser.PREFIX].
 */

private val SORTABLE_INSTANT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC)

private fun s(value: String) = AttributeValue.fromS(value)

private fun n(value: Number) = AttributeValue.fromN(value.toString())

/** One set with a set time: reps, weight in kg and the set time as UTC text such as `2026-12-20T18:00:00Z`. */
data class TimedSetItem(val reps: Int, val weightKg: Double, val finishedAt: String)

/**
 * Puts a workout of [exerciseId] with [sets] (each with its set time), performed at [performedAt] (UTC text, `Z`) on [localDate],
 * under the made-up [userId]: the workout item and its performance item. Returns the sort keys put.
 */
fun MadeUpUser.putWorkoutWithSetTimes(
    userId: String,
    workoutId: String,
    performedAt: String,
    localDate: String,
    exerciseId: String,
    sets: List<TimedSetItem>,
    mainMuscleGroup: String,
): List<String> {
    requireMadeUp(userId)
    val pk = "USER#$userId"
    val instant = SORTABLE_INSTANT.format(Instant.parse(performedAt))
    val workoutSets =
        AttributeValue.fromL(
            sets.map {
                AttributeValue.fromM(mapOf("reps" to n(it.reps), "weightKg" to n(it.weightKg), "finishedAt" to s(it.finishedAt)))
            },
        )
    val performanceSets =
        AttributeValue.fromL(sets.map { AttributeValue.fromM(mapOf("reps" to n(it.reps), "weightKg" to n(it.weightKg))) })
    val workout =
        mapOf(
            "PK" to s(pk),
            "SK" to s("WORKOUT#$workoutId"),
            "GSI1PK" to s(pk),
            "GSI1SK" to s("$localDate#$instant#$workoutId"),
            "id" to s(workoutId),
            "performedAt" to s(performedAt),
            "localDate" to s(localDate),
            "exercises" to
                AttributeValue.fromL(listOf(AttributeValue.fromM(mapOf("exerciseId" to s(exerciseId), "sets" to workoutSets)))),
            "mainMuscleGroups" to AttributeValue.fromL(listOf(s(mainMuscleGroup))),
            "createdAt" to s(performedAt),
            "updatedAt" to s(performedAt),
        )
    val performance =
        mapOf(
            "PK" to s(pk),
            "SK" to s("PERF#$exerciseId#$instant#$workoutId"),
            "exerciseId" to s(exerciseId),
            "workoutId" to s(workoutId),
            "performedAt" to s(performedAt),
            "sets" to performanceSets,
        )
    batchPut(listOf(workout, performance))
    return listOf("WORKOUT#$workoutId", "PERF#$exerciseId#$instant#$workoutId")
}

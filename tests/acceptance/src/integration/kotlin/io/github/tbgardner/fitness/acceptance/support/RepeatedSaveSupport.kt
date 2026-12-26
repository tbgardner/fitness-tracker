package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.fail

/*
 * Helpers of the integration cases of repeated saves and drops (PLAN-005/TASK-11; TST-005 strategy, integration level).
 */

/**
 * The day [daysAgo] days before the day of the run (UTC). TST-005 test_data: a date of a case is moved to the same distance from
 * the day of the run, so that none is in the future.
 */
fun dayBeforeToday(daysAgo: Long): LocalDate =
    java.time.LocalDate.now(ZoneOffset.UTC).minusDays(daysAgo).let { LocalDate(it.year, it.monthValue, it.dayOfMonth) }

/** A new workout id: a random UUID, as the app makes one (ARCH-005 D-1). */
fun newWorkoutId(): String = UUID.randomUUID().toString()

/** A createWorkout body with [id], at 10:00Z on [day], with one exercise whose sets are given as `reps to weightKg`. */
fun workoutJson(id: String, day: LocalDate, exerciseId: String, vararg repsAndWeight: Pair<Int, Double>): String {
    val sets = repsAndWeight.joinToString(",") { """{"reps":${it.first},"weightKg":${it.second}}""" }
    return """{"id":"$id","performedAt":"${day}T10:00:00Z","exercises":[{"exerciseId":"$exerciseId","sets":[$sets]}]}"""
}

private val answerJson = Json { ignoreUnknownKeys = true }

/** The workout in the body of a successful createWorkout answer; fails with the status and no body text otherwise. */
fun JsonAnswer.workout(what: String): WorkoutDto {
    if (status != 201) fail("$what: expected status 201, got $status")
    return answerJson.decodeFromString(WorkoutDto.serializer(), body)
}

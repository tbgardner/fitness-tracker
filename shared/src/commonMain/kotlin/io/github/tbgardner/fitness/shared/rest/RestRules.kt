@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// The rules of the rest timer (ARCH-006 §3.1). Pure functions: each one gets the current time as an argument and reads neither
// the clock nor the device.

/** The shortest rest time, the longest one and the step between them, in seconds (CP-006/BR-3). */
const val MIN_REST_SECONDS = 15
const val MAX_REST_SECONDS = 600
const val REST_STEP_SECONDS = 15

/** The rest time of an exercise nobody has a value for (ARCH-006 D-6, CP-006/BR-4). */
const val DEFAULT_REST_SECONDS = 60

/** How far back a workout may be dated and still be current, and how far a set time may lie from its date (CP-006/BR-1, D-7). */
private val CURRENT_WINDOW: Duration = 12.hours

/** The longest gap that "times between sets" shows (CP-006/BR-5). */
private val LONGEST_GAP: Duration = 3600.seconds

/** Is current (CP-006/BR-1): a new workout dated at most 12 hours before [now]. */
fun isCurrent(performedAt: Instant, now: Instant): Boolean = performedAt >= now - CURRENT_WINDOW

/** Rest time of an exercise (CP-006/BR-4): the user's own, else the predefined one, else 60 seconds. */
fun restTimeOf(exerciseId: String, own: Map<String, Int>, predefined: Map<String, Int>): Int =
    own[exerciseId] ?: predefined[exerciseId] ?: DEFAULT_REST_SECONDS

/** Step (CP-006/BR-3): a rest time one step of 15 seconds up or down, held between 15 and 600. */
fun stepRestTime(seconds: Int, up: Boolean): Int =
    (if (up) seconds + REST_STEP_SECONDS else seconds - REST_STEP_SECONDS).coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)

/**
 * The one rest of an account on a device (ARCH-006 D-1). It has no counter: the screen shows [endsAt] minus now.
 * [setNumber] is the number of the set it follows; [lengthSeconds] is the length of the line that shrinks.
 */
data class Rest(
    val workoutId: String,
    val exerciseId: String,
    val exerciseName: String,
    val setNumber: Int,
    val startedAt: Instant,
    val endsAt: Instant,
    val lengthSeconds: Int,
)

/** Time left, rounded up to whole seconds, never below zero: what the screen shows. */
fun Rest.remainingSeconds(now: Instant): Int {
    val left = endsAt - now
    if (!left.isPositive()) return 0
    val whole = left.inWholeSeconds
    return (if (left > whole.seconds) whole + 1 else whole).toInt()
}

/** The rest is over once nothing is left. */
fun Rest.isOver(now: Instant): Boolean = remainingSeconds(now) == 0

/** Start (D-1, CP-006/BR-2): the start moment is the set time [now]; the result replaces any rest before it. */
fun startRest(workoutId: String, exerciseId: String, exerciseName: String, setNumber: Int, restSeconds: Int, now: Instant): Rest =
    Rest(workoutId, exerciseId, exerciseName, setNumber, now, now + restSeconds.seconds, restSeconds)

/** "+15" is disabled when more than 10:00 would be left. */
fun canAdd(rest: Rest, now: Instant): Boolean = rest.endsAt - now + REST_STEP_SECONDS.seconds <= MAX_REST_SECONDS.seconds

/**
 * Add (D-1): moves the end moment 15 seconds on and changes no rest time. When it is disabled the rest stays as it is.
 * The line's length grows with it, so the line never exceeds its full length.
 */
fun addToRest(rest: Rest, now: Instant): Rest {
    if (!canAdd(rest, now)) return rest
    val endsAt = rest.endsAt + REST_STEP_SECONDS.seconds
    val left = (endsAt - now).inWholeMilliseconds
    val leftSeconds = ((left + 999) / 1000).toInt()
    return rest.copy(endsAt = endsAt, lengthSeconds = maxOf(rest.lengthSeconds, leftSeconds))
}

/** Take off (D-1): moves the end moment 15 seconds back; with 15 seconds or less left it skips, so the result is none. */
fun takeOffRest(rest: Rest, now: Instant): Rest? {
    if (rest.endsAt - now <= REST_STEP_SECONDS.seconds) return null
    return rest.copy(endsAt = rest.endsAt - REST_STEP_SECONDS.seconds)
}

/** Restart (D-1): a rest of the same exercise and set, with the exercise's rest time of now. */
fun restartRest(rest: Rest, restSeconds: Int, now: Instant): Rest =
    startRest(rest.workoutId, rest.exerciseId, rest.exerciseName, rest.setNumber, restSeconds, now)

/** Skip (D-1): no rest. */
@Suppress("UNUSED_PARAMETER")
fun skipRest(rest: Rest?): Rest? = null

/**
 * Set times to keep (ARCH-006 D-7, CP-006/BR-1): when a set time of the workout lies more than 12 hours from its date and time,
 * before or after, all of them are left out. Otherwise the workout is returned as it is.
 */
fun keepSetTimes(workout: WorkoutInputDto): WorkoutInputDto {
    val date = workout.performedAt.instant
    val times = workout.exercises.flatMap { e -> e.sets.mapNotNull { it.finishedAt } }
    val farOff = times.any { (it - date).absoluteValue > CURRENT_WINDOW }
    if (!farOff) return workout
    return workout.copy(exercises = workout.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(finishedAt = null) }) })
}

/** A set as "times between sets" sees it. */
data class TimedSet(val finishedAt: Instant?, val drop: Boolean = false)

/** An exercise of the workout, with its sets in order. */
data class TimedExercise(val exerciseId: String, val sets: List<TimedSet>)

/**
 * The time shown at a set (CP-006/BR-5): [seconds] since the set before, which was set [setNumber] (1-based) of the exercise
 * [exerciseId]. [sameExercise] tells "since set <n>" from "since the last set of <exercise name>".
 */
data class SinceSet(val seconds: Long, val exerciseId: String, val setNumber: Int, val sameExercise: Boolean)

/**
 * Times between sets (ARCH-006 D-7, CP-006/BR-5): for every set, in the order of [exercises] and their sets, nothing or the
 * seconds since the latest earlier set time of the whole workout. Nothing for a set without a time, a drop, a first set, and a
 * gap of more than 60:00.
 */
fun timesBetweenSets(exercises: List<TimedExercise>): List<List<SinceSet?>> {
    data class Ref(val time: Instant, val exerciseId: String, val setNumber: Int)

    val refs = exercises.flatMap { e ->
        e.sets.mapIndexedNotNull { i, s -> s.finishedAt?.let { Ref(it, e.exerciseId, i + 1) } }
    }
    return exercises.map { e ->
        e.sets.mapIndexed { i, s ->
            val time = s.finishedAt
            if (time == null || s.drop) return@mapIndexed null
            val before = refs.filter { it.time < time }.maxByOrNull { it.time } ?: return@mapIndexed null
            val gap = time - before.time
            if (gap > LONGEST_GAP) return@mapIndexed null
            SinceSet(gap.inWholeSeconds, before.exerciseId, before.setNumber, before.exerciseId == e.exerciseId)
        }
    }
}

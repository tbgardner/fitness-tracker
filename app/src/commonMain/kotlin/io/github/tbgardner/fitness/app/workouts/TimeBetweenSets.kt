@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.rest.TimedExercise
import io.github.tbgardner.fitness.shared.rest.TimedSet
import io.github.tbgardner.fitness.shared.rest.timesBetweenSets
import kotlin.time.ExperimentalTime

/** "3:20" for 200 seconds: minutes without padding, seconds in two digits (ARCH-006 §3.2). */
internal fun minutesAndSeconds(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/**
 * The time between sets shown at each set of each exercise of a saved workout (ARCH-006 D-7, CP-006/BR-5, §3.2): worked out
 * here, from the set times, every time it is shown, and never stored. Null at a set that shows none. The texts are
 * "<m:ss> since the last set" (ARCH-010 §3.2), or "<m:ss> since the last set of <exercise name>" when the set before belongs to another exercise.
 */
internal fun WorkoutDraft.timesBetweenSetsShown(): List<List<String?>> {
    val entries = exercises.toList()
    val times = timesBetweenSets(entries.map { e -> TimedExercise(e.exercise.id, e.sets.map { TimedSet(it.finishedAt, it.drop) }) })
    return times.map { perSet ->
        perSet.map { since ->
            since?.let {
                val time = minutesAndSeconds(it.seconds)
                if (it.sameExercise) {
                    "$time since the last set"
                } else {
                    "$time since the last set of ${entries.first { e -> e.exercise.id == it.exerciseId }.exercise.name}"
                }
            }
        }
    }
}

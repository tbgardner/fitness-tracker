package io.github.tbgardner.fitness.acceptance.setTimes

import io.github.tbgardner.fitness.acceptance.support.MadeUpUser
import io.github.tbgardner.fitness.acceptance.support.OldExercise
import io.github.tbgardner.fitness.acceptance.support.OldSet
import io.github.tbgardner.fitness.acceptance.support.REST_EXERCISE_PREFIX
import io.github.tbgardner.fitness.acceptance.support.REST_TIMER_SORT_KEY
import io.github.tbgardner.fitness.acceptance.support.TimedSetItem
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.dayBeforeToday
import io.github.tbgardner.fitness.acceptance.support.inSecondSession
import io.github.tbgardner.fitness.acceptance.support.newWorkoutId
import io.github.tbgardner.fitness.acceptance.support.putOldFormWorkout
import io.github.tbgardner.fitness.acceptance.support.putRestTimeItem
import io.github.tbgardner.fitness.acceptance.support.putRestTimerItem
import io.github.tbgardner.fitness.acceptance.support.putWorkoutWithSetTimes
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SQUAT = "back-squat"
private const val LAT_PULLDOWN = "lat-pulldown"
private const val PULL_UP = "weighted-pull-up"

/**
 * Set times, workouts of the old form and account deletion (CP-006/US-7, US-8; TST-006 strategy, integration level: the API over HTTP
 * with the fixed accounts, items of the old form put into the table, and the backend's deletion run on a made-up user id from the test
 * JVM). No test signs up a user or deletes a real account. The dates are moved to the same distance from the day of the run, so that
 * none is in the future (TST-006 test_data).
 */
class SetTimesTest {
    @Test
    fun tst_006_tc_7_1_2_aSavedWorkoutKeepsTheSetTimesOfItsSetsForAnotherSession() = apiTest {
        // Given an account without workouts (the fixed account's fixture removes them)
        val day = dayBeforeToday(8)
        val times = listOf("18:00:00", "18:03:20", "18:06:50").map { Instant.parse("${day}T${it}Z") }
        assertEquals(emptyList(), api.listWorkouts(day, day), "given: no workouts")

        // When a workout with Back Squat 5 × 100, 5 × 105 and 5 × 110 and the set times 18:00:00, 18:03:20 and 18:06:50 is saved
        val saved =
            api.createWorkout(
                WorkoutInputDto(
                    PerformedAt.parse("${day}T18:10:00Z"),
                    listOf(
                        WorkoutExerciseInputDto(
                            SQUAT,
                            listOf(
                                SetDto(5, 100.0, finishedAt = times[0]),
                                SetDto(5, 105.0, finishedAt = times[1]),
                                SetDto(5, 110.0, finishedAt = times[2]),
                            ),
                        ),
                    ),
                ),
            )

        // And another session of the account reads it
        val read = inSecondSession { api.getWorkout(saved.id) }

        // Then the three sets have these set times, reps and weights
        assertEquals(
            listOf(
                SetDto(5, 100.0, finishedAt = times[0]),
                SetDto(5, 105.0, finishedAt = times[1]),
                SetDto(5, 110.0, finishedAt = times[2]),
            ),
            read.exercises.single().sets,
            "the three sets with their reps, weights and set times",
        )
    }

    @Test
    fun tst_006_tc_7_2_2_aWorkoutStoredInTheFormOfBeforeThisChangeIsReadWithoutSetTimes() = apiTest {
        // Given a workout of [20 December 2026, moved] 18:00 stored in the form of before this change
        val day = dayBeforeToday(8)
        val id = newWorkoutId()
        putOldFormWorkout(
            workoutId = id,
            performedAt = "${day}T18:00:00Z",
            localDate = day.toString(),
            exercises =
                listOf(
                    // Lat Pulldown 10 × 60 and a drop 10 × 45; Pull-Up 8 reps with no added weight
                    OldExercise(LAT_PULLDOWN, listOf(OldSet(10, 60.0), OldSet(10, 45.0, drop = true))),
                    OldExercise(PULL_UP, listOf(OldSet(8, 0.0))),
                ),
            mainMuscleGroups = listOf("back"),
        )

        // When it is read
        val read = api.getWorkout(id)

        // Then date and time, exercises, sets, reps, weights and the drop are as stored
        assertEquals(PerformedAt.parse("${day}T18:00:00Z"), read.performedAt, "date and time")
        assertEquals(day, read.localDate, "date")
        assertEquals(listOf(LAT_PULLDOWN, PULL_UP), read.exercises.map { it.exerciseId }, "exercises")
        assertEquals(
            listOf(SetDto(10, 60.0), SetDto(10, 45.0, drop = true)),
            read.exercises[0].sets,
            "Lat Pulldown: 10 × 60 and the drop 10 × 45",
        )
        assertEquals(listOf(SetDto(8, 0.0)), read.exercises[1].sets, "Pull-Up: 8 reps with no added weight")
        // And no set has a set time
        assertTrue(read.exercises.flatMap { it.sets }.all { it.finishedAt == null }, "no set has a set time")
    }

    @Test
    fun tst_006_tc_8_3_1_deletingTheDataOfAUserLeavesNoItemOfItsRestSettingsOrSetTimes() {
        MadeUpUser.use { userId ->
            // Given the data of a user with own rest times for Back Squat and Lat Pulldown, the rest timer turned on and a workout
            // with set times (a made-up user id: no account, no sign-up)
            val changedAt = "2026-12-28T10:00:00Z"
            MadeUpUser.putProfile(userId)
            putRestTimerItem(userId, on = true, changedAt = changedAt)
            putRestTimeItem(userId, SQUAT, 150, changedAt)
            putRestTimeItem(userId, LAT_PULLDOWN, 90, changedAt)
            val day = dayBeforeToday(8)
            val workoutKeys =
                MadeUpUser.putWorkoutWithSetTimes(
                    userId = userId,
                    workoutId = newWorkoutId(),
                    performedAt = "${day}T18:10:00Z",
                    localDate = day.toString(),
                    exerciseId = SQUAT,
                    sets =
                        listOf(
                            TimedSetItem(5, 100.0, "${day}T18:00:00Z"),
                            TimedSetItem(5, 105.0, "${day}T18:03:20Z"),
                            TimedSetItem(5, 110.0, "${day}T18:06:50Z"),
                        ),
                    mainMuscleGroup = "legs",
                )
            val expected =
                (
                    listOf(
                        "PROFILE",
                        REST_TIMER_SORT_KEY,
                        REST_EXERCISE_PREFIX + SQUAT,
                        REST_EXERCISE_PREFIX + LAT_PULLDOWN,
                    ) + workoutKeys
                    ).sorted()
            assertEquals(expected, MadeUpUser.remaining(userId), "given: the user's items are in the table before the deletion")

            // When the account's data is deleted
            MadeUpUser.deleteAll(userId)

            // Then 0 items of that user are left
            assertEquals(0, MadeUpUser.remaining(userId).size, "items of the user left after the deletion")
        }
    }
}

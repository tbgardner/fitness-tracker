package io.github.tbgardner.fitness.acceptance.repeated

import io.github.tbgardner.fitness.acceptance.support.OldExercise
import io.github.tbgardner.fitness.acceptance.support.OldSet
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.createWorkoutJson
import io.github.tbgardner.fitness.acceptance.support.dayBeforeToday
import io.github.tbgardner.fitness.acceptance.support.newWorkoutId
import io.github.tbgardner.fitness.acceptance.support.putOldFormWorkout
import io.github.tbgardner.fitness.acceptance.support.workout
import io.github.tbgardner.fitness.acceptance.support.workoutInput
import io.github.tbgardner.fitness.acceptance.support.workoutJson
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SQUAT = "back-squat"
private const val LAT_PULLDOWN = "lat-pulldown"

/** Repeated saves and drops over the HTTP API (TST-005, integration level; CP-005/US-3.AC-5, US-5; ARCH-005 D-1, D-2). */
class RepeatedSaveAndDropTest {
    @Test
    fun tst_005_tc_3_5_1_aRepeatedSaveMakesOneWorkoutAndOnePr() = apiTest {
        // Given a user without other workouts saves a workout of 2026-12-25 (moved to the day before the run) with Back Squat, 5 × 100
        val day = dayBeforeToday(1)
        val id = newWorkoutId()
        val body = workoutJson(id, day, SQUAT, 5 to 100.0)
        // The server stores it, but its answer is lost
        createWorkoutJson(body)

        // When they choose "Try again": the same request, with the same id
        val again = createWorkoutJson(body).workout("the repeated createWorkout")

        // Then the day has exactly one workout, with 5 × 100
        assertEquals(id, again.id, "the repeated save answers with the workout of the first")
        val onDay = api.listWorkouts(day, day)
        assertEquals(listOf(id), onDay.map { it.id }, "the day has exactly one workout")
        assertEquals(listOf(SetDto(5, 100.0)), api.getWorkout(id).exercises.single().sets, "the workout has 5 × 100")

        // And Back Squat is in the PRs once (BR-6)
        assertEquals(1, api.listPersonalRecords().count { it.exerciseId == SQUAT }, "Back Squat is in the PRs once")
    }

    @Test
    fun tc_5_2_2_aWorkoutSavedBeforeThisChangeShowsItsSetsWithoutDrop() = apiTest {
        // Given a workout saved before this change with 8 × 60 and 6 × 40
        val day = dayBeforeToday(30)
        val id = newWorkoutId()
        putOldFormWorkout(
            workoutId = id,
            performedAt = "${day}T10:00:00Z",
            localDate = day.toString(),
            exercises = listOf(OldExercise(LAT_PULLDOWN, listOf(OldSet(8, 60.0), OldSet(6, 40.0)))),
            mainMuscleGroups = listOf("back"),
        )

        // When the user opens it
        val opened = api.getWorkout(id)

        // Then the workout reads back with the same date and exercise (CP-005/NFR-3)
        assertEquals(day, opened.localDate, "the workout's date")
        assertEquals(PerformedAt.parse("${day}T10:00:00Z").instant, opened.performedAt.instant, "the workout's performedAt")
        assertEquals(LAT_PULLDOWN, opened.exercises.single().exerciseId, "the workout's exercise")

        // And the two sets are shown as sets of their own, with no drop
        assertEquals(
            listOf(SetDto(8, 60.0, drop = false), SetDto(6, 40.0, drop = false)),
            opened.exercises.single().sets,
            "two sets, none a drop",
        )
    }

    @Test
    fun tc_5_7_1_theDropCountsForThePrOfItsExercise() = apiTest {
        // Given a user whose only Lat Pulldown sets are 5 × 60 and its drop 10 × 40
        api.createWorkout(
            workoutInput(
                "${dayBeforeToday(2)}T10:00:00Z",
                WorkoutExerciseInputDto(
                    LAT_PULLDOWN,
                    listOf(SetDto(5, 60.0), SetDto(10, 40.0, drop = true)),
                ),
            ),
        )

        // When they open the PR dashboard
        val records = api.listPersonalRecords().filter { it.exerciseId == LAT_PULLDOWN }

        // Then the PR is 10 × 40 (score 400)
        val pr = records.single()
        assertEquals(10, pr.reps, "the PR's reps")
        assertEquals(40.0, pr.weightKg, "the PR's weight")
        assertEquals(400.0, pr.setScore, "the PR's score")
    }

    private fun dropIsSaved(dropReps: Int, dropWeight: Double) = apiTest {
        // Given a set of 8 × 60, followed by the set shown
        val day = dayBeforeToday(3)
        val sets = listOf(SetDto(8, 60.0), SetDto(dropReps, dropWeight, drop = true))

        // When the user marks the second set as a drop and saves
        val saved = api.createWorkout(
            workoutInput("${day}T10:00:00Z", WorkoutExerciseInputDto(SQUAT, sets)),
        )

        // Then the workout is saved with the second set as a drop
        assertEquals(sets, saved.exercises.single().sets, "the answer has the second set as a drop")
        assertEquals(sets, api.getWorkout(saved.id).exercises.single().sets, "the stored workout has the second set as a drop")
    }

    @Test
    fun tc_5_8_1_aDropOf6x70IsSavedAsADrop() = dropIsSaved(6, 70.0)

    @Test
    fun tc_5_8_1_aDropOf6x60IsSavedAsADrop() = dropIsSaved(6, 60.0)
}

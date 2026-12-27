package io.github.tbgardner.fitness.acceptance.bodyweight

import io.github.tbgardner.fitness.acceptance.support.OldExercise
import io.github.tbgardner.fitness.acceptance.support.OldSet
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.expectDuplicate
import io.github.tbgardner.fitness.acceptance.support.log
import io.github.tbgardner.fitness.acceptance.support.putOldFormExercise
import io.github.tbgardner.fitness.acceptance.support.putOldFormWorkout
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val SQUAT = "back-squat"

/** Ids of the bodyweight exercises: the old ids under new names (ARCH-005 D-3). */
private const val PULL_UP = "weighted-pull-up"
private const val CHIN_UP = "weighted-chin-up"
private const val DIP = "weighted-dip"

/**
 * The day of the cases' "2026-12-01" moved to the same distance from the day of the run, so that none is in the future
 * (TST-005 test_data): the cases were written on 2026-12-25, 24 days after it.
 */
private fun daysBeforeToday(days: Long): LocalDate = LocalDate.now(ZoneOffset.UTC).minusDays(days)

/** Written with its seconds, as the app and the store write it: OffsetDateTime.toString() leaves out seconds that are zero. */
private fun noonOf(day: LocalDate): String = "${day}T12:00:00Z"

private fun nowAsPerformedAt(): PerformedAt =
    PerformedAt.parse(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(OffsetDateTime.now(ZoneOffset.UTC).withNano(0)))

/** Bodyweight exercises over the HTTP API (CP-005/US-4, US-2.AC-6; ARCH-005 D-3), on dev with the test role. */
class BodyweightExercisesTest {
    @Test
    fun tst_005_tc_2_6_2_theValidLimitsOfASetAreSaved() = apiTest {
        // Given a workout with one set that holds the values shown (one row at a time)
        val rows = listOf(
            Triple(SQUAT, 1, 0.01),
            Triple(SQUAT, 100, 1000.0),
            Triple(SQUAT, 5, 82.25),
            Triple(PULL_UP, 1, 0.0),
            Triple(PULL_UP, 100, 1000.0),
        )
        rows.forEachIndexed { index, (exerciseId, reps, weight) ->
            val what = "$exerciseId, reps $reps, weight $weight"
            // When the user chooses "Save workout"
            val saved = log("2026-06-%02dT10:00:00Z".format(index + 1), exerciseInput(exerciseId, reps to weight))

            // Then the workout is saved with that set
            val stored = api.getWorkout(saved.id)
            assertEquals(exerciseId, stored.exercises.single().exerciseId, "$what: the exercise")
            assertEquals(listOf(SetDto(reps, weight)), stored.exercises.single().sets, "$what: saved with that set")
        }
    }

    @Test
    fun tst_005_tc_4_1_1_theBodyweightExercisesAreListedUnderTheirNewNames() = apiTest {
        // Given any logged-in user
        // When they open the exercise picker
        val names = api.listExercises().filter { it.source == ExerciseSource.CATALOGUE }.map { it.name }

        // Then Pull-Up, Chin-Up, Dip and Push-Up are listed. Weighted Pull-Up, Weighted Chin-Up and Weighted Dip are not.
        listOf("Pull-Up", "Chin-Up", "Dip", "Push-Up").forEach { assertTrue(it in names, "$it is listed") }
        listOf("Weighted Pull-Up", "Weighted Chin-Up", "Weighted Dip").forEach { assertTrue(it !in names, "$it is not listed") }
    }

    @Test
    fun tst_005_tc_4_1_2_aCustomExerciseWithABodyweightNameIsRefused() = apiTest {
        // Given a logged-in user without custom exercises
        // When they create a custom exercise with the name shown
        // Then it is refused with the message for a name that exists already
        listOf("Pull-Up", "Chin-Up", "Dip", "Push-Up").forEach { name -> expectDuplicate(name, "back") }
    }

    @Test
    fun tst_005_tc_4_2_1_aPullUpWithoutAddedWeightIsSavedWithWeightZero() = apiTest {
        // Given a new workout with Pull-Up
        // When the user enters 8 reps, leaves added weight as it is, and saves (the client sends added weight 0)
        val saved = log("2026-06-01T10:00:00Z", exerciseInput(PULL_UP, 8 to 0.0))

        // Then the workout is saved with one Pull-Up set of 8 reps and added weight 0
        val stored = api.getWorkout(saved.id).exercises.single()
        assertEquals(PULL_UP, stored.exerciseId)
        assertEquals("Pull-Up", stored.exerciseName)
        assertEquals(listOf(SetDto(8, 0.0)), stored.sets, "one set of 8 reps and added weight 0")
    }

    @Test
    fun tst_005_tc_4_5_1_earlierSetsOfTheWeightedExercisesBelongToTheNewNames() = apiTest {
        // Given a user who logged each exercise shown with 5 × 20 on 2026-12-01, before this change (items of the old form)
        val day = daysBeforeToday(24)
        val rows = listOf(PULL_UP to "Pull-Up", CHIN_UP to "Chin-Up", DIP to "Dip")
        val ids = rows.mapIndexed { index, (exerciseId, _) ->
            "5e0f1c2a-0000-4000-8000-00000000000${index + 1}".also {
                putOldFormWorkout(
                    workoutId = it,
                    performedAt = noonOf(day),
                    localDate = day.toString(),
                    exercises = listOf(OldExercise(exerciseId, listOf(OldSet(5, 20.0)))),
                    mainMuscleGroups = listOf(if (exerciseId == DIP) "chest" else "back"),
                )
            }
        }

        rows.forEachIndexed { index, (exerciseId, name) ->
            // When they open that workout
            val opened = api.getWorkout(ids[index])

            // Then the set is still 5 × 20, and its exercise has the name shown
            val exercise = opened.exercises.single()
            assertEquals(exerciseId, exercise.exerciseId, "$name: the same exercise")
            assertEquals(name, exercise.exerciseName, "$name: the new name")
            assertEquals(listOf(SetDto(5, 20.0)), exercise.sets, "$name: the set is still 5 × 20")
            assertEquals(day.toString(), opened.localDate.toString(), "$name: the same date")
        }
    }

    @Test
    fun tc_4_5_2_theEarlierSetIsThePreviousPerformanceAndThePrOfPullUp() = apiTest {
        // Given a user whose only sets are Weighted Pull-Up, 5 × 20, of 2026-12-01, logged before this change
        val day = daysBeforeToday(24)
        val workoutId = "5e0f1c2a-0000-4000-8000-0000000000a1"
        putOldFormWorkout(workoutId, noonOf(day), day.toString(), listOf(OldExercise(PULL_UP, listOf(OldSet(5, 20.0)))), listOf("back"))

        // When they add Pull-Up to a new workout, and then open the PR dashboard
        val previous = assertNotNull(api.getPreviousPerformance(PULL_UP, nowAsPerformedAt()).previous, "a previous performance")
        val pr = assertNotNull(api.listPersonalRecords().singleOrNull { it.exerciseId == PULL_UP }, "Pull-Up is on the dashboard")

        // Then the previous performance is 5 × 20 of 2026-12-01, and the Pull-Up PR is 5 × 20 (score 100)
        assertEquals(workoutId, previous.workoutId, "the previous performance is the earlier workout")
        assertEquals(listOf(SetDto(5, 20.0)), previous.sets, "the previous performance is 5 × 20")
        assertEquals(day.toString(), previous.performedAt.localDate.toString())
        assertEquals("Pull-Up", pr.exerciseName)
        assertEquals(5, pr.reps)
        assertEquals(20.0, pr.weightKg)
        assertEquals(100.0, pr.setScore)
        assertEquals(workoutId, pr.workoutId)
    }

    @Test
    fun tst_005_tc_4_7_1_withoutAddedWeightTheSetWithMoreRepsIsThePr() = apiTest {
        // Given a user whose only Pull-Up sets are 8 reps and 12 reps, both with added weight 0
        log("2026-06-01T10:00:00Z", exerciseInput(PULL_UP, 8 to 0.0))
        val twelve = log("2026-06-02T10:00:00Z", exerciseInput(PULL_UP, 12 to 0.0))

        // When they open the PR dashboard
        val pr = assertNotNull(api.listPersonalRecords().singleOrNull { it.exerciseId == PULL_UP }, "Pull-Up is on the dashboard")

        // Then the Pull-Up PR is the set of 12 reps
        assertEquals(12, pr.reps)
        assertEquals(0.0, pr.weightKg)
        assertEquals(twelve.id, pr.workoutId)
    }

    @Test
    fun tst_005_tc_4_8_1_aSetWithAddedWeightBeatsASetWithoutIt() = apiTest {
        // Given a user whose only Pull-Up sets are 12 reps with added weight 0 and 5 reps with added weight 10
        log("2026-06-01T10:00:00Z", exerciseInput(PULL_UP, 12 to 0.0))
        val weighted = log("2026-06-02T10:00:00Z", exerciseInput(PULL_UP, 5 to 10.0))

        // When they open the PR dashboard
        val pr = assertNotNull(api.listPersonalRecords().singleOrNull { it.exerciseId == PULL_UP }, "Pull-Up is on the dashboard")

        // Then the Pull-Up PR is 5 reps with 10 kg (score 50)
        assertEquals(5, pr.reps)
        assertEquals(10.0, pr.weightKg)
        assertEquals(50.0, pr.setScore)
        assertEquals(weighted.id, pr.workoutId)
    }

    @Test
    fun tst_005_tc_4_11_2_aCustomPullUpAndTheCataloguesPullUpKeepTheirOwnHistory() = apiTest {
        // Given the user of TC-4.11.1: a custom exercise "Pull-Up" with the set 5 × 15 of 2026-12-01, both from before this change
        val day = daysBeforeToday(24)
        val customId = "c0570a11-0000-4000-8000-000000000001"
        putOldFormExercise(customId, "Pull-Up", "back")
        putOldFormWorkout(
            workoutId = "5e0f1c2a-0000-4000-8000-0000000000b1",
            performedAt = noonOf(day),
            localDate = day.toString(),
            exercises = listOf(OldExercise(customId, listOf(OldSet(5, 15.0)))),
            mainMuscleGroups = listOf("back"),
        )
        // who now logs 8 reps with added weight 0 for the catalogue's Pull-Up
        val newer = log(noonOf(daysBeforeToday(1)), exerciseInput(PULL_UP, 8 to 0.0))

        // When they open the PR dashboard, and add each of the two exercises to a new workout
        val records = api.listPersonalRecords()
        val before = nowAsPerformedAt()
        val ownPrevious = assertNotNull(
            api.getPreviousPerformance(customId, before).previous,
            "their own Pull-Up has a previous performance",
        )
        val cataloguePrevious = assertNotNull(api.getPreviousPerformance(PULL_UP, before).previous, "the catalogue's Pull-Up has one")

        // Then their own Pull-Up has the PR 5 × 15 and the previous performance 5 × 15
        val ownPr = assertNotNull(records.singleOrNull { it.exerciseId == customId }, "their own Pull-Up is on the dashboard")
        assertEquals(5, ownPr.reps)
        assertEquals(15.0, ownPr.weightKg)
        assertEquals(listOf(SetDto(5, 15.0)), ownPrevious.sets, "their own Pull-Up: previous performance 5 × 15")

        // And the catalogue's Pull-Up has the PR 8 reps and the previous performance "8 reps" (added weight 0)
        val cataloguePr = assertNotNull(records.singleOrNull { it.exerciseId == PULL_UP }, "the catalogue's Pull-Up is on the dashboard")
        assertEquals(8, cataloguePr.reps)
        assertEquals(0.0, cataloguePr.weightKg)
        assertEquals(newer.id, cataloguePr.workoutId)
        assertEquals(listOf(SetDto(8, 0.0)), cataloguePrevious.sets, "the catalogue's Pull-Up: previous performance 8 reps")
    }
}

package io.github.tbgardner.fitness.acceptance.history

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.dotsOn
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.acceptance.support.log
import io.github.tbgardner.fitness.acceptance.support.workoutInput
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val SQUAT = "back-squat"
private const val BENCH = "barbell-bench-press"
private const val ROW = "barbell-row"
private const val DEADLIFT = "deadlift"
private const val LEG_PRESS = "leg-press"

private val march3 = LocalDate(2025, 3, 3)

/** Calendar, PR dashboard, edit and delete over the HTTP API (SPEC-001/US-4.AC-9, US-8, US-9, US-10, US-11). */
class HistoryAndPersonalRecordsTest {
    @Test
    fun tc_4_9_3_aWorkoutDatedOneDayInTheFutureIsRejectedAndNotStored() = apiTest {
        // Given a client that skips its own validation (the real clock: dev's clock can't be set)
        val tomorrow = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).withNano(0)
        val day = LocalDate(tomorrow.year, tomorrow.monthValue, tomorrow.dayOfMonth)

        // When it sends a workout dated one day in the future (toString() leaves out seconds that are 0, which is no valid time here)
        val performedAt = tomorrow.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        expectRejected(422, "a workout dated one day in the future") {
            api.createWorkout(workoutInput(performedAt, exerciseInput(SQUAT, 5 to 100.0)))
        }

        // Then the workout is rejected and not stored
        assertEquals(emptyList(), api.listWorkouts(day, day), "no workout is stored")
    }

    @Test
    fun tc_8_1_2_aDayShowsOneDotPerDistinctMainMuscleGroup() = apiTest {
        // Given on 3 March a morning workout with Barbell Bench Press and an evening one with Barbell Bench Press and Barbell Row
        log("2025-03-03T08:00:00Z", exerciseInput(BENCH, 5 to 60.0))
        log("2025-03-03T19:00:00Z", exerciseInput(BENCH, 5 to 60.0), exerciseInput(ROW, 5 to 50.0))

        // When the month is shown
        val month = api.listWorkouts(LocalDate(2025, 3, 1), LocalDate(2025, 3, 31))

        // Then 3 March shows exactly two dots: chest, back
        val dots = month.filter { it.localDate == march3 }.flatMap { it.mainMuscleGroups }.distinct().sortedBy { it.ordinal }
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.BACK), dots)
    }

    @Test
    fun tc_8_5_1_editingTheOnlyWorkoutChangesTheDots() = apiTest {
        // Given the only workout on 3 March contains Barbell Bench Press
        val workout = log("2025-03-03T10:00:00Z", exerciseInput(BENCH, 5 to 60.0))

        // When it is edited to replace Barbell Bench Press with Back Squat
        api.updateWorkout(workout.id, workoutInput("2025-03-03T10:00:00Z", exerciseInput(SQUAT, 5 to 100.0)))

        // Then 3 March shows a legs dot and no chest dot
        val dots = dotsOn(march3)
        assertTrue(MuscleGroup.LEGS in dots, "a legs dot")
        assertTrue(MuscleGroup.CHEST !in dots, "no chest dot")
    }

    @Test
    fun tc_8_5_2_deletingTheOnlyWorkoutRemovesTheDots() = apiTest {
        // Given the only workout on 3 March
        val workout = log("2025-03-03T10:00:00Z", exerciseInput(BENCH, 5 to 60.0))
        assertEquals(listOf(MuscleGroup.CHEST), dotsOn(march3), "given: the workout shows a dot")

        // When it is deleted
        api.deleteWorkout(workout.id)

        // Then 3 March shows no dots
        assertEquals(emptyList(), dotsOn(march3))
    }

    @Test
    fun tc_9_1_1_theDashboardListsLoggedExercisesOnly() = apiTest {
        // Given a user who logged Back Squat but never Deadlift
        val workout = log("2025-03-01T10:00:00Z", exerciseInput(SQUAT, 5 to 100.0))

        // When they open the PR dashboard
        val records = api.listPersonalRecords()

        // Then Back Squat is listed with weight, reps, set score and workout date of its PR; Deadlift is not listed
        val squat = assertNotNull(records.singleOrNull { it.exerciseId == SQUAT }, "Back Squat is listed")
        assertEquals(100.0, squat.weightKg)
        assertEquals(5, squat.reps)
        assertEquals(500.0, squat.setScore)
        assertEquals(workout.id, squat.workoutId)
        assertEquals(PerformedAt.parse("2025-03-01T10:00:00Z"), squat.performedAt)
        assertTrue(records.none { it.exerciseId == DEADLIFT }, "Deadlift is not listed")
    }

    @Test
    fun tc_9_2_2_theHigherSetScoreIsThePr() = apiTest {
        // Given squat 120 kg × 5 (600) on 1 March and 110 kg × 5 (550) on 8 March
        val first = log("2025-03-01T10:00:00Z", exerciseInput(SQUAT, 5 to 120.0))
        log("2025-03-08T10:00:00Z", exerciseInput(SQUAT, 5 to 110.0))

        // When the PR dashboard is shown
        val squat = assertNotNull(api.listPersonalRecords().singleOrNull { it.exerciseId == SQUAT }, "Back Squat is listed")

        // Then the squat PR is the 1 March set, 120 kg × 5
        assertEquals(120.0, squat.weightKg)
        assertEquals(5, squat.reps)
        assertEquals(first.id, squat.workoutId)
        assertEquals(LocalDate(2025, 3, 1), squat.performedAt.localDate)
    }

    @Test
    fun tc_9_4_1_editingThePrSetRecalculatesThePr() = apiTest {
        // Given squat PR 80 kg × 8 (640); another squat set 100 kg × 5 (500)
        val prWorkout = log("2025-03-01T10:00:00Z", exerciseInput(SQUAT, 8 to 80.0))
        val other = log("2025-03-08T10:00:00Z", exerciseInput(SQUAT, 5 to 100.0))
        assertEquals(prWorkout.id, api.listPersonalRecords().single { it.exerciseId == SQUAT }.workoutId, "given: 80 × 8 is the PR")

        // When the PR set is edited to 80 kg × 6 (480)
        api.updateWorkout(prWorkout.id, workoutInput("2025-03-01T10:00:00Z", exerciseInput(SQUAT, 6 to 80.0)))

        // Then the PR becomes 100 kg × 5 (500)
        val squat = api.listPersonalRecords().single { it.exerciseId == SQUAT }
        assertEquals(100.0, squat.weightKg)
        assertEquals(5, squat.reps)
        assertEquals(500.0, squat.setScore)
        assertEquals(other.id, squat.workoutId)
    }

    @Test
    fun tc_9_4_2_deletingTheOnlyWorkoutOfAnExerciseUnlistsIt() = apiTest {
        // Given Deadlift appears in only one workout
        val workout = log("2025-03-01T10:00:00Z", exerciseInput(DEADLIFT, 5 to 140.0))
        assertTrue(api.listPersonalRecords().any { it.exerciseId == DEADLIFT }, "given: Deadlift is listed")

        // When that workout is deleted
        api.deleteWorkout(workout.id)

        // Then Deadlift is no longer listed on the PR dashboard
        assertTrue(api.listPersonalRecords().none { it.exerciseId == DEADLIFT })
    }

    @Test
    fun tc_10_1_1_editedWorkoutShowsExactlyTheChanges() = apiTest {
        // Given a saved workout dated 8 March with Back Squat 100 × 5
        val saved = log("2025-03-08T10:00:00Z", exerciseInput(SQUAT, 5 to 100.0))

        // When it is changed to 7 March, Back Squat 102.5 × 5, and Leg Press 150 × 10 is added
        api.updateWorkout(
            saved.id,
            workoutInput("2025-03-07T10:00:00Z", exerciseInput(SQUAT, 5 to 102.5), exerciseInput(LEG_PRESS, 10 to 150.0)),
        )

        // Then reopening shows exactly those changes
        val reopened = api.getWorkout(saved.id)
        assertEquals(PerformedAt.parse("2025-03-07T10:00:00Z"), reopened.performedAt)
        assertEquals(LocalDate(2025, 3, 7), reopened.localDate)
        assertEquals(listOf(SQUAT, LEG_PRESS), reopened.exercises.map { it.exerciseId })
        assertEquals(listOf(SetDto(5, 102.5)), reopened.exercises[0].sets)
        assertEquals(listOf(SetDto(10, 150.0)), reopened.exercises[1].sets)
    }

    @Test
    fun tc_11_1_1_aDeletedWorkoutIsGoneEverywhere() = apiTest {
        // Given a workout on 3 March that holds the squat PR and is the latest squat workout
        val earlier = log("2025-03-01T10:00:00Z", exerciseInput(SQUAT, 5 to 80.0))
        val doomed = log("2025-03-03T10:00:00Z", exerciseInput(SQUAT, 5 to 120.0))
        assertEquals(doomed.id, api.listPersonalRecords().single { it.exerciseId == SQUAT }.workoutId, "given: it holds the PR")

        // When it is deleted
        api.deleteWorkout(doomed.id)

        // Then it disappears from the calendar, workout lists, PRs and previous performance
        assertEquals(emptyList(), dotsOn(march3), "calendar")
        val month = api.listWorkouts(LocalDate(2025, 3, 1), LocalDate(2025, 3, 31))
        assertEquals(listOf(earlier.id), month.map { it.id }, "workout lists")
        expectRejected(404, "opening the deleted workout") { api.getWorkout(doomed.id) }
        val pr = api.listPersonalRecords().single { it.exerciseId == SQUAT }
        assertEquals(earlier.id, pr.workoutId, "PRs")
        val previous = api.getPreviousPerformance(SQUAT, PerformedAt.parse("2025-03-10T10:00:00Z"))
        assertEquals(earlier.id, assertNotNull(previous.previous, "a previous performance exists").workoutId, "previous performance")
    }
}

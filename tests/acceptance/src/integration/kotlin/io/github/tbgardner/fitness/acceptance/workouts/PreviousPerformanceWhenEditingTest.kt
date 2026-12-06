package io.github.tbgardner.fitness.acceptance.workouts

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Previous performance of an edited past workout (SPEC-001/US-5.AC-4), through getPreviousPerformance. */
class PreviousPerformanceWhenEditingTest {
    private val squat = "back-squat"

    @Test
    fun tc_5_4_1_editingEarlierWorkoutShowsTheOneBeforeIt() = apiTest {
        // Given squat logged on 1, 8 and 10 March (the dates are fixed in the requests, so no clock is used)
        val first = PerformedAt.parse("2026-03-01T10:00:00Z")
        val eighth = PerformedAt.parse("2026-03-08T10:00:00Z")
        val tenth = PerformedAt.parse("2026-03-10T10:00:00Z")
        val firstSets = listOf(SetDto(5, 100.0), SetDto(5, 105.0), SetDto(3, 110.0))
        val firstWorkout = api.createWorkout(WorkoutInputDto(first, listOf(WorkoutExerciseInputDto(squat, firstSets))))
        val eighthSets = listOf(SetDto(5, 120.0), SetDto(4, 125.0))
        val eighthWorkout = api.createWorkout(WorkoutInputDto(eighth, listOf(WorkoutExerciseInputDto(squat, eighthSets))))
        api.createWorkout(WorkoutInputDto(tenth, listOf(WorkoutExerciseInputDto(squat, listOf(SetDto(6, 130.0))))))

        // When the user edits the 8 March workout (the previous performance before its date, excluding itself)
        val result = api.getPreviousPerformance(squat, before = eighth, excludeWorkoutId = eighthWorkout.id)

        // Then previous performance shows the 1 March sets, not 10 March, and not the 8 March workout itself
        val previous = assertNotNull(result.previous, "a previous performance exists")
        assertEquals(firstWorkout.id, previous.workoutId)
        assertEquals(firstSets, previous.sets)
    }
}

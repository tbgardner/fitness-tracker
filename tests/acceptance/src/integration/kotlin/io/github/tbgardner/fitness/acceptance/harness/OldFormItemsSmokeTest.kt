package io.github.tbgardner.fitness.acceptance.harness

import io.github.tbgardner.fitness.acceptance.support.OldExercise
import io.github.tbgardner.fitness.acceptance.support.OldSet
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.putOldFormWorkout
import io.github.tbgardner.fitness.shared.api.SetDto
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Harness smoke test (PLAN-005/TASK-6; no case id): puts a workout of the old form (no `drop`) into the dev table for the test's
 * fixed account and reads it back through getWorkout on dev. It asserts nothing of what this change adds.
 */
class OldFormItemsSmokeTest {
    @Test
    fun `old form smoke test a workout put into the table is read back through getWorkout`() = apiTest {
        val id = "0b5f3c1e-6a52-4f0e-9d3a-5a1f7e2c9b10"
        putOldFormWorkout(
            workoutId = id,
            performedAt = "2026-06-01T10:00:00Z",
            localDate = "2026-06-01",
            exercises = listOf(OldExercise("back-squat", listOf(OldSet(5, 100.0), OldSet(3, 110.0)))),
            mainMuscleGroups = listOf("legs"),
        )

        val read = api.getWorkout(id)

        assertEquals(id, read.id, "the workout put into the table is the one read")
        assertEquals("back-squat", read.exercises.single().exerciseId)
        assertEquals(listOf(SetDto(5, 100.0), SetDto(3, 110.0)), read.exercises.single().sets, "the sets read as they were put")
    }
}

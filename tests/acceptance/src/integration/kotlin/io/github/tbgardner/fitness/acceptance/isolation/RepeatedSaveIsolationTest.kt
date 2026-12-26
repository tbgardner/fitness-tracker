package io.github.tbgardner.fitness.acceptance.isolation

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.asOtherUser
import io.github.tbgardner.fitness.acceptance.support.createWorkoutJson
import io.github.tbgardner.fitness.acceptance.support.dayBeforeToday
import io.github.tbgardner.fitness.acceptance.support.newWorkoutId
import io.github.tbgardner.fitness.acceptance.support.workout
import io.github.tbgardner.fitness.acceptance.support.workoutJson
import io.github.tbgardner.fitness.shared.api.SetDto
import kotlin.test.Test
import kotlin.test.assertEquals

/** Data isolation of createWorkout with an id (no case id; ARCH-005 §9, D-1): the same id in another account is another key. */
class RepeatedSaveIsolationTest {
    @Test
    fun tst_005_isolation_userBCreatesAWorkoutWithTheIdOfUserAs() = apiTest("user.a@example.com") {
        val a = this
        // Given user A has a workout with id W
        val day = dayBeforeToday(4)
        val w = newWorkoutId()
        val aWorkout = createWorkoutJson(workoutJson(w, day, "back-squat", 5 to 100.0)).workout("A creates W")

        asOtherUser("user.b@example.com") {
            // When user B creates a workout with the id W
            val bWorkout = createWorkoutJson(workoutJson(w, day, "barbell-bench-press", 8 to 50.0)).workout("B creates W")

            // Then user B has one workout of their own, with B's content
            assertEquals(listOf(w), api.listWorkouts(day, day).map { it.id }, "B has one workout")
            assertEquals(bWorkout, api.getWorkout(w), "B's workout is B's own")
            assertEquals("barbell-bench-press", bWorkout.exercises.single().exerciseId)
            assertEquals(listOf(SetDto(8, 50.0)), bWorkout.exercises.single().sets)
        }

        // And user A's workout is unchanged
        assertEquals(aWorkout, a.api.getWorkout(w), "A's workout is unchanged")
        assertEquals(listOf(w), a.api.listWorkouts(day, day).map { it.id }, "A still has one workout")
    }
}

package io.github.tbgardner.fitness.acceptance.workouts

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.apiUser
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Previous performance of an edited past workout (SPEC-001/US-5.AC-4), through getPreviousPerformance. */
class PreviousPerformanceWhenEditingTest {
    @Test
    fun tc_5_4_1_editingEarlierWorkoutShowsTheOneBeforeIt() = apiTest {
        // Given squat logged on 1, 8 and 10 March (the clock is explicit: all dates are given in the requests)
        val user = apiUser()
        val squat = "back-squat"
        val first = "2026-03-01T10:00:00+00:00"
        val eighth = "2026-03-08T10:00:00+00:00"
        val tenth = "2026-03-10T10:00:00+00:00"
        val firstSets = listOf(5 to 100.0, 5 to 105.0, 3 to 110.0)
        val firstId = user.logWorkout(first, squat, firstSets)
        val eighthId = user.logWorkout(eighth, squat, listOf(5 to 120.0, 4 to 125.0))
        user.logWorkout(tenth, squat, listOf(6 to 130.0))

        // When the user edits the 8 March workout (the app asks for the previous performance before its date, excluding itself)
        val answer = user.previousPerformance(squat, before = eighth, excludeWorkoutId = eighthId)

        // Then previous performance shows the 1 March sets, not 10 March, and not the 8 March workout itself
        assertEquals(200, answer.status)
        val previous = answer.body!!.jsonObject.getValue("previous").jsonObject
        assertEquals(firstId, previous.getValue("workoutId").jsonPrimitive.content)
        val sets = previous.getValue("sets").jsonArray.map { it.jsonObject.reps() to it.jsonObject.weight() }
        assertEquals(firstSets, sets)
    }

    private fun JsonObject.reps(): Int = getValue("reps").jsonPrimitive.intOrNull!!

    private fun JsonObject.weight(): Double = getValue("weightKg").jsonPrimitive.doubleOrNull!!
}

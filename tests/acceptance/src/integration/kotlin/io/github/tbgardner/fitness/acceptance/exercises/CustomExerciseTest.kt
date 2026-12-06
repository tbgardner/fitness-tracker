package io.github.tbgardner.fitness.acceptance.exercises

import io.github.tbgardner.fitness.acceptance.support.DUPLICATE_NAME_MESSAGE
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.apiUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Creating custom exercises that are unique per user, ignoring case (SPEC-001/US-7.AC-3, US-7.AC-5). */
class CustomExerciseTest {
    @Test
    fun tc_7_3_1_catalogueNameInOtherCaseIsBlocked() = apiTest {
        // Given the catalogue contains Barbell Bench Press
        val user = apiUser()
        assertTrue(user.listExercises().any { it.name == "Barbell Bench Press" && it.source == "catalogue" }, "given: the catalogue has it")

        // When a user creates a custom exercise named "barbell bench press"
        val answer = user.createExercise("barbell bench press", "chest")

        // Then creation is blocked with "An exercise with this name already exists"
        assertEquals(409, answer.status)
        assertEquals("DUPLICATE_NAME", answer.code)
        assertEquals(DUPLICATE_NAME_MESSAGE, answer.message)
    }

    @Test
    fun tc_7_3_2_ownNameInOtherCaseIsBlocked() = apiTest {
        // Given the user already created Landmine Press
        val user = apiUser()
        assertEquals(201, user.createExercise("Landmine Press", "shoulders").status, "given: Landmine Press is created")

        // When they create "LANDMINE PRESS"
        val answer = user.createExercise("LANDMINE PRESS", "shoulders")

        // Then creation is blocked with "An exercise with this name already exists"
        assertEquals(409, answer.status)
        assertEquals("DUPLICATE_NAME", answer.code)
        assertEquals(DUPLICATE_NAME_MESSAGE, answer.message)
    }

    @Test
    fun tc_7_3_3_sameNameForAnotherUserIsCreated() = apiTest {
        // Given user A created Landmine Press
        val a = apiUser("user.a@example.com")
        val b = apiUser("user.b@example.com")
        assertEquals(201, a.createExercise("Landmine Press", "shoulders").status, "given: user A created Landmine Press")

        // When user B creates Landmine Press
        val answer = b.createExercise("Landmine Press", "shoulders")

        // Then it is created for user B
        assertEquals(201, answer.status)
        assertEquals(listOf("Landmine Press"), b.listExercises().filter { it.source == "custom" }.map { it.name })
    }

    @Test
    fun tc_7_5_1_exerciseWithoutSecondaryGroupIsSavedAndListed() = apiTest {
        // Given a logged-in user
        val user = apiUser()

        // When they create Sled Push with main legs and no secondary group
        val answer = user.createExercise("Sled Push", "legs")

        // Then it is saved and appears in their exercise picker
        assertEquals(201, answer.status)
        val listed = user.listExercises().filter { it.name == "Sled Push" }
        assertEquals(1, listed.size)
        assertEquals("legs", listed.single().mainMuscleGroup)
        assertEquals(null, listed.single().secondaryMuscleGroup)
        assertEquals("custom", listed.single().source)
    }
}

package io.github.tbgardner.fitness.acceptance.exercises

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.asOtherUser
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.customExercises
import io.github.tbgardner.fitness.acceptance.support.expectDuplicate
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Creating custom exercises that are unique per user, ignoring case (SPEC-001/US-7.AC-3, US-7.AC-5). */
class CustomExerciseTest {
    @Test
    fun tc_7_3_1_catalogueNameInOtherCaseIsBlocked() = apiTest {
        // Given the catalogue contains Barbell Bench Press
        assertTrue(
            api.listExercises().any { it.name == "Barbell Bench Press" && it.source == ExerciseSource.CATALOGUE },
            "given: the catalogue has it",
        )

        // When a user creates a custom exercise named "barbell bench press"
        // Then creation is blocked with "An exercise with this name already exists"
        expectDuplicate("barbell bench press", "chest")
    }

    @Test
    fun tc_7_3_2_ownNameInOtherCaseIsBlocked() = apiTest {
        // Given the user already created Landmine Press
        create("Landmine Press", "shoulders")

        // When they create "LANDMINE PRESS"
        // Then creation is blocked with "An exercise with this name already exists"
        expectDuplicate("LANDMINE PRESS", "shoulders")
    }

    @Test
    fun tc_7_3_3_sameNameForAnotherUserIsCreated() = apiTest("user.a@example.com") {
        // Given user A created Landmine Press
        create("Landmine Press", "shoulders")

        // When user B creates Landmine Press
        val namesOfB = asOtherUser("user.b@example.com") {
            create("Landmine Press", "shoulders")

            // Then it is created for user B
            customExercises().map { it.name }
        }
        assertEquals(listOf("Landmine Press"), namesOfB)
    }

    @Test
    fun tc_7_5_1_exerciseWithoutSecondaryGroupIsSavedAndListed() = apiTest {
        // Given a logged-in user
        // When they create Sled Push with main legs and no secondary group
        create("Sled Push", "legs")

        // Then it is saved and appears in their exercise picker
        val listed = api.listExercises().filter { it.name == "Sled Push" }
        assertEquals(1, listed.size)
        assertEquals(MuscleGroup.LEGS, listed.single().mainMuscleGroup)
        assertNull(listed.single().secondaryMuscleGroup)
        assertEquals(ExerciseSource.CUSTOM, listed.single().source)
    }
}

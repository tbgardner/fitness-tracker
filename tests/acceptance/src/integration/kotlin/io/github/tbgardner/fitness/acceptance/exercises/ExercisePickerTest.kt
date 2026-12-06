package io.github.tbgardner.fitness.acceptance.exercises

import io.github.tbgardner.fitness.acceptance.support.Catalogue
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.apiUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The exercise picker: SPEC-001/US-6.AC-1 (TC-6.1.1) and SPEC-001/US-6.AC-4 (TC-6.4.1), through listExercises. */
class ExercisePickerTest {
    private val groups = listOf("chest", "back", "legs", "shoulders", "arms", "core")

    @Test
    fun tc_6_1_1_pickerListsCatalogueAndOwnExercisesWithMainMuscleGroup() = apiTest {
        // Given a user with one custom exercise, Landmine Press
        val user = apiUser()
        assertEquals(201, user.createExercise("Landmine Press", "shoulders").status, "given: Landmine Press is created")

        // When the exercise picker opens
        val listed = user.listExercises()

        // Then it lists the 59 catalogue exercises and Landmine Press, each with its main muscle group
        val catalogue = Catalogue.exercises
        assertEquals(59, catalogue.size, "the approved catalogue has 59 exercises")
        val listedCatalogue = listed.filter { it.source == "catalogue" }
        assertEquals(catalogue.map { Triple(it.id, it.name, it.main) }.toSet(), listedCatalogue.map { Triple(it.id, it.name, it.mainMuscleGroup) }.toSet())
        assertEquals(59, listedCatalogue.size)
        val custom = listed.filter { it.source == "custom" }
        assertEquals(listOf("Landmine Press"), custom.map { it.name })
        assertEquals("shoulders", custom.single().mainMuscleGroup)
        assertEquals(60, listed.size)
        listed.forEach { assertTrue(it.mainMuscleGroup in groups, "each exercise has a main muscle group") }
    }

    @Test
    fun tc_6_4_1_newUserSeesExactlyTheApprovedCatalogue() = apiTest {
        // Given the approved catalogue DES-001-catalogue.yaml
        val catalogue = Catalogue.exercises
        assertEquals(59, catalogue.size, "given: the approved catalogue has 59 exercises")

        // When a new user opens the exercise picker
        val listed = apiUser().listExercises()

        // Then exactly those 59 exercises are listed, with at least one for each of the six main muscle groups
        assertEquals(catalogue.map { Triple(it.id, it.name, it.main) }.sortedBy { it.first }, listed.map { Triple(it.id, it.name, it.mainMuscleGroup) }.sortedBy { it.first })
        groups.forEach { group ->
            assertNotNull(listed.firstOrNull { it.mainMuscleGroup == group }, "at least one exercise for $group")
        }
    }
}

package io.github.tbgardner.fitness.acceptance.exercises

import io.github.tbgardner.fitness.acceptance.support.Catalogue
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.wire
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The exercise picker: SPEC-001/US-6.AC-1 (TC-6.1.1) and SPEC-001/US-6.AC-4 (TC-6.4.1), through listExercises. */
class ExercisePickerTest {
    @Test
    fun tc_6_1_1_pickerListsCatalogueAndOwnExercisesWithMainMuscleGroup() = apiTest {
        // Given a user with one custom exercise, Landmine Press
        create("Landmine Press", "shoulders")

        // When the exercise picker opens
        val listed = api.listExercises()

        // Then it lists the 59 catalogue exercises and Landmine Press, each with its main muscle group
        val catalogue = Catalogue.exercises
        assertEquals(59, catalogue.size, "the approved catalogue has 59 exercises")
        val listedCatalogue = listed.filter { it.source == ExerciseSource.CATALOGUE }
        assertEquals(
            catalogue.map { Triple(it.id, it.name, it.main) }.toSet(),
            listedCatalogue.map { Triple(it.id, it.name, it.mainMuscleGroup.wire) }.toSet(),
        )
        assertEquals(59, listedCatalogue.size)
        val custom = listed.filter { it.source == ExerciseSource.CUSTOM }
        assertEquals(listOf("Landmine Press"), custom.map { it.name })
        assertEquals(MuscleGroup.SHOULDERS, custom.single().mainMuscleGroup)
        assertEquals(60, listed.size)
    }

    @Test
    fun tc_6_4_1_newUserSeesExactlyTheApprovedCatalogue() = apiTest {
        // Given the approved catalogue DES-001-catalogue.yaml
        val catalogue = Catalogue.exercises
        assertEquals(59, catalogue.size, "given: the approved catalogue has 59 exercises")

        // When a new user opens the exercise picker
        val listed = api.listExercises()

        // Then exactly those 59 exercises are listed, with at least one for each of the six main muscle groups
        assertEquals(
            catalogue.map { Triple(it.id, it.name, it.main) }.sortedBy { it.first },
            listed.map { Triple(it.id, it.name, it.mainMuscleGroup.wire) }.sortedBy { it.first },
        )
        MuscleGroup.entries.forEach { group ->
            assertTrue(listed.any { it.mainMuscleGroup == group }, "at least one exercise for ${group.wire}")
        }
    }
}

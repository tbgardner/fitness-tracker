package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.validation.normaliseExerciseName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// PLAN-001/TASK-31: the bundled catalogue (DES-001-catalogue.yaml; SPEC-001/US-6.AC-4).
class CatalogueTest {
    private val catalogue = Catalogue.bundled()

    @Test
    fun theBundledCatalogueHas59ExercisesWithUniqueIdsAndNamesAndEveryMuscleGroup() {
        assertEquals(59, catalogue.exercises.size)
        assertEquals(59, catalogue.exercises.map { it.id }.toSet().size)
        assertEquals(59, catalogue.names.map(::normaliseExerciseName).toSet().size)
        assertEquals(MuscleGroup.entries.toSet(), catalogue.exercises.map { it.mainMuscleGroup }.toSet())
    }

    @Test
    fun anEntryIsReadWithItsMuscleGroups() {
        assertEquals(
            Exercise("barbell-bench-press", "Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS, ExerciseSource.CATALOGUE),
            catalogue.exercises.first(),
        )
        assertEquals(null, catalogue.exercises.single { it.id == "dumbbell-fly" }.secondaryMuscleGroup)
    }

    @Test
    fun anUnknownKeyFails() {
        assertFailsWith<IllegalArgumentException> {
            Catalogue.parse("exercises:\n  - { id: a, name: A, main: core, secondary: null, retired: true }")
        }
    }
}

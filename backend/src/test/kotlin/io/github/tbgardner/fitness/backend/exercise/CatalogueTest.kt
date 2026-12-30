package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.validation.normaliseExerciseName
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// PLAN-001/TASK-31: the bundled catalogue (ARCH-005-catalogue.yaml; CP-005/US-4.AC-1).
class CatalogueTest {
    private val catalogue = Catalogue.bundled()

    @Test
    fun theBundledCatalogueHas60ExercisesWithUniqueIdsAndNamesAndEveryMuscleGroup() {
        assertEquals(60, catalogue.exercises.size)
        assertEquals(60, catalogue.exercises.map { it.id }.toSet().size)
        assertEquals(60, catalogue.names.map(::normaliseExerciseName).toSet().size)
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
            Catalogue.parse("exercises:\n  - { id: a, name: A, main: core, secondary: null, rest: 60, retired: true }")
        }
    }

    @Test
    fun noIdOfARCH001sCatalogueChangedAndPushUpIsTheOnlyNewOne() {
        // The tests run in backend/; the approved catalogue of ARCH-001 is archived at the repository's root.
        val before = Catalogue.parse(withRest(File("../sdlc/archive/fitness-tracker/ARCH-001-catalogue.yaml").readText()))

        assertEquals(before.exercises.map { it.id }.toSet() + "push-up", catalogue.exercises.map { it.id }.toSet())
        for (old in before.exercises) {
            val now = catalogue.exercises.single { it.id == old.id }
            assertEquals(old.mainMuscleGroup, now.mainMuscleGroup)
            assertEquals(old.secondaryMuscleGroup, now.secondaryMuscleGroup)
        }
    }

    @Test
    fun theFourBodyweightExercisesKeepTheOldIdsUnderTheNewNames() {
        val bodyweight = catalogue.exercises.filter { it.bodyweight }.associate { it.id to it.name }

        assertEquals(
            mapOf("weighted-pull-up" to "Pull-Up", "weighted-chin-up" to "Chin-Up", "weighted-dip" to "Dip", "push-up" to "Push-Up"),
            bodyweight,
        )
        assertEquals(bodyweight.keys, catalogue.bodyweightIds)
        assertEquals(
            emptyList(),
            catalogue.names.filter {
                it.startsWith("Weighted Pull") ||
                    it.startsWith("Weighted Chin") ||
                    it == "Weighted Dip"
            },
        )
    }

    @Test
    fun everyEntryHasARestOf180Or120Or60Seconds() {
        assertEquals(60, catalogue.restSeconds.size)
        assertEquals(setOf(180, 120, 60), catalogue.restSeconds.values.toSet())
        assertEquals(180, catalogue.restSeconds["barbell-bench-press"])
        assertEquals(120, catalogue.restSeconds["push-up"])
        assertEquals(60, catalogue.restSeconds["dumbbell-fly"])
    }

    @Test
    fun anEntryWithoutRestIsRefused() {
        assertFailsWith<IllegalArgumentException> {
            Catalogue.parse("exercises:\n  - { id: a, name: A, main: core, secondary: null }")
        }
    }

    @Test
    fun anEntryWithARestOutsideBR4IsRefused() {
        assertFailsWith<IllegalArgumentException> {
            Catalogue.parse("exercises:\n  - { id: a, name: A, main: core, secondary: null, rest: 90 }")
        }
    }

    @Test
    fun idNameMuscleGroupsAndBodyweightMarkAreUnchangedFromARCH005() {
        val before = Catalogue.parse(withRest(File("../sdlc/artifacts/logging-and-calendar/ARCH-005-catalogue.yaml").readText()))

        assertEquals(before.exercises, catalogue.exercises)
    }

    /** The catalogues before ARCH-006 have no `rest`; give each entry one so that they can still be read for comparison. */
    private fun withRest(yaml: String) = yaml.lines().joinToString("\n") {
        if (it.trimStart().startsWith("- {") && it.trimEnd().endsWith("}")) it.trimEnd().removeSuffix("}") + ", rest: 60 }" else it
    }
}

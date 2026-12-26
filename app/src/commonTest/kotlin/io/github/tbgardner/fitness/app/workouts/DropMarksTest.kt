package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals

/** The drop marks of a draft after a set is removed (CP-005/US-5.AC-5, AC-6, ARCH-005 D-2). */
class DropMarksTest {
    private fun entry(vararg sets: Triple<String, String, Boolean>) = ExerciseDraft(
        ExerciseDto("lat", "Lat Pulldown", MuscleGroup.BACK, null, ExerciseSource.CATALOGUE, bodyweight = false),
    ).also { e ->
        sets.forEach { (reps, weight, drop) ->
            e.sets += SetDraft().apply {
                this.reps = reps
                this.weight = weight
                this.drop = drop
            }
        }
    }

    private fun ExerciseDraft.marks() = sets.map { it.drop }

    @Test
    fun `removing set 2 leaves the former set 3 a drop of set 1`() {
        val e = entry(Triple("8", "60", false), Triple("6", "40", true), Triple("5", "30", true))
        e.removeSet(e.sets[1])
        assertEquals(listOf(false, true), e.marks())
        assertEquals("5", e.sets[1].reps)
    }

    @Test
    fun `removing set 1 makes the former set 2 set 1 and no drop`() {
        val e = entry(Triple("8", "60", false), Triple("6", "40", true), Triple("5", "30", true))
        e.removeSet(e.sets[0])
        assertEquals(listOf(false, true), e.marks())
        assertEquals("6", e.sets[0].reps)
    }

    @Test
    fun `a mark on a first set is not saved`() {
        val e = entry(Triple("", "", false), Triple("6", "40", true), Triple("5", "30", true))
        assertEquals(listOf(false, true), e.dropsToSave())
    }
}

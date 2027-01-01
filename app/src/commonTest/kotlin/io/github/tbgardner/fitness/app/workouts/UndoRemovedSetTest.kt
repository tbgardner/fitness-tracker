@file:OptIn(kotlin.time.ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

/** What "Undo" puts back after a set was removed (CP-010/US-4.AC-2, AC-4, ARCH-010 D-5). */
class UndoRemovedSetTest {
    private val lat = ExerciseDto("lat", "Lat Pulldown", MuscleGroup.BACK, null, ExerciseSource.CATALOGUE, bodyweight = false)

    private fun entry(vararg sets: Triple<String, String, Boolean>) = ExerciseDraft(lat).also { e ->
        sets.forEach { (reps, weight, drop) ->
            e.sets += SetDraft().apply {
                this.reps = reps
                this.weight = weight
                this.drop = drop
            }
        }
    }

    private fun dropSet() = entry(Triple("8", "60", false), Triple("6", "40", true), Triple("5", "30", true))

    private fun ExerciseDraft.texts() = sets.map { "${it.reps}x${it.weight}${if (it.drop) "d" else ""}" }

    private val dropSetTexts = listOf("8x60", "6x40d", "5x30d")

    @Test
    fun `undo puts the first set of a drop set back and the second is a drop again`() {
        val e = dropSet()
        val removed = assertNotNull(e.removeSet(e.sets[0]))
        assertEquals(listOf("6x40", "5x30d"), e.texts())
        e.restoreSet(removed)
        assertEquals(dropSetTexts, e.texts())
    }

    @Test
    fun `undo puts the middle set of a drop set back`() {
        val e = dropSet()
        val removed = assertNotNull(e.removeSet(e.sets[1]))
        assertEquals(listOf("8x60", "5x30d"), e.texts())
        e.restoreSet(removed)
        assertEquals(dropSetTexts, e.texts())
    }

    @Test
    fun `undo puts the last set of a drop set back`() {
        val e = dropSet()
        val removed = assertNotNull(e.removeSet(e.sets[2]))
        assertEquals(listOf("8x60", "6x40d"), e.texts())
        e.restoreSet(removed)
        assertEquals(dropSetTexts, e.texts())
    }

    @Test
    fun `undo puts back the very set with its set time`() {
        val e = dropSet()
        val second = e.sets[1]
        second.finished = true
        second.finishedAt = Instant.fromEpochSeconds(1_000)
        val removed = assertNotNull(e.removeSet(second))
        e.restoreSet(removed)
        assertSame(second, e.sets[1])
        assertEquals(Instant.fromEpochSeconds(1_000), e.sets[1].finishedAt)
        assertTrue(e.sets[1].finished)
    }

    @Test
    fun `an exercise shorter now gets the set at its end`() {
        val e = entry(Triple("5", "100", false), Triple("5", "105", false), Triple("5", "110", false), Triple("5", "115", false))
        val removed = assertNotNull(e.removeSet(e.sets[3]))
        e.sets.removeAt(2)
        e.sets.removeAt(1)
        e.restoreSet(removed)
        assertEquals(listOf("5x100", "5x115"), e.texts())
    }

    @Test
    fun `a set entered in the meantime stays and the removed set returns to its place`() {
        val e = entry(Triple("5", "100", false), Triple("5", "105", false), Triple("5", "110", false))
        val removed = assertNotNull(e.removeSet(e.sets[1]))
        e.sets += SetDraft().apply {
            reps = "5"
            weight = "120"
        }
        e.restoreSet(removed)
        assertEquals(listOf("5x100", "5x105", "5x110", "5x120"), e.texts())
    }

    @Test
    fun `the mark of the set after a removed first set comes back when it still follows it`() {
        val e = dropSet()
        val removed = assertNotNull(e.removeSet(e.sets[0]))
        e.sets.removeAt(1)
        e.restoreSet(removed)
        assertEquals(listOf("8x60", "6x40d"), e.texts())
    }

    @Test
    fun `a full exercise can't take its set back but a shorter one can`() {
        val draft = WorkoutDraft(Instant.fromEpochSeconds(0), kotlinx.datetime.TimeZone.UTC)
        val e = draft.addExercise(lat)!!
        repeat(50) { draft.addSet(e) }
        val removed = assertNotNull(e.removeSet(e.sets[10]))
        assertTrue(draft.canRestoreSet(e))
        draft.addSet(e)
        assertFalse(draft.canRestoreSet(e))
        assertEquals(50, e.sets.size)
        assertNotNull(removed)
    }

    @Test
    fun `an exercise that left the workout can't take a set back`() {
        val draft = WorkoutDraft(Instant.fromEpochSeconds(0), kotlinx.datetime.TimeZone.UTC)
        val e = draft.addExercise(lat)!!
        draft.addSet(e)
        draft.exercises.remove(e)
        assertFalse(draft.canRestoreSet(e))
    }

    @Test
    fun `the line says what was removed`() {
        assertEquals("5 × 105 removed", removedLineOf(set("5", "105")))
        assertEquals("8 × 92.5 removed", removedLineOf(set("8", "92.5")))
        assertEquals("8 reps removed", removedLineOf(set("8", "")))
        assertEquals("1 rep removed", removedLineOf(set("1", "")))
        assertEquals("92.5 kg removed", removedLineOf(set("", "92.5")))
    }

    @Test
    fun `an empty set gets no line`() {
        assertNull(removedLineOf(SetDraft()))
        assertNull(removedLineOf(SetDraft(bodyweight = true)))
    }

    private fun set(reps: String, weight: String) = SetDraft().apply {
        this.reps = reps
        this.weight = weight
    }

    private fun <T : Any> assertNotNull(value: T?): T = kotlin.test.assertNotNull(value)
}

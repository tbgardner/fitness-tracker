@file:OptIn(kotlin.time.ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

/** What "Undo" puts back after an exercise was removed (CP-010/US-4.AC-3, ARCH-010 D-5). */
class UndoRemovedExerciseTest {
    private fun dto(id: String, name: String) = ExerciseDto(id, name, MuscleGroup.BACK, null, ExerciseSource.CATALOGUE, bodyweight = false)

    private val squat = dto("squat", "Back Squat")
    private val lat = dto("lat", "Lat Pulldown")
    private val fly = dto("fly", "Dumbbell Fly")

    private fun draft() = WorkoutDraft(Instant.fromEpochSeconds(0), TimeZone.UTC).also {
        it.addExercise(squat)
        val e = it.addExercise(lat)!!
        e.sets += SetDraft().apply {
            reps = "10"
            weight = "60"
        }
        e.sets += SetDraft().apply {
            reps = "10"
            weight = "65"
        }
        it.addExercise(fly)
    }

    @Test
    fun `an exercise comes back between the others with its sets, open as before`() {
        val d = draft()
        val lat = d.exercises[1]
        d.openEntry = lat
        val removed = assertNotNull(d.removeExercise(lat))
        assertEquals(listOf("Back Squat", "Dumbbell Fly"), d.exercises.map { it.exercise.name })
        assertNull(d.openEntry)
        assertTrue(d.canRestoreExercise(removed))
        d.restoreExercise(removed)
        assertEquals(listOf("Back Squat", "Lat Pulldown", "Dumbbell Fly"), d.exercises.map { it.exercise.name })
        assertSame(lat, d.exercises[1])
        assertEquals(listOf("10x60", "10x65"), lat.sets.map { "${it.reps}x${it.weight}" })
        assertSame(lat, d.openEntry)
    }

    @Test
    fun `an exercise that was closed stays closed`() {
        val d = draft()
        d.openEntry = d.exercises[0]
        val removed = assertNotNull(d.removeExercise(d.exercises[1]))
        d.restoreExercise(removed)
        assertSame(d.exercises[0], d.openEntry)
    }

    @Test
    fun `an exercise added again can't be brought back`() {
        val d = draft()
        val removed = assertNotNull(d.removeExercise(d.exercises[1]))
        d.addExercise(lat)
        assertFalse(d.canRestoreExercise(removed))
    }

    @Test
    fun `a workout with 40 exercises can't take one back`() {
        val d = WorkoutDraft(Instant.fromEpochSeconds(0), TimeZone.UTC)
        repeat(40) { d.addExercise(dto("e$it", "Exercise $it")) }
        val removed = assertNotNull(d.removeExercise(d.exercises[5]))
        assertTrue(d.canRestoreExercise(removed))
        d.addExercise(dto("new", "New"))
        assertFalse(d.canRestoreExercise(removed))
    }

    @Test
    fun `a shorter workout gets the exercise at its end`() {
        val d = draft()
        val removed = assertNotNull(d.removeExercise(d.exercises[2]))
        d.exercises.removeAt(1)
        d.restoreExercise(removed)
        assertEquals(listOf("Back Squat", "Dumbbell Fly"), d.exercises.map { it.exercise.name })
    }

    @Test
    fun `the line names the exercise`() {
        assertEquals("Lat Pulldown removed", removedExerciseLine(ExerciseDraft(lat)))
    }
}

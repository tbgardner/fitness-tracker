package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Where "Next field" goes (CP-010/US-5.AC-1, AC-3, ARCH-010 D-3, PLAN-010/TASK-29): TC-5.1.1, TC-5.3.1 and TC-5.3.2 on the draft. */
@OptIn(ExperimentalTime::class)
class NextFieldTest {
    private val draft = WorkoutDraft(Instant.fromEpochSeconds(1_800_000_000), TimeZone.UTC)

    private fun exercise(id: String) = draft.addExercise(ExerciseDto(id, id, MuscleGroup.LEGS, source = ExerciseSource.CATALOGUE))!!

    private fun ExerciseDraft.fill(count: Int, reps: String = "5", weight: String = "100") {
        repeat(count) {
            sets += SetDraft().also { s ->
                s.reps = reps
                s.weight = weight
            }
        }
    }

    @Test
    fun fromTheRepsTheNextFieldIsTheWeightOfTheSameSet() {
        val squat = exercise("squat").also { it.sets += SetDraft() }
        val next = nextField(draft, SetField(squat, squat.sets[0], reps = true))!!
        assertSame(squat.sets[0], next.set)
        assertEquals(false, next.reps)
    }

    @Test
    fun fromTheWeightOfACompleteLastSetTheNextFieldIsTheRepsOfTheSetLeavingAdds() {
        val squat = exercise("squat").also { it.fill(1) }
        val next = nextField(draft, SetField(squat, squat.sets[0], reps = false))!!
        assertNull(next.set)
        assertEquals(true, next.reps)
        // Once the field is left, the set is there.
        draft.addNextSet(squat, squat.sets[0])
        assertSame(squat.sets[1], nextField(draft, SetField(squat, squat.sets[0], reps = false))!!.set)
    }

    @Test
    fun fromTheWeightOfASetWithASetBelowItTheNextFieldIsItsReps() {
        val squat = exercise("squat").also { it.fill(3) }
        val next = nextField(draft, SetField(squat, squat.sets[0], reps = false))!!
        assertSame(squat.sets[1], next.set)
        assertEquals(true, next.reps)
    }

    @Test
    fun after50SetsItSkipsFilledExercisesAndGoesToTheFirstEmptyFieldOfAClosedOne() {
        val squat = exercise("squat").also { it.fill(50) }
        val lat = exercise("lat").also { it.fill(2) }
        val fly = exercise("fly").also { it.fill(1, weight = "") }
        draft.openEntry = squat
        val next = nextField(draft, SetField(squat, squat.sets.last(), reps = false))!!
        assertSame(fly, next.entry)
        assertSame(fly.sets[0], next.set)
        assertEquals(false, next.reps)
        assertSame(lat, draft.exercises[1])
    }

    @Test
    fun anExerciseAboveIsNotLookedAt() {
        val fly = exercise("fly").also { it.fill(1, weight = "") }
        val squat = exercise("squat").also { it.fill(50) }
        assertNull(nextField(draft, SetField(squat, squat.sets.last(), reps = false)))
        assertSame(fly, draft.exercises[0])
    }

    @Test
    fun withoutAFurtherFieldThereIsNoNextField() {
        val squat = exercise("squat").also { it.fill(50) }
        assertNull(nextField(draft, SetField(squat, squat.sets.last(), reps = false)))
    }

    @Test
    fun anIncompleteLastSetAddsNothingAndTheNextExerciseWithAnEmptyFieldIsUsed() {
        val squat = exercise("squat").also { it.fill(1, weight = "") }
        val lat = exercise("lat").also { it.sets += SetDraft() }
        val next = nextField(draft, SetField(squat, squat.sets[0], reps = false))!!
        assertSame(lat, next.entry)
        assertEquals(true, next.reps)
    }
}

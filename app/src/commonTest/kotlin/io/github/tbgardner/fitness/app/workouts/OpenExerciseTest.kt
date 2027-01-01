package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Which exercise is open (ARCH-010 D-4, CP-010/US-8): the draft's rule, the stored form and the line of a closed exercise. */
@OptIn(ExperimentalTime::class)
class OpenExerciseTest {
    private fun exercise(id: String, name: String) =
        ExerciseDto(id, name, MuscleGroup.CHEST, null, ExerciseSource.CATALOGUE, bodyweight = false)

    private fun draft() = WorkoutDraft(Instant.fromEpochSeconds(1_798_214_700), TimeZone.UTC)

    private fun ExerciseDraft.set(reps: String, weight: String) {
        sets += SetDraft().apply {
            this.reps = reps
            this.weight = weight
        }
    }

    @Test
    fun `adding an exercise opens it and closes the one open`() {
        val draft = draft()
        val bench = draft.addExercise(exercise("bench", "Barbell Bench Press"))
        assertSame(bench, draft.openEntry)
        val fly = draft.addExercise(exercise("fly", "Dumbbell Fly"))
        assertSame(fly, draft.openEntry)
        assertSame(bench, draft.addExercise(exercise("bench", "Barbell Bench Press")))
        assertSame(bench, draft.openEntry)
    }

    @Test
    fun `the open exercise is kept with a new workout and comes back open`() {
        val draft = draft()
        val bench = draft.addExercise(exercise("bench", "Barbell Bench Press"))!!
        bench.set("10", "82.5")
        draft.addExercise(exercise("fly", "Dumbbell Fly"))
        draft.openEntry = bench
        val stored = draft.toStored()
        assertEquals("bench", stored.openExerciseId)
        assertEquals("bench", restore(stored, TimeZone.UTC).openEntry?.exercise?.id)
    }

    @Test
    fun `a draft without an open exercise opens its last one`() {
        val draft = draft()
        draft.addExercise(exercise("bench", "Barbell Bench Press"))
        draft.addExercise(exercise("fly", "Dumbbell Fly"))
        val earlier = draft.toStored().copy(openExerciseId = null)
        assertEquals("fly", restore(earlier, TimeZone.UTC).openEntry?.exercise?.id)
    }

    @Test
    fun `the changes to a saved workout keep no open exercise`() {
        val draft = draft()
        draft.addExercise(exercise("bench", "Barbell Bench Press"))
        assertNull(draft.toStored(DraftKind.EDIT).openExerciseId)
    }

    @Test
    fun `a saved workout opens its only exercise and none of several`() {
        val draft = draft()
        draft.addExercise(exercise("bench", "Barbell Bench Press"))
        draft.openOnlyExercise()
        assertSame(draft.exercises[0], draft.openEntry)
        draft.addExercise(exercise("fly", "Dumbbell Fly"))
        draft.openOnlyExercise()
        assertNull(draft.openEntry)
    }

    @Test
    fun `a closed exercise says its filled sets`() {
        val entry = ExerciseDraft(exercise("lat", "Lat Pulldown"))
        assertEquals("No sets yet", closedExerciseLine(entry))
        entry.set("10", "60")
        entry.sets += SetDraft()
        assertEquals("1 set · 10 × 60", closedExerciseLine(entry))
        entry.set("8", "92.5")
        assertEquals("2 sets · 10 × 60, 8 × 92.5", closedExerciseLine(entry))
    }
}

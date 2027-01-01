@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class TimeBetweenSetsTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private fun exercise(id: String, name: String) = ExerciseDto(id, name, MuscleGroup.LEGS, null, ExerciseSource.CATALOGUE)

    private fun ExerciseDraft.set(seconds: Long?, drop: Boolean = false) {
        sets += SetDraft().apply {
            reps = "5"
            weight = "100"
            this.drop = drop
            finishedAt = seconds?.let { start + it.seconds }
        }
    }

    @Test
    fun `shows since the last set, and since the last set of another exercise`() {
        val draft = WorkoutDraft(start, TimeZone.UTC)
        val squat = ExerciseDraft(exercise("s", "Back Squat")).also { draft.exercises += it }
        val fly = ExerciseDraft(exercise("f", "Dumbbell Fly")).also { draft.exercises += it }
        squat.set(0)
        squat.set(200)
        squat.set(410)
        fly.set(600)
        assertEquals(
            listOf(
                listOf(null, "3:20 since the last set", "3:30 since the last set"),
                listOf("3:10 since the last set of Back Squat"),
            ),
            draft.timesBetweenSetsShown(),
        )
    }

    @Test
    fun `shows nothing without set times`() {
        val draft = WorkoutDraft(start, TimeZone.UTC)
        val squat = ExerciseDraft(exercise("s", "Back Squat")).also { draft.exercises += it }
        squat.set(null)
        squat.set(null)
        assertEquals(listOf(listOf(null, null)), draft.timesBetweenSetsShown())
    }

    @Test
    fun `formats sixty minutes`() {
        assertEquals("60:00", minutesAndSeconds(3600))
        assertEquals("0:05", minutesAndSeconds(5))
    }
}

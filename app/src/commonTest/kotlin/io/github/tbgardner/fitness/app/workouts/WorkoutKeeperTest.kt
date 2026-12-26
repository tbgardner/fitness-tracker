@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class WorkoutKeeperTest {
    private val zone = TimeZone.UTC
    private val now = Instant.parse("2026-12-25T18:05:00Z")
    private val squat = ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, null, ExerciseSource.CATALOGUE, false)

    private fun draftWithSquat(): WorkoutDraft = WorkoutDraft(now, zone).also {
        val entry = it.addExercise(squat)!!
        entry.sets += SetDraft().apply {
            reps = "5"
            weight = "100"
        }
    }

    @Test
    fun `a draft at its start is not kept`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store)
        keeper.load()
        keeper.track(WorkoutDraft(now, zone))
        keeper.flush()
        assertNull(store.read("u1").new)
        assertFalse(keeper.hasUnfinished)
    }

    @Test
    fun `a draft with an exercise is kept and found again as typed`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store)
        keeper.load()
        val draft = draftWithSquat()
        keeper.track(draft)
        keeper.flush()
        assertTrue(keeper.hasUnfinished)
        assertNotNull(store.read("u1").new)

        val next = WorkoutKeeper("u1", store)
        next.load()
        val opened = next.open({ error("not new") }, zone)
        assertEquals(draft.id, opened.id)
        assertEquals("2026-12-25 18:05", opened.dateTime)
        assertEquals("5", opened.exercises.single().sets.single().reps)
        assertEquals("100", opened.exercises.single().sets.single().weight)
    }

    @Test
    fun `another user finds nothing`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store)
        keeper.load()
        keeper.track(draftWithSquat())
        keeper.flush()
        val other = WorkoutKeeper("u2", store)
        other.load()
        assertFalse(other.hasUnfinished)
    }

    @Test
    fun `discard removes the draft from the store`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store)
        keeper.load()
        keeper.track(draftWithSquat())
        keeper.discard()
        assertNull(store.read("u1").new)
        assertFalse(keeper.hasUnfinished)
    }

    @Test
    fun `a draft changed back to its start is removed`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store)
        keeper.load()
        val draft = draftWithSquat()
        keeper.track(draft)
        keeper.flush()
        draft.exercises.clear()
        keeper.track(draft)
        keeper.flush()
        assertNull(store.read("u1").new)
    }
}

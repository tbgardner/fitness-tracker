@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.DraftStatus
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft as StoredDraft

/** Finished sets and set times in the draft (ARCH-006 D-2, D-7, CP-006/BR-1; TC-1.3.1, CP-006/US-1.AC-5, US-7.AC-3, AC-6). */
class SetTimesDraftTest {
    private val zone = TimeZone.UTC
    private val now = Instant.parse("2026-12-28T18:00:00.750Z")
    private val squat = ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, null, ExerciseSource.CATALOGUE, false)

    private fun draft(openedAt: Instant = now) = WorkoutDraft(openedAt, zone)

    private fun WorkoutDraft.withSet(reps: String = "5", weight: String = "100"): SetDraft {
        val entry = addExercise(squat)!!
        return SetDraft().also {
            it.reps = reps
            it.weight = weight
            entry.sets += it
        }
    }

    @Test
    fun `a set left with the timer on is finished and gets its set time in whole seconds`() {
        val d = draft()
        val set = d.withSet()
        assertTrue(d.finishSet(set, now, timerOn = true))
        assertTrue(set.finished)
        assertEquals(Instant.parse("2026-12-28T18:00:00Z"), set.finishedAt)
        assertEquals(set.finishedAt, d.toInput()!!.exercises.single().sets.single().finishedAt)
    }

    @Test
    fun `a set finished with the timer off gets none, also when it is corrected later`() {
        val d = draft()
        val set = d.withSet()
        assertTrue(d.finishSet(set, now, timerOn = false))
        assertTrue(set.finished)
        assertNull(set.finishedAt)
        set.weight = "105"
        assertFalse(d.finishSet(set, now + 5.minutes, timerOn = true))
        assertNull(set.finishedAt)
        assertNull(d.toInput()!!.exercises.single().sets.single().finishedAt)
    }

    @Test
    fun `a corrected set keeps its set time`() {
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        val time = set.finishedAt
        set.weight = "105"
        assertFalse(d.finishSet(set, now + 2.minutes, timerOn = true))
        assertEquals(time, set.finishedAt)
    }

    @Test
    fun `an incomplete set is not finished`() {
        val d = draft()
        val set = d.withSet(weight = "")
        assertFalse(d.finishSet(set, now, timerOn = true))
        assertFalse(set.finished)
    }

    @Test
    fun `a workout that is not current marks nothing and records no set time`() {
        val d = draft(openedAt = Instant.parse("2026-12-22T18:00:00Z"))
        val set = d.withSet()
        assertFalse(d.finishSet(set, now, timerOn = true))
        assertFalse(set.finished)
        assertNull(set.finishedAt)
    }

    @Test
    fun `the date moved far back loses all set times when the request is made`() {
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        assertNotNull(d.toInput()!!.exercises.single().sets.single().finishedAt)
        d.dateTime = "2026-12-26 18:00"
        assertNull(d.toInput()!!.exercises.single().sets.single().finishedAt)
    }

    @Test
    fun `finished and the set time are kept in the stored draft and restored`() {
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        val stored = d.toStored()
        assertEquals(true, stored.exercises.single().sets.single().finished)
        assertEquals(now.epochSeconds, stored.exercises.single().sets.single().finishedAt)
        val back = restore(stored, zone).exercises.single().sets.single()
        assertTrue(back.finished)
        assertEquals(set.finishedAt, back.finishedAt)
    }

    private fun earlierBuild(vararg sets: DraftSet) = StoredDraft(
        kind = DraftKind.NEW,
        workoutId = "w1",
        date = "2026-12-28",
        time = "18:00",
        openedAt = now.toEpochMilliseconds(),
        exercises = listOf(DraftExercise("back-squat", "Back Squat", listOf(MuscleGroup.LEGS), false, sets.toList())),
    )

    @Test
    fun `a draft written by an earlier build opens, and its complete sets count as finished`() {
        val restored = restore(earlierBuild(DraftSet("5", "100"), DraftSet("5", "")), zone).exercises.single().sets
        assertTrue(restored[0].finished)
        assertNull(restored[0].finishedAt)
        assertFalse(restored[1].finished)
    }

    @Test
    fun `a set added by the app is new and unmarked`() {
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        val entry = d.exercises.single()
        assertTrue(d.addNextSet(entry, set))
        assertFalse(entry.sets.last().finished)
        assertNull(entry.sets.last().finishedAt)
    }

    private fun saved(set: SetDto) = WorkoutDto(
        id = "w1",
        performedAt = restore(earlierBuild(), zone).performedAt()!!,
        localDate = restore(earlierBuild(), zone).performedAt()!!.localDate,
        exercises = listOf(WorkoutExerciseDto("back-squat", listOf(set), "Back Squat", MuscleGroup.LEGS)),
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun `an edited saved workout sends the times it was opened with, and an added set has none`() {
        val time = Instant.parse("2026-12-28T18:03:20Z")
        val workout = saved(SetDto(5, 100.0, finishedAt = time))
        val d = savedWorkoutDraft(workout, now, zone)
        d.exercises.single().sets.single().weight = "105"
        d.addSet(d.exercises.single())
        d.exercises.single().sets.last().apply {
            reps = "5"
            weight = "100"
        }
        val sets = d.toInput()!!.exercises.single().sets
        assertEquals(listOf<Instant?>(time, null), sets.map { it.finishedAt })
    }

    @Test
    fun `the check after an interrupted save compares the set times too`() = runTest {
        val store = InMemoryDraftStore()
        val first = WorkoutKeeper("u1", store, FakeServer(created = { awaitCancellation() }))
        first.load()
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        first.save(d)
        first.close()
        assertEquals(DraftStatus.SAVING, store.read("u1").new?.status)
        val input = d.toInput()!!
        fun answer(time: Instant?) = saved(SetDto(5, 100.0, finishedAt = time)).copy(performedAt = input.performedAt, id = d.id)

        val same = WorkoutKeeper("u1", store, FakeServer(found = { answer(set.finishedAt) }))
        same.load()
        assertNull(same.unsaved)
        assertEquals(d.id, same.lastSaved?.id)
    }

    @Test
    fun `the check finds a workout with other set times not saved`() = runTest {
        val store = InMemoryDraftStore()
        val first = WorkoutKeeper("u1", store, FakeServer(created = { awaitCancellation() }))
        first.load()
        val d = draft()
        val set = d.withSet()
        d.finishSet(set, now, timerOn = true)
        first.save(d)
        first.close()
        val input = d.toInput()!!
        val other = saved(SetDto(5, 100.0, finishedAt = null)).copy(performedAt = input.performedAt, id = d.id)
        val keeper = WorkoutKeeper("u1", store, FakeServer(found = { other }))
        keeper.load()
        assertEquals(UnsavedState.NotSaved, keeper.unsaved?.state)
    }
}

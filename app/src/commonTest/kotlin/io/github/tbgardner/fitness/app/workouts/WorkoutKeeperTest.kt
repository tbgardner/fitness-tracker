@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ErrorDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftStatus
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

/** A server that is never reached. */
internal object NoServer : WorkoutServer {
    override suspend fun create(input: CreateWorkoutInputDto): WorkoutDto = error("not expected")

    override suspend fun get(id: String): WorkoutDto = error("not expected")
}

/** A server that answers as told, and records what it was sent. */
internal class FakeServer(
    var created: suspend (CreateWorkoutInputDto) -> WorkoutDto = { error("no connection") },
    var found: suspend (String) -> WorkoutDto = { throw ApiException(404, null) },
) : WorkoutServer {
    val sent = mutableListOf<CreateWorkoutInputDto>()

    override suspend fun create(input: CreateWorkoutInputDto): WorkoutDto {
        sent += input
        return created(input)
    }

    override suspend fun get(id: String): WorkoutDto = found(id)
}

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
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        keeper.track(WorkoutDraft(now, zone))
        keeper.flush()
        assertNull(store.read("u1").new)
        assertFalse(keeper.hasUnfinished)
    }

    @Test
    fun `a draft with an exercise is kept and found again as typed`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val draft = draftWithSquat()
        keeper.track(draft)
        keeper.flush()
        assertTrue(keeper.hasUnfinished)
        assertNotNull(store.read("u1").new)

        val next = WorkoutKeeper("u1", store, NoServer)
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
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        keeper.track(draftWithSquat())
        keeper.flush()
        val other = WorkoutKeeper("u2", store, NoServer)
        other.load()
        assertFalse(other.hasUnfinished)
    }

    @Test
    fun `discard removes the draft from the store`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        keeper.track(draftWithSquat())
        keeper.discard()
        assertNull(store.read("u1").new)
        assertFalse(keeper.hasUnfinished)
    }

    @Test
    fun `a draft changed back to its start is removed`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val draft = draftWithSquat()
        keeper.track(draft)
        keeper.flush()
        draft.exercises.clear()
        keeper.track(draft)
        keeper.flush()
        assertNull(store.read("u1").new)
    }

    private fun answerFor(input: CreateWorkoutInputDto) = WorkoutDto(
        id = input.id!!,
        performedAt = input.performedAt,
        localDate = input.performedAt.localDate,
        exercises = input.exercises.map {
            WorkoutExerciseDto(it.exerciseId, it.sets, "Back Squat", MuscleGroup.LEGS)
        },
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun `a save is written as saving before the request, and removed once the server confirms`() = runTest {
        val store = InMemoryDraftStore()
        val server = FakeServer()
        var stateWhenSent: DraftStatus? = null
        server.created = {
            stateWhenSent = store.read("u1").new?.status
            answerFor(it)
        }
        val keeper = WorkoutKeeper("u1", store, server)
        keeper.load()
        val draft = draftWithSquat()
        assertTrue(keeper.save(draft))
        assertEquals(DraftStatus.SAVING, stateWhenSent)
        assertEquals(draft.id, server.sent.single().id)
        assertNull(store.read("u1").new)
        assertFalse(keeper.hasUnfinished)
        assertEquals(1, keeper.savedCount)
        assertEquals(draft.id, keeper.lastSaved?.id)
    }

    @Test
    fun `a failed save is not saved with the server's code, and Try again sends the same id`() = runTest {
        val store = InMemoryDraftStore()
        val server = FakeServer(created = { throw ApiException(422, ErrorDto(ErrorCode.FUTURE_DATE, "x")) })
        val keeper = WorkoutKeeper("u1", store, server)
        keeper.load()
        val draft = draftWithSquat()
        keeper.save(draft)
        assertEquals(UnsavedState.NotSaved, keeper.unsaved?.state)
        assertEquals("FUTURE_DATE", keeper.unsaved?.errorCode)
        assertEquals(DraftStatus.NOT_SAVED, store.read("u1").new?.status)
        // Looking at it again changes nothing
        keeper.track(draft)
        assertEquals(UnsavedState.NotSaved, keeper.unsaved?.state)
        server.created = ::answerFor
        keeper.retry(zone)
        assertEquals(listOf(draft.id, draft.id), server.sent.map { it.id })
        assertNull(keeper.unsaved)
        assertNull(store.read("u1").new)
    }

    @Test
    fun `a draft found saving at the start is saved when the server holds the same content, else not saved`() = runTest {
        val store = InMemoryDraftStore()
        val first = WorkoutKeeper("u1", store, FakeServer(created = { kotlinx.coroutines.awaitCancellation() }))
        first.load()
        val draft = draftWithSquat()
        first.save(draft)
        first.close()
        assertEquals(DraftStatus.SAVING, store.read("u1").new?.status)

        val missing = WorkoutKeeper("u1", store, FakeServer())
        missing.load()
        assertEquals(UnsavedState.NotSaved, missing.unsaved?.state)
        assertEquals(draft.id, missing.unsaved?.id)
        assertEquals(DraftKind.NEW, store.read("u1").new?.kind)

        // saving again, the server has stored it
        val again = WorkoutKeeper("u1", store, FakeServer(created = { kotlinx.coroutines.awaitCancellation() }))
        again.load()
        again.retry(zone)
        again.close()
        val server =
            FakeServer(found = { id -> answerFor(CreateWorkoutInputDto(draft.toInput()!!.performedAt, draft.toInput()!!.exercises, id)) })
        val next = WorkoutKeeper("u1", store, server)
        next.load()
        assertNull(next.unsaved)
        assertNull(store.read("u1").new)
        assertEquals(draft.id, next.lastSaved?.id)
    }

    @Test
    fun `a save is refused while another runs`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, FakeServer(created = { kotlinx.coroutines.awaitCancellation() }))
        keeper.load()
        assertTrue(keeper.save(draftWithSquat()))
        assertTrue(keeper.saving)
        assertFalse(keeper.save(draftWithSquat()))
        keeper.close()
    }
}

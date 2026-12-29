@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ErrorDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftStatus
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.launch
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

    override suspend fun update(id: String, input: WorkoutInputDto): WorkoutDto = error("not expected")

    override suspend fun get(id: String): WorkoutDto = error("not expected")
}

/** A server that answers as told, and records what it was sent. */
internal class FakeServer(
    var created: suspend (CreateWorkoutInputDto) -> WorkoutDto = { error("no connection") },
    var found: suspend (String) -> WorkoutDto = { throw ApiException(404, null) },
    var updated: suspend (String, WorkoutInputDto) -> WorkoutDto = { _, _ -> error("no connection") },
) : WorkoutServer {
    val sent = mutableListOf<CreateWorkoutInputDto>()
    val updates = mutableListOf<Pair<String, WorkoutInputDto>>()

    override suspend fun update(id: String, input: WorkoutInputDto): WorkoutDto {
        updates += id to input
        return updated(id, input)
    }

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
    fun `a saved workout stays saved when its screen reports the draft once more`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, FakeServer(created = ::answerFor))
        keeper.load()
        val draft = draftWithSquat()
        keeper.track(draft)
        // The server answers before the screen is gone
        assertTrue(keeper.save(draft))
        // Leaving the screen takes the focus from the weight field, which adds the next empty set (CP-005/US-2.AC-1)
        assertTrue(draft.addNextSet(draft.exercises.single(), draft.exercises.single().sets.last()))
        keeper.track(draft)
        keeper.flush()
        assertFalse(keeper.hasUnfinished)
        assertNull(store.read("u1").new)

        // A new workout is kept as before
        keeper.track(draftWithSquat())
        assertTrue(keeper.hasUnfinished)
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

    // ---- the changes to a saved workout (CP-005/US-1.AC-5, AC-9, AC-10, US-3.AC-8) ------------------------------------------

    private val savedId = "00000000-0000-4000-8000-000000000108"
    private val otherId = "00000000-0000-4000-8000-000000000110"

    private fun savedWorkout(id: String, date: String, reps: Int, weight: Double): WorkoutDto {
        val performedAt = io.github.tbgardner.fitness.shared.model.PerformedAt(
            kotlinx.datetime.LocalDateTime.parse("${date}T17:00"),
            kotlinx.datetime.UtcOffset(hours = 0),
        )
        return WorkoutDto(
            id = id,
            performedAt = performedAt,
            localDate = performedAt.localDate,
            exercises = listOf(
                WorkoutExerciseDto(
                    "back-squat",
                    listOf(io.github.tbgardner.fitness.shared.api.SetDto(reps, weight)),
                    "Back Squat",
                    MuscleGroup.LEGS,
                ),
            ),
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun changed(workout: WorkoutDto, weight: String): WorkoutDraft =
        savedWorkoutDraft(workout, now, zone).also { it.exercises.single().sets.single().weight = weight }

    @Test
    fun `a change to a saved workout is kept next to the unfinished one, and a change back removes it`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        keeper.track(draftWithSquat())
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val original = savedWorkoutDraft(workout, now, zone).content()
        val draft = changed(workout, "105")
        assertTrue(keeper.trackEdit(savedId, original, draft))
        keeper.flush()
        assertEquals(UnsavedState.Changes, keeper.unsavedEdit?.state)
        assertNotNull(store.read("u1").new)
        assertEquals(savedId, store.read("u1").edit?.workoutId)

        val reopened = WorkoutKeeper("u1", store, NoServer).also { it.load() }.openEdit(workout, now, zone)
        assertEquals("105", reopened.exercises.single().sets.single().weight)

        draft.exercises.single().sets.single().weight = "100"
        keeper.trackEdit(savedId, original, draft)
        keeper.flush()
        assertNull(store.read("u1").edit)
        assertNotNull(store.read("u1").new)
    }

    @Test
    fun `a row that was only added is no change`() = runTest {
        val keeper = WorkoutKeeper("u1", InMemoryDraftStore(), NoServer)
        keeper.load()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val original = savedWorkoutDraft(workout, now, zone).content()
        val draft = savedWorkoutDraft(workout, now, zone)
        draft.exercises.single().sets += SetDraft()
        keeper.trackEdit(savedId, original, draft)
        assertNull(keeper.unsavedEdit)
    }

    @Test
    fun `the first change in a second saved workout is held back, and both stay as they are`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val first = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        keeper.trackEdit(savedId, savedWorkoutDraft(first, now, zone).content(), changed(first, "105"))
        val second = savedWorkout(otherId, "2026-12-10", 8, 60.0)
        val held = keeper.trackEdit(otherId, savedWorkoutDraft(second, now, zone).content(), changed(second, "65"))
        keeper.flush()
        assertFalse(held)
        assertEquals(savedId, store.read("u1").edit?.workoutId)
        assertEquals("2026-12-08", keeper.otherEditDay(otherId).toString())
    }

    @Test
    fun `saving the other changes lets the change through, and a failed save keeps them as not saved`() = runTest {
        val store = InMemoryDraftStore()
        val server = FakeServer()
        val keeper = WorkoutKeeper("u1", store, server)
        keeper.load()
        val first = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        keeper.trackEdit(savedId, savedWorkoutDraft(first, now, zone).content(), changed(first, "105"))

        assertFalse(keeper.saveOtherEdit(zone))
        assertEquals(UnsavedState.NotSaved, keeper.unsavedEdit?.state)
        assertEquals(DraftStatus.NOT_SAVED, store.read("u1").edit?.status)

        server.updated = { id, input -> first.copy(id = id, performedAt = input.performedAt) }
        assertTrue(keeper.saveOtherEdit(zone))
        assertNull(keeper.unsavedEdit)
        assertNull(store.read("u1").edit)
        assertEquals(1, keeper.savedCount)
    }

    @Test
    fun `saving changes is written as saving first, shows the answer, and a failure leaves them not saved until Try again`() = runTest {
        val store = InMemoryDraftStore()
        val server = FakeServer()
        val keeper = WorkoutKeeper("u1", store, server)
        keeper.load()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val original = savedWorkoutDraft(workout, now, zone).content()
        assertTrue(keeper.saveEdit(changed(workout, "105"), original))
        assertEquals(UnsavedState.NotSaved, keeper.unsavedEdit?.state)
        assertEquals(1, server.updates.size)
        assertFalse(keeper.saving)

        server.updated = { id, input -> workout.copy(id = id, performedAt = input.performedAt) }
        keeper.retryEdit(zone)
        assertNull(keeper.unsavedEdit)
        assertEquals(2, server.updates.size)
        assertEquals(savedId, server.updates.last().first)
        assertEquals(savedId, keeper.lastSaved?.id)
        assertNull(store.read("u1").edit)
    }

    @Test
    fun `saved changes stay saved when their screen reports the draft once more, and later changes are kept`() = runTest {
        val store = InMemoryDraftStore()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val server = FakeServer(updated = { id, input -> workout.copy(id = id, performedAt = input.performedAt) })
        val keeper = WorkoutKeeper("u1", store, server)
        keeper.load()
        val original = savedWorkoutDraft(workout, now, zone).content()
        val draft = changed(workout, "105")
        assertTrue(keeper.saveEdit(draft, original))
        assertTrue(keeper.trackEdit(savedId, original, draft))
        keeper.flush()
        assertNull(keeper.unsavedEdit)
        assertNull(store.read("u1").edit)

        keeper.trackEdit(savedId, original, changed(workout, "110"))
        assertEquals(UnsavedState.Changes, keeper.unsavedEdit?.state)
    }

    @Test
    fun `a save of changes blocks any other save while it runs`() = runTest {
        val keeper = WorkoutKeeper("u1", InMemoryDraftStore(), FakeServer(updated = { _, _ -> kotlinx.coroutines.awaitCancellation() }))
        keeper.load()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        assertTrue(keeper.saveEdit(changed(workout, "105"), savedWorkoutDraft(workout, now, zone).content()))
        assertTrue(keeper.saving)
        assertFalse(keeper.save(draftWithSquat()))
        keeper.close()
    }

    @Test
    fun `deleting a workout removes its unsaved changes`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        keeper.trackEdit(savedId, savedWorkoutDraft(workout, now, zone).content(), changed(workout, "105"))
        keeper.flush()
        keeper.deleted(savedId)
        assertNull(keeper.unsavedEdit)
        assertNull(store.read("u1").edit)
    }

    @Test
    fun `discarding the changes removes them`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        keeper.trackEdit(savedId, savedWorkoutDraft(workout, now, zone).content(), changed(workout, "105"))
        keeper.flush()
        keeper.discardEdit()
        assertNull(store.read("u1").edit)
        assertNull(keeper.unsavedEdit)
    }

    @Test
    fun `changes found saving at the start are saved when the server holds them, else not saved`() = runTest {
        val store = InMemoryDraftStore()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val first = WorkoutKeeper("u1", store, FakeServer(updated = { _, _ -> kotlinx.coroutines.awaitCancellation() }))
        first.load()
        first.saveEdit(changed(workout, "105"), savedWorkoutDraft(workout, now, zone).content())
        first.close()

        val missing = WorkoutKeeper("u1", store, FakeServer())
        missing.load()
        assertEquals(UnsavedState.NotSaved, missing.unsavedEdit?.state)

        val again = WorkoutKeeper("u1", store, FakeServer(updated = { _, _ -> kotlinx.coroutines.awaitCancellation() }))
        again.load()
        again.retryEdit(zone)
        again.close()
        val stored = changed(workout, "105").toInput()!!
        val server =
            FakeServer(found = { id ->
                workout.copy(
                    id = id,
                    performedAt = stored.performedAt,
                    exercises = stored.exercises.map {
                        WorkoutExerciseDto(it.exerciseId, it.sets, "Back Squat", MuscleGroup.LEGS)
                    },
                )
            })
        val next = WorkoutKeeper("u1", store, server)
        next.load()
        assertNull(next.unsavedEdit)
        assertNull(store.read("u1").edit)
    }

    @Test
    fun `leaving the screen that waits for Save changes does not cancel the save`() = runTest {
        val answer = kotlinx.coroutines.CompletableDeferred<WorkoutDto>()
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val keeper = WorkoutKeeper("u1", InMemoryDraftStore(), FakeServer(updated = { _, _ -> answer.await() }))
        keeper.load()
        keeper.trackEdit(savedId, savedWorkoutDraft(workout, now, zone).content(), changed(workout, "105"))
        val caller = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch { keeper.saveOtherEdit(zone) }
        assertTrue(keeper.saving)
        caller.cancel()
        assertTrue(keeper.saving)
        answer.complete(workout)
        assertFalse(keeper.saving)
        assertNull(keeper.unsavedEdit)
    }

    @Test
    fun `deleting a workout clears its last answer`() = runTest {
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        val keeper = WorkoutKeeper("u1", InMemoryDraftStore(), FakeServer(updated = { id, _ -> workout.copy(id = id) }))
        keeper.load()
        keeper.saveEdit(changed(workout, "105"), savedWorkoutDraft(workout, now, zone).content())
        assertEquals(savedId, keeper.lastSaved?.id)
        keeper.deleted(savedId)
        assertNull(keeper.lastSaved)
    }

    @Test
    fun `clearing removes the drafts of that user only, and a later flush writes nothing back`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        keeper.track(draftWithSquat())
        val workout = savedWorkout(savedId, "2026-12-08", 5, 100.0)
        keeper.trackEdit(savedId, savedWorkoutDraft(workout, now, zone).content(), changed(workout, "105"))
        keeper.flush()
        val other = WorkoutKeeper("u2", store, NoServer)
        other.load()
        other.track(draftWithSquat())
        other.flush()
        assertTrue(keeper.hasDrafts)

        keeper.clearAll()
        keeper.close()

        assertFalse(keeper.hasDrafts)
        assertNull(store.read("u1").new)
        assertNull(store.read("u1").edit)
        assertNotNull(store.read("u2").new)
    }
}

/** ARCH-007 D-4: a keeper closed because another tab logged out writes nothing back. */
class WorkoutKeeperClosedByAnotherTabTest {
    private val zone = TimeZone.UTC
    private val now = Instant.parse("2026-12-25T18:05:00Z")
    private val squat = ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, null, ExerciseSource.CATALOGUE, false)

    @Test
    fun `a draft that was cleared at the log-out is not written again`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val draft = WorkoutDraft(now, zone)
        draft.addExercise(squat)!!.sets += SetDraft().apply { reps = "5" }
        keeper.track(draft)
        keeper.flush()
        store.clear("u1") // the other tab's log-out

        keeper.closeWithoutWriting()
        keeper.track(draft) // a screen that is left reports its draft once more
        keeper.flush()

        assertNull(store.read("u1").new)
    }

    @Test
    fun `a closed keeper writes the waiting draft, as before`() = runTest {
        val store = InMemoryDraftStore()
        val keeper = WorkoutKeeper("u1", store, NoServer)
        keeper.load()
        val draft = WorkoutDraft(now, zone)
        draft.addExercise(squat)!!.sets += SetDraft().apply { reps = "5" }
        keeper.track(draft)
        keeper.close()
        assertNotNull(store.read("u1").new)
    }
}

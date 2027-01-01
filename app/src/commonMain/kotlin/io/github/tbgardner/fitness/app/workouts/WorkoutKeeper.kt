@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.DraftContent
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.DraftStatus
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.rest.keepSetTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft as StoredDraft

/** A change is in the store at most this long after it was made (ARCH-005 D-5). */
internal val WRITE_DELAY: Duration = 250.milliseconds

/** A save with no answer after this long has failed (ARCH-005 D-6). */
internal val SAVE_LIMIT: Duration = 15.seconds

/** The calls the keeper makes to the server: the save of a new workout or of the changes to a saved one, and the look at one the app is not sure of. */
internal interface WorkoutServer {
    suspend fun create(input: CreateWorkoutInputDto): WorkoutDto

    suspend fun update(id: String, input: WorkoutInputDto): WorkoutDto

    suspend fun get(id: String): WorkoutDto
}

internal fun FitnessApiClient.asWorkoutServer(): WorkoutServer = object : WorkoutServer {
    override suspend fun create(input: CreateWorkoutInputDto) = createWorkout(input)

    override suspend fun update(id: String, input: WorkoutInputDto) = updateWorkout(id, input)

    override suspend fun get(id: String) = getWorkout(id)
}

/** The server of the keeper that tells [onFailure] of every request that failed (ARCH-007 D-5: the notice step may be due). */
internal fun WorkoutServer.reporting(onFailure: (Throwable) -> Unit): WorkoutServer = object : WorkoutServer {
    private suspend fun <T> reported(call: suspend () -> T): T = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        onFailure(e)
        throw e
    }

    override suspend fun create(input: CreateWorkoutInputDto) = reported { this@reporting.create(input) }

    override suspend fun update(id: String, input: WorkoutInputDto) = reported { this@reporting.update(id, input) }

    override suspend fun get(id: String) = reported { this@reporting.get(id) }
}

/** Where a workout of the keeper stands: its changes only wait ([Changes], a saved workout), or its save runs or has failed. */
internal enum class UnsavedState { Saving, NotSaved, Changes }

/**
 * A workout of the keeper as the calendar shows it (CP-005/US-3): its [id], its day, its time and exercises, and the server's error
 * code if there was one. For a saved workout with unsaved changes the [state] may be [UnsavedState.Changes].
 */
internal class UnsavedWorkout(
    val id: String,
    val state: UnsavedState,
    val date: LocalDate,
    val time: String,
    val exerciseNames: List<String>,
    val errorCode: String?,
)

private sealed interface Outcome {
    class Saved(val workout: WorkoutDto) : Outcome

    class Failed(val code: String?) : Outcome
}

/** What a draft of one kind needs to be kept: the draft, and when it was last written. */
private class Slot(val kind: DraftKind) {
    var value by mutableStateOf<StoredDraft?>(null)
    var lastWrite: TimeMark? = null
    var trailing: Job? = null
}

/**
 * The workout keeper of ARCH-005 §3.1 and D-6, created per signed-in session above the screens: it owns the unfinished new workout
 * of [userId] and, next to it, the unsaved changes of one saved workout (CP-005/BR-1), publishes them, and writes them to [store] as
 * D-5 says: the first change at once, later ones at most [WRITE_DELAY] after they were made, and everything at once on [flush] (a
 * field or the screen is left, the app goes to the background). A draft that equals its start is removed from the store
 * (CP-005/US-1.AC-3).
 *
 * It also runs the save (D-6), one at a time: [save] and [saveEdit] write the draft as `saving`, and only then send it to
 * [server], with a limit of [SAVE_LIMIT]. The save belongs to the keeper, not to a screen, so leaving a screen never cancels it.
 *
 * The screens change a draft only through [track] and [trackEdit]; nothing of it is logged or sent anywhere except by a save
 * (CP-005/NFR-4).
 */
internal class WorkoutKeeper(
    private val userId: String,
    private val store: DraftStore,
    private val server: WorkoutServer,
    // Unconfined: a write that is asked for is started at once, also while the screen that asked is being left or the app closed.
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) {
    private val newSlot = Slot(DraftKind.NEW)
    private val editSlot = Slot(DraftKind.EDIT)
    private val kept get() = newSlot.value
    private val keptEdit get() = editSlot.value

    /** False until the store has been read: the calendar can't tell yet which button to show. */
    var ready by mutableStateOf(false)
        private set

    /** An unfinished new workout exists: the calendar says "Continue workout" (CP-005/US-1.AC-1, US-8.AC-5). */
    val hasUnfinished: Boolean by derivedStateOf { kept != null }

    /** A save runs, of a new workout or of changes to a saved one: "Log workout" is disabled (CP-005/US-3.AC-7) and an opened saved workout can't be changed (ARCH-005 Q-1). */
    val saving: Boolean by derivedStateOf { kept?.status == DraftStatus.SAVING || keptEdit?.status == DraftStatus.SAVING }

    /** The id of the new workout the device keeps, else null: a rest of any other workout is dropped (ARCH-006 D-1). */
    val keptWorkoutId: String? get() = kept?.workoutId

    /** The new workout that is being saved or is "Not saved", else null. */
    val unsaved: UnsavedWorkout? by derivedStateOf {
        val stored = kept ?: return@derivedStateOf null
        if (stored.status == DraftStatus.EDITING) return@derivedStateOf null
        stored.toUnsaved()
    }

    /** The saved workout whose changes are kept, being saved or "Not saved", else null. */
    val unsavedEdit: UnsavedWorkout? by derivedStateOf { keptEdit?.toUnsaved() }

    /** The workout of the last answer that confirmed a save, shown on its day until the month is loaded again (D-6). */
    var lastSaved: WorkoutDto? by mutableStateOf(null)
        private set

    /** Counts the saves that were confirmed: the calendar loads its month again when it changes. */
    var savedCount: Int by mutableIntStateOf(0)
        private set

    /** The day of a workout the check at the start found saved: the calendar selects it when it opens (CP-005/US-3.AC-6). */
    var recoveredDay: LocalDate? by mutableStateOf(null)
        private set

    private var sending: Job? = null

    // The draft a screen handed over for saving. That screen is being left and may still report it, for instance when the field in
    // use loses its focus, also after the server's answer: that must not make a saved workout an unfinished one again.
    private var handedOver: WorkoutDraft? = null

    // The date and offset a changed saved workout was sent with: "Try again" in the same session keeps its saved offset.
    private val sentAt = mutableMapOf<String, PerformedAt>()
    private val checking = mutableListOf<Job>()

    // The store is written in the order it was asked to: a late write of an older state never replaces a newer one.
    private val order = Mutex()

    private fun slot(kind: DraftKind) = if (kind == DraftKind.NEW) newSlot else editSlot

    /** Reads what the device kept for the user. Once, before any screen is shown. */
    suspend fun load() {
        if (ready) return
        val drafts = store.read(userId)
        newSlot.value = drafts.new
        editSlot.value = drafts.edit
        ready = true
        // A draft in `saving` belongs to a save whose end is unknown: the server tells (D-6, CP-005/US-3.AC-6).
        listOfNotNull(drafts.new, drafts.edit).filter { it.status == DraftStatus.SAVING }.forEach { stored ->
            checking += scope.launch { check(stored) }
        }
    }

    /**
     * The draft to show for a new workout: the kept one, with its own date and time whichever day is selected
     * (CP-005/US-1.AC-2), else a new one dated by [newMoment].
     */
    fun open(newMoment: () -> Instant, timeZone: TimeZone): WorkoutDraft =
        kept?.let { runCatching { restore(it, timeZone) }.getOrNull() } ?: WorkoutDraft(newMoment(), timeZone)

    /**
     * The draft to show for the saved [workout]: its unsaved changes when the keeper holds some, else the workout as saved
     * (CP-005/US-1.AC-5).
     */
    fun openEdit(workout: WorkoutDto, now: Instant, timeZone: TimeZone): WorkoutDraft {
        val stored = keptEdit?.takeIf { it.workoutId == workout.id }
        return stored?.let { runCatching { restore(it, timeZone, workout.performedAt) }.getOrNull() }
            ?: savedWorkoutDraft(workout, now, timeZone)
    }

    /** [draft] was changed: it becomes the kept one, or nothing when it equals its start (CP-005/US-1.AC-3). */
    fun track(draft: WorkoutDraft) {
        if (draft === handedOver) return
        val current = kept
        // While a save runs the draft is the save's: a screen that is being left must not turn it back into an edit.
        if (current?.status == DraftStatus.SAVING) return
        val next = if (draft.isAtStart) null else draft.toStored()
        // A draft that is "Not saved" stays so until it is changed.
        if (next == (current?.copy(status = DraftStatus.EDITING, errorCode = null))) return
        newSlot.value = next
        schedule(newSlot)
    }

    /**
     * [draft], of the saved workout [workoutId] that was [original] when saved, was changed: the changes are kept, or nothing when
     * they are none (CP-005/US-1.AC-5). False when the change is held back: the changes to another saved workout are kept, and
     * they are saved or discarded first (CP-005/US-1.AC-10, D-6).
     */
    fun trackEdit(workoutId: String, original: DraftContent, draft: WorkoutDraft): Boolean {
        if (draft === handedOver) return true
        val current = keptEdit
        if (current?.status == DraftStatus.SAVING) return true
        val changed = draft.content() != original
        if (current != null && current.workoutId != workoutId) return !changed
        val next = if (changed) draft.toStored(DraftKind.EDIT, original) else null
        if (next == (current?.copy(status = DraftStatus.EDITING, errorCode = null))) return true
        editSlot.value = next
        schedule(editSlot)
        return true
    }

    /** The day of the other saved workout whose changes are kept, for the question of [CP-005/US-1.AC-10]: null when there is none. */
    fun otherEditDay(workoutId: String): LocalDate? =
        keptEdit?.takeIf { it.workoutId != workoutId }?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() }

    /** Everything kept is in the store now. */
    fun flush() {
        flush(newSlot)
        flush(editSlot)
    }

    private fun flush(slot: Slot) {
        slot.trailing?.cancel()
        slot.trailing = null
        writeNow(slot)
    }

    /** "Discard workout", confirmed: the draft is gone from the device (CP-005/US-1.AC-4). */
    fun discard() {
        newSlot.value = null
        flush(newSlot)
    }

    /** "Discard changes", confirmed: the unsaved changes are gone, and the workout stays as it was last saved (CP-005/US-1.AC-5). */
    fun discardEdit() {
        if (keptEdit?.status == DraftStatus.SAVING) return
        editSlot.value = null
        flush(editSlot)
    }

    /** The saved workout [workoutId] was deleted: its unsaved changes go with it, and its last answer is no longer shown (CP-005/BR-1). */
    fun deleted(workoutId: String) {
        if (lastSaved?.id == workoutId) lastSaved = null
        sentAt.remove(workoutId)
        if (keptEdit?.workoutId != workoutId) return
        editSlot.value = null
        flush(editSlot)
    }

    /**
     * "Save workout" on a valid new [draft] (CP-005/US-3.AC-1): the draft is written as `saving`, and only then the request starts,
     * so that the calendar doesn't wait for the network (D-6). False when nothing was started: the draft is not valid, or a save
     * is running already.
     */
    fun save(draft: WorkoutDraft): Boolean {
        if (saving) return false
        val input = draft.toInput() ?: return false
        val stored = draft.toStored().copy(status = DraftStatus.SAVING)
        handedOver = draft
        return start(newSlot, stored) {
            send { server.create(CreateWorkoutInputDto(input.performedAt, input.exercises, stored.workoutId)) }
        }
    }

    /**
     * "Save workout" on the valid [draft] of a saved workout that was [original] (CP-005/US-3.AC-8): written as `saving` first, as
     * [save] does, and then sent with updateWorkout. False when nothing was started.
     */
    fun saveEdit(draft: WorkoutDraft, original: DraftContent): Boolean {
        if (saving) return false
        val input = draft.toInput() ?: return false
        // The changes of another saved workout are saved or discarded first (CP-005/US-1.AC-10).
        if (keptEdit != null && keptEdit?.workoutId != draft.id) return false
        val stored = draft.toStored(DraftKind.EDIT, original).copy(status = DraftStatus.SAVING)
        sentAt[stored.workoutId] = input.performedAt
        handedOver = draft
        return start(editSlot, stored) { send { server.update(stored.workoutId, input) } }
    }

    /** "Try again" (CP-005/US-3.AC-4): the same draft is sent again with the same id (BR-6). */
    fun retry(timeZone: TimeZone) {
        val stored = kept?.takeIf { it.status == DraftStatus.NOT_SAVED } ?: return
        runCatching { restore(stored, timeZone) }.getOrNull()?.let(::save)
    }

    /** "Try again" on the changes to a saved workout (CP-005/US-3.AC-8): the same changes are sent again. */
    fun retryEdit(timeZone: TimeZone) {
        val stored = keptEdit?.takeIf { it.status == DraftStatus.NOT_SAVED } ?: return
        val original = stored.original ?: return
        runCatching { restore(stored, timeZone, sentAt[stored.workoutId]) }.getOrNull()?.let { saveEdit(it, original) }
    }

    /**
     * "Save changes" of the question of CP-005/US-1.AC-10: the changes kept for another saved workout are saved. True when they
     * were; false when the save failed, and then they stay kept as "Not saved".
     */
    suspend fun saveOtherEdit(timeZone: TimeZone): Boolean {
        val stored = keptEdit ?: return true
        val original = stored.original ?: return false
        val draft = runCatching { restore(stored, timeZone, sentAt[stored.workoutId]) }.getOrNull() ?: return false
        if (saving) return false
        if (draft.toInput() == null) return false
        if (!saveEdit(draft, original)) return false
        // The request runs in the keeper (start), so leaving the screen that waits here never cancels it (D-6).
        val job = sending ?: return false
        job.join()
        return keptEdit == null
    }

    /** The user has an unfinished workout or unsaved changes: "Log out" asks first (CP-005/US-1.AC-6). */
    val hasDrafts: Boolean get() = kept != null || keptEdit != null

    /**
     * "Log out and discard", or the deletion of the account (CP-005/US-1.AC-6, US-1.AC-8, ARCH-005 D-5): a save that runs is
     * cancelled, nothing that waits is written any more, and everything the device kept for the user is removed. Like [discard] it
     * starts at once on the keeper's own scope, so that it is under way before the session ends and the screens go.
     */
    fun clearAll() {
        sending?.cancel()
        checking.forEach { it.cancel() }
        listOf(newSlot, editSlot).forEach { slot ->
            slot.trailing?.cancel()
            slot.trailing = null
            slot.value = null
        }
        scope.launch { persist { store.clear(userId) } }
    }

    /** The session ends: whatever is waiting is written, and a save or a check that is running is let go (it is checked at the next start). */
    fun close() {
        sending?.cancel()
        checking.forEach { it.cancel() }
        flush()
    }

    /**
     * The session ended in another tab (ARCH-007 D-4): that tab's log-out has removed the drafts of the user, so nothing is written
     * here, and a save that runs or a check is let go.
     */
    fun closeWithoutWriting() {
        writesStopped = true
        sending?.cancel()
        checking.forEach { it.cancel() }
        listOf(newSlot, editSlot).forEach { slot ->
            slot.trailing?.cancel()
            slot.trailing = null
        }
    }

    private fun start(slot: Slot, stored: StoredDraft, request: suspend () -> Outcome): Boolean {
        slot.trailing?.cancel()
        slot.trailing = null
        slot.value = stored
        slot.lastWrite = TimeSource.Monotonic.markNow()
        sending = scope.launch {
            persist { store.write(userId, stored) }
            finish(slot, stored, request())
        }
        return true
    }

    private suspend fun send(request: suspend () -> WorkoutDto): Outcome = try {
        val answer = withTimeoutOrNull(SAVE_LIMIT) { request() }
        if (answer == null) Outcome.Failed(null) else Outcome.Saved(answer)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        Outcome.Failed(e.error?.code?.name)
    } catch (e: Throwable) {
        // Not only exceptions: the web's engine reports a failed request as an Error.
        Outcome.Failed(null)
    }

    /** The start check of D-6: the same content on the server means saved; anything else, no answer too, means not saved. */
    private suspend fun check(stored: StoredDraft) {
        val found =
            try {
                withTimeoutOrNull(SAVE_LIMIT) { server.get(stored.workoutId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
        // The stored draft has no offset, so the 12-hour rule for the set times is applied to the date the server kept (ARCH-006 D-7).
        val sent = runCatching { restore(stored, TimeZone.UTC).toInput(applyRule = false) }.getOrNull()?.let {
            if (found == null) it else keepSetTimes(it.copy(performedAt = found.performedAt)).copy(performedAt = it.performedAt)
        }
        val same = found != null &&
            sent != null &&
            found.performedAt.dateTime == sent.performedAt.dateTime &&
            found.exercises.map { it.exerciseId to it.sets } == sent.exercises.map { it.exerciseId to it.sets }
        if (same && found != null) recoveredDay = found.localDate
        finish(slot(stored.kind), stored, if (same && found != null) Outcome.Saved(found) else Outcome.Failed(null))
    }

    private suspend fun finish(slot: Slot, stored: StoredDraft, outcome: Outcome) {
        val current = slot.value ?: return
        if (current.workoutId != stored.workoutId || current.status != DraftStatus.SAVING) return
        when (outcome) {
            is Outcome.Saved -> {
                // Nothing of the workout is kept on the device as unfinished (CP-005/US-3.AC-2).
                slot.value = null
                lastSaved = outcome.workout
                savedCount++
                persist { store.remove(userId, slot.kind) }
            }
            is Outcome.Failed -> {
                val next = current.copy(status = DraftStatus.NOT_SAVED, errorCode = outcome.code)
                slot.value = next
                persist { store.write(userId, next) }
            }
        }
    }

    /** Set by [closeWithoutWriting]: the store is not touched again, also not by a screen that is left afterwards. */
    private var writesStopped = false

    private suspend fun persist(action: suspend () -> Unit) = order.withLock { if (!writesStopped) action() }

    private fun schedule(slot: Slot) {
        val since = slot.lastWrite?.elapsedNow()
        if (since == null || since >= WRITE_DELAY) {
            writeNow(slot)
        } else if (slot.trailing?.isActive != true) {
            slot.trailing = scope.launch {
                delay(WRITE_DELAY - since)
                writeNow(slot)
            }
        }
    }

    private fun writeNow(slot: Slot) {
        slot.lastWrite = TimeSource.Monotonic.markNow()
        val value = slot.value
        scope.launch { persist { if (value == null) store.remove(userId, slot.kind) else store.write(userId, value) } }
    }
}

private fun StoredDraft.toUnsaved(): UnsavedWorkout? {
    val state = when (status) {
        DraftStatus.SAVING -> UnsavedState.Saving
        DraftStatus.NOT_SAVED -> UnsavedState.NotSaved
        DraftStatus.EDITING -> UnsavedState.Changes
    }
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    return UnsavedWorkout(workoutId, state, day, time, exercises.map { it.name }, errorCode)
}

/** The stored form of [this]: everything as typed, and what the screen needs to open without a connection (ARCH-005 §3.1). */
internal fun WorkoutDraft.toStored(kind: DraftKind = DraftKind.NEW, original: DraftContent? = null): StoredDraft {
    val text = dateTime.trim()
    val split = text.indexOf(' ')
    return StoredDraft(
        kind = kind,
        original = original,
        workoutId = id,
        date = if (split < 0) text else text.substring(0, split),
        time = if (split < 0) "" else text.substring(split + 1).trim(),
        openedAt = openedAt.toEpochMilliseconds(),
        exercises = exercises.map { entry ->
            DraftExercise(
                id = entry.exercise.id,
                name = entry.exercise.name,
                muscleGroups = listOfNotNull(entry.exercise.mainMuscleGroup, entry.exercise.secondaryMuscleGroup),
                bodyweight = entry.exercise.bodyweight,
                // The changes to a saved workout hold no set that was only added: it is no change and is not saved (CP-005/BR-3).
                sets = entry.sets.filter {
                    kind == DraftKind.NEW || !it.isEmpty
                }.map { DraftSet(it.reps, it.weight, it.drop, it.finished, it.finishedAt?.epochSeconds) },
            )
        },
        status = DraftStatus.EDITING,
        // Only a new workout remembers the open exercise; a saved one starts as an overview (ARCH-010 D-4).
        openExerciseId = if (kind == DraftKind.NEW) openEntry?.exercise?.id else null,
    )
}

/** The draft on screen for a kept [stored] one: the same id, date, time, exercises and sets as typed. */
internal fun restore(stored: StoredDraft, timeZone: TimeZone, saved: PerformedAt? = null): WorkoutDraft {
    val draft = WorkoutDraft(Instant.fromEpochMilliseconds(stored.openedAt), timeZone, saved, id = stored.workoutId)
    draft.dateTime = if (stored.time.isEmpty()) stored.date else "${stored.date} ${stored.time}"
    stored.exercises.forEach { saved ->
        val exercise = ExerciseDto(
            id = saved.id,
            name = saved.name,
            mainMuscleGroup = saved.muscleGroups.first(),
            secondaryMuscleGroup = saved.muscleGroups.getOrNull(1),
            source = ExerciseSource.CATALOGUE,
            bodyweight = saved.bodyweight,
        )
        val entry = ExerciseDraft(exercise)
        saved.sets.forEach { set ->
            entry.sets += SetDraft(saved.bodyweight).apply {
                reps = set.reps
                weight = set.weight
                drop = set.drop
                // A draft of an earlier build has no mark: its complete sets count as finished (ARCH-006 D-2).
                finished = set.finished ?: isComplete
                finishedAt = set.finishedAt?.let(Instant::fromEpochSeconds)
            }
        }
        draft.exercises += entry
    }
    // A draft of an earlier build has no open exercise: it opens its last one (ARCH-010 D-4).
    if (stored.kind == DraftKind.NEW) {
        val open = stored.openExercise
        draft.openEntry = draft.exercises.getOrNull(stored.exercises.indexOf(open))
    } else {
        draft.openOnlyExercise()
    }
    return draft
}

/**
 * What the draft holds, for the comparison with a saved workout: the date, the time and the exercises, without the sets that were
 * only added and not filled in (they are no change, and are not saved).
 */
internal fun WorkoutDraft.content(): DraftContent {
    val stored = toStored()
    val sets = exercises.map { entry -> entry.sets.filterNot { it.isEmpty }.map { DraftSet(it.reps, it.weight, it.drop) } }
    return DraftContent(stored.date, stored.time, stored.exercises.mapIndexed { i, e -> e.copy(sets = sets[i]) })
}

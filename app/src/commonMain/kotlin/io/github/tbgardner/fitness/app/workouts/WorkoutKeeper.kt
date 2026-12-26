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
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.DraftStatus
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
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

/** The two calls the keeper makes to the server: the save of a new workout, and the look at one the app is not sure of. */
internal interface WorkoutServer {
    suspend fun create(input: CreateWorkoutInputDto): WorkoutDto

    suspend fun get(id: String): WorkoutDto
}

internal fun FitnessApiClient.asWorkoutServer(): WorkoutServer = object : WorkoutServer {
    override suspend fun create(input: CreateWorkoutInputDto) = createWorkout(input)

    override suspend fun get(id: String) = getWorkout(id)
}

/** Where a new workout stands when it is not being edited. */
internal enum class UnsavedState { Saving, NotSaved }

/**
 * A new workout whose save is running or has failed, as the calendar shows it (CP-005/US-3): its [id], its day, its time and
 * exercises, and the server's error code if there was one.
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

/**
 * The workout keeper of ARCH-005 §3.1 and D-6, created per signed-in session above the screens: it owns the unfinished new workout
 * of [userId] (CP-005/BR-1), publishes it, and writes it to [store] as D-5 says: the first change at once, later ones at most
 * [WRITE_DELAY] after they were made, and everything at once on [flush] (a field or the screen is left, the app goes to the
 * background). A draft that equals its start is removed from the store (CP-005/US-1.AC-3).
 *
 * It also runs the save of a new workout (D-6): [save] writes the draft as `saving`, and only then sends it to [server], with the
 * draft's id and a limit of [SAVE_LIMIT]. The save belongs to the keeper, not to a screen, so leaving a screen never cancels it.
 *
 * The screens change the draft only through [track]; nothing of it is logged or sent anywhere except by [save] (CP-005/NFR-4).
 */
internal class WorkoutKeeper(
    private val userId: String,
    private val store: DraftStore,
    private val server: WorkoutServer,
    // Unconfined: a write that is asked for is started at once, also while the screen that asked is being left or the app closed.
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) {
    private var kept by mutableStateOf<StoredDraft?>(null)

    /** False until the store has been read: the calendar can't tell yet which button to show. */
    var ready by mutableStateOf(false)
        private set

    /** An unfinished new workout exists: the calendar says "Continue workout" (CP-005/US-1.AC-1, US-8.AC-5). */
    val hasUnfinished: Boolean by derivedStateOf { kept != null }

    /** A save is running ([UnsavedState.Saving]): "Log workout" is disabled (CP-005/US-3.AC-7). */
    val saving: Boolean by derivedStateOf { kept?.status == DraftStatus.SAVING }

    /** The new workout that is being saved or is "Not saved", else null. */
    val unsaved: UnsavedWorkout? by derivedStateOf {
        val stored = kept ?: return@derivedStateOf null
        val state = when (stored.status) {
            DraftStatus.SAVING -> UnsavedState.Saving
            DraftStatus.NOT_SAVED -> UnsavedState.NotSaved
            DraftStatus.EDITING -> return@derivedStateOf null
        }
        val date = runCatching { LocalDate.parse(stored.date) }.getOrNull() ?: return@derivedStateOf null
        UnsavedWorkout(stored.workoutId, state, date, stored.time, stored.exercises.map { it.name }, stored.errorCode)
    }

    /** The workout of the last answer that confirmed a save, shown on its day until the month is loaded again (D-6). */
    var lastSaved: WorkoutDto? by mutableStateOf(null)
        private set

    /** Counts the saves that were confirmed: the calendar loads its month again when it changes. */
    var savedCount: Int by mutableIntStateOf(0)
        private set

    /** The day of a workout the check at the start found saved: the calendar selects it when it opens (CP-005/US-3.AC-6). */
    var recoveredDay: LocalDate? by mutableStateOf(null)
        private set

    private var lastWrite: TimeMark? = null
    private var trailing: Job? = null
    private var sending: Job? = null
    private var checking: Job? = null

    // The store is written in the order it was asked to: a late write of an older state never replaces a newer one.
    private val order = Mutex()

    /** Reads what the device kept for the user. Once, before any screen is shown. */
    suspend fun load() {
        if (ready) return
        kept = store.read(userId).new
        ready = true
        // A draft in `saving` belongs to a save whose end is unknown: the server tells (D-6, CP-005/US-3.AC-6).
        kept?.takeIf { it.status == DraftStatus.SAVING }?.let { checking = scope.launch { check(it) } }
    }

    /**
     * The draft to show for a new workout: the kept one, with its own date and time whichever day is selected
     * (CP-005/US-1.AC-2), else a new one dated by [newMoment].
     */
    fun open(newMoment: () -> Instant, timeZone: TimeZone): WorkoutDraft =
        kept?.let { runCatching { restore(it, timeZone) }.getOrNull() } ?: WorkoutDraft(newMoment(), timeZone)

    /** [draft] was changed: it becomes the kept one, or nothing when it equals its start (CP-005/US-1.AC-3). */
    fun track(draft: WorkoutDraft) {
        val current = kept
        // While a save runs the draft is the save's: a screen that is being left must not turn it back into an edit.
        if (current?.status == DraftStatus.SAVING) return
        val next = if (draft.isAtStart) null else draft.toStored()
        // A draft that is "Not saved" stays so until it is changed.
        if (next == (current?.copy(status = DraftStatus.EDITING, errorCode = null))) return
        kept = next
        schedule()
    }

    /** The kept draft is in the store now. */
    fun flush() {
        trailing?.cancel()
        trailing = null
        writeNow()
    }

    /** "Discard workout", confirmed: the draft is gone from the device (CP-005/US-1.AC-4). */
    fun discard() {
        kept = null
        flush()
    }

    /**
     * "Save workout" on a valid new [draft] (CP-005/US-3.AC-1): the draft is written as `saving`, and only then the request starts,
     * so that the calendar doesn't wait for the network (D-6). False when nothing was started: the draft is not valid, or a save
     * is running already.
     */
    fun save(draft: WorkoutDraft): Boolean {
        if (kept?.status == DraftStatus.SAVING) return false
        val input = draft.toInput() ?: return false
        trailing?.cancel()
        trailing = null
        val stored = draft.toStored().copy(status = DraftStatus.SAVING)
        kept = stored
        lastWrite = TimeSource.Monotonic.markNow()
        sending = scope.launch {
            persist { store.write(userId, stored) }
            val outcome = send(CreateWorkoutInputDto(input.performedAt, input.exercises, stored.workoutId))
            finish(stored, outcome)
        }
        return true
    }

    /** "Try again" (CP-005/US-3.AC-4): the same draft is sent again with the same id (BR-6). */
    fun retry(timeZone: TimeZone) {
        val stored = kept?.takeIf { it.status == DraftStatus.NOT_SAVED } ?: return
        runCatching { restore(stored, timeZone) }.getOrNull()?.let(::save)
    }

    /** The session ends: whatever is waiting is written, and a save or a check that is running is let go (it is checked at the next start). */
    fun close() {
        sending?.cancel()
        checking?.cancel()
        flush()
    }

    private suspend fun send(input: CreateWorkoutInputDto): Outcome = try {
        val answer = withTimeoutOrNull(SAVE_LIMIT) { server.create(input) }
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
        val sent = runCatching { restore(stored, TimeZone.UTC).toInput() }.getOrNull()
        val same = found != null &&
            sent != null &&
            found.performedAt.dateTime == sent.performedAt.dateTime &&
            found.exercises.map { it.exerciseId to it.sets } == sent.exercises.map { it.exerciseId to it.sets }
        if (same && found != null) recoveredDay = found.localDate
        finish(stored, if (same && found != null) Outcome.Saved(found) else Outcome.Failed(null))
    }

    private suspend fun finish(stored: StoredDraft, outcome: Outcome) {
        val current = kept ?: return
        if (current.workoutId != stored.workoutId || current.status != DraftStatus.SAVING) return
        when (outcome) {
            is Outcome.Saved -> {
                // Nothing of the workout is kept on the device as unfinished (CP-005/US-3.AC-2).
                kept = null
                lastSaved = outcome.workout
                savedCount++
                persist { store.remove(userId, DraftKind.NEW) }
            }
            is Outcome.Failed -> {
                val next = current.copy(status = DraftStatus.NOT_SAVED, errorCode = outcome.code)
                kept = next
                persist { store.write(userId, next) }
            }
        }
    }

    private suspend fun persist(action: suspend () -> Unit) = order.withLock { action() }

    private fun schedule() {
        val since = lastWrite?.elapsedNow()
        if (since == null || since >= WRITE_DELAY) {
            writeNow()
        } else if (trailing?.isActive != true) {
            trailing = scope.launch {
                delay(WRITE_DELAY - since)
                writeNow()
            }
        }
    }

    private fun writeNow() {
        lastWrite = TimeSource.Monotonic.markNow()
        val value = kept
        scope.launch { persist { if (value == null) store.remove(userId, DraftKind.NEW) else store.write(userId, value) } }
    }
}

/** The stored form of [this]: everything as typed, and what the screen needs to open without a connection (ARCH-005 §3.1). */
internal fun WorkoutDraft.toStored(): StoredDraft {
    val text = dateTime.trim()
    val split = text.indexOf(' ')
    return StoredDraft(
        kind = DraftKind.NEW,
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
                sets = entry.sets.map { DraftSet(it.reps, it.weight, it.drop) },
            )
        },
        status = DraftStatus.EDITING,
    )
}

/** The draft on screen for a kept [stored] one: the same id, date, time, exercises and sets as typed. */
internal fun restore(stored: StoredDraft, timeZone: TimeZone): WorkoutDraft {
    val draft = WorkoutDraft(Instant.fromEpochMilliseconds(stored.openedAt), timeZone, id = stored.workoutId)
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
            }
        }
        draft.exercises += entry
    }
    return draft
}

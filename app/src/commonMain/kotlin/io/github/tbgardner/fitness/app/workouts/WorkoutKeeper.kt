@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.shared.api.ExerciseDto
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
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft as StoredDraft

/** A change is in the store at most this long after it was made (ARCH-005 D-5). */
internal val WRITE_DELAY: Duration = 250.milliseconds

/**
 * The workout keeper of ARCH-005 §3.1 and D-6, created per signed-in session above the screens: it owns the unfinished new workout
 * of [userId] (CP-005/BR-1), publishes it, and writes it to [store] as D-5 says: the first change at once, later ones at most
 * [WRITE_DELAY] after they were made, and everything at once on [flush] (a field or the screen is left, the app goes to the
 * background). A draft that equals its start is removed from the store (CP-005/US-1.AC-3).
 *
 * The screens change the draft only through [track]; nothing of it is logged or sent anywhere (CP-005/NFR-4).
 */
internal class WorkoutKeeper(
    private val userId: String,
    private val store: DraftStore,
    // Unconfined: a write that is asked for is started at once, also while the screen that asked is being left or the app closed.
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) {
    private var kept by mutableStateOf<StoredDraft?>(null)

    /** False until the store has been read: the calendar can't tell yet which button to show. */
    var ready by mutableStateOf(false)
        private set

    /** An unfinished new workout exists: the calendar says "Continue workout" (CP-005/US-1.AC-1, US-8.AC-5). */
    val hasUnfinished: Boolean by derivedStateOf { kept != null }

    private var lastWrite: TimeMark? = null
    private var trailing: Job? = null

    /** Reads what the device kept for the user. Once, before any screen is shown. */
    suspend fun load() {
        if (ready) return
        kept = store.read(userId).new
        ready = true
    }

    /**
     * The draft to show for a new workout: the kept one, with its own date and time whichever day is selected
     * (CP-005/US-1.AC-2), else a new one dated by [newMoment].
     */
    fun open(newMoment: () -> Instant, timeZone: TimeZone): WorkoutDraft =
        kept?.let { runCatching { restore(it, timeZone) }.getOrNull() } ?: WorkoutDraft(newMoment(), timeZone)

    /** [draft] was changed: it becomes the kept one, or nothing when it equals its start (CP-005/US-1.AC-3). */
    fun track(draft: WorkoutDraft) {
        val next = if (draft.isAtStart) null else draft.toStored()
        if (next == kept) return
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

    /** The session ends: whatever is waiting is written, and nothing is left running. */
    fun close() = flush()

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
        scope.launch { if (value == null) store.remove(userId, DraftKind.NEW) else store.write(userId, value) }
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

@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.PendingRestChanges
import io.github.tbgardner.fitness.shared.rest.PendingRestTime
import io.github.tbgardner.fitness.shared.rest.PendingTimer
import io.github.tbgardner.fitness.shared.rest.Rest
import io.github.tbgardner.fitness.shared.rest.TimerStore
import io.github.tbgardner.fitness.shared.rest.UserTimer
import io.github.tbgardner.fitness.shared.rest.addToRest
import io.github.tbgardner.fitness.shared.rest.canAdd
import io.github.tbgardner.fitness.shared.rest.restTimeOf
import io.github.tbgardner.fitness.shared.rest.restartRest
import io.github.tbgardner.fitness.shared.rest.startRest
import io.github.tbgardner.fitness.shared.rest.takeOffRest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The first wait before a pending change is sent again; each wait after it is twice the one before, up to [RETRY_LONGEST] (ARCH-006 D-5). */
internal val RETRY_FIRST: Duration = 5.seconds
internal val RETRY_LONGEST: Duration = 5.minutes

/** A return to the screen reads the settings again only after this long (ARCH-006 D-5). */
internal val READ_AFTER: Duration = 15.minutes

/** The calls the keeper makes to the server (ARCH-006 §6): getRestSettings, setRestTimer and setRestTime. */
internal interface RestServer {
    suspend fun settings(): RestSettingsDto

    suspend fun setTimer(input: RestTimerInputDto): RestSettingsDto

    suspend fun setTime(exerciseId: String, input: RestTimeInputDto): RestSettingsDto
}

internal fun FitnessApiClient.asRestServer(): RestServer = object : RestServer {
    override suspend fun settings() = getRestSettings()

    override suspend fun setTimer(input: RestTimerInputDto) = setRestTimer(input)

    override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = setRestTime(exerciseId, input)
}

/** What the server did with a change that was sent. */
private sealed interface Sent {
    class Answered(val settings: RestSettingsDto) : Sent

    /** The server's answer for good (404, 422): the change is not sent again. */
    data object Refused : Sent

    /** No connection, 429, 5xx or anything else: the change stays pending. */
    data object Kept : Sent
}

/** HTTP statuses of an answer for good (ARCH-006 D-5). */
private const val NOT_FOUND = 404
private const val UNPROCESSABLE = 422

/**
 * The rest keeper of ARCH-006 §3.1, settings half (D-5), created per signed-in session above the screens next to the workout
 * keeper. The screens always use the device's copy: the last answer of the server with the pending changes over it ([timerOn],
 * [ownTimes]). A change is written there and to [store] first and then sent. While something is pending it is sent again after
 * [RETRY_FIRST], then with doubled waits up to [RETRY_LONGEST], and at once on [load], [opened] and [returned]. No error is shown.
 *
 * Each change carries `changedAt` from [clock]; the server keeps the newer. An answer is the settings as kept and replaces the copy,
 * but never what is pending. The keeper reads the settings at [load], on [opened], and on [returned] after [READ_AFTER].
 */
internal class RestKeeper(
    private val userId: String,
    private val store: TimerStore,
    private val server: RestServer,
    private val clock: Clock,
    // The app's scope, which outlives the signed-in screens, so that a clear at "Log out" is not cancelled with them.
    private val scope: CoroutineScope,
    // The rest alert of ARCH-006 §3.1: scheduled, replaced and cancelled with the rest.
    private val alert: RestAlert = UnavailableRestAlert,
) {
    private var copy by mutableStateOf<RestSettingsDto?>(null)
    private var pending by mutableStateOf(PendingRestChanges())

    // Of the account's timer data, the part the settings half doesn't write: kept as it was read.
    private var kept: UserTimer = UserTimer()

    // The one rest of the account on this device (ARCH-006 D-1, CP-006/BR-2); written to the store at every change.
    private var current by mutableStateOf<Rest?>(null)
    private val alertOrder = Mutex()

    // Counts the answers to a change: a read that began before one must not replace the newer copy.
    private var answers = 0
    private var lastRead: Instant? = null
    private var reading = false
    private var sender: Job? = null
    private var cleared = false

    // The copy was replaced by an answer and is not in the store yet: it is written when the app pauses or the session ends.
    private var copyUnwritten = false
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val order = Mutex()

    /** What the phone says about notifications, read at the start and at every return to the app (ARCH-006 D-4); null before. */
    var alertState by mutableStateOf<RestAlertState?>(null)
        private set

    /** Whether the explanation of the notifications is shown: the phone's question follows its button (ARCH-006 D-4). */
    var explaining by mutableStateOf(false)
        private set

    // The phone was asked in this session: it is not explained again, whatever the phone answers.
    private var askedHere = false

    /** False until the store has been read. */
    var ready by mutableStateOf(false)
        private set

    /** Whether the rest timer is on: the pending change over the copy; off on a device without a copy. */
    val timerOn: Boolean get() = pending.timer?.on ?: copy?.timerOn ?: false

    /** The user's own rest times by exercise id: the copy's, with the pending ones over them. */
    val ownTimes: Map<String, Int> get() = copy?.own.orEmpty() + pending.times.mapValues { it.value.seconds }

    /** The rest time of [exerciseId] in seconds (CP-006/BR-4): the own one, else the predefined one, else the server's one for custom exercises, and 60 when the device has no copy (ARCH-006 D-6). */
    fun restTimeOf(exerciseId: String): Int {
        val answer = copy
        // An id the server has no predefined time for is a custom exercise: it gets the server's time for them (ARCH-006 D-6).
        val predefined = answer?.predefined.orEmpty().let {
            if (answer != null &&
                exerciseId !in it
            ) {
                it + (exerciseId to answer.predefinedCustom)
            } else {
                it
            }
        }
        return restTimeOf(exerciseId, ownTimes, predefined)
    }

    /** The rest that is running or over, or null. The screen shows its end moment minus now (ARCH-006 D-1). */
    val rest: Rest? get() = current

    // The rest whose zero was reached while the app was on screen, and when: only such a rest flashes (ARCH-006 D-1).
    private var reached by mutableStateOf<Pair<Rest, Instant>?>(null)

    /** When the zero of [rest] was reached on screen, for its flash; null for a rest that was over when the app opened. */
    fun reachedZeroAt(rest: Rest): Instant? = reached?.takeIf { it.first == rest }?.second

    /**
     * The zero of [rest] was reached while the app is on screen (ARCH-006 D-1): the phone vibrates once and the rest alert is
     * cancelled at once, a scheduled one and a shown one. It happens once per rest; a rest that was replaced meanwhile is ignored.
     */
    fun reachedZero(rest: Rest, now: Instant) {
        if (cleared || current != rest || reached?.first == rest) return
        reached = rest to now
        alert.vibrate()
        scope.launch { alertOrder.withLock { alert.cancel() } }
    }

    /**
     * A set was finished (ARCH-006 D-2, CP-006/BR-2): a rest with the rest time of [exerciseId] starts at [now], the set time, and
     * replaces the one before it. Its alert replaces the alert scheduled before.
     */
    fun start(workoutId: String, exerciseId: String, exerciseName: String, setNumber: Int, now: Instant) {
        if (cleared) return
        val rest = startRest(workoutId, exerciseId, exerciseName, setNumber, restTimeOf(exerciseId), now)
        // An alert of the rest before that was shown and not tapped is removed when the next rest starts (CP-006/US-5.AC-2).
        val stale = current?.let { it.endsAt <= now } == true
        current = rest
        persist()
        scope.launch {
            alertOrder.withLock {
                if (stale) alert.cancel()
                alert.schedule(rest.endsAt, rest.exerciseName)
            }
        }
    }

    /** "+15" (ARCH-006 D-1): the end moment moves 15 seconds on; no rest time changes. The alert moves with it. */
    fun add(now: Instant) {
        val before = current ?: return
        if (cleared || !canAdd(before, now)) return
        replace(addToRest(before, now))
    }

    /** "−15" (ARCH-006 D-1): the end moment moves 15 seconds back; with 15 seconds or less left the rest is skipped. */
    fun takeOff(now: Instant) {
        val before = current ?: return
        if (cleared) return
        val after = takeOffRest(before, now)
        if (after == null) skip() else replace(after)
    }

    /** "Restart" (ARCH-006 D-1): a rest with the exercise's rest time of now, from [now]. */
    fun restart(now: Instant) {
        val before = current ?: return
        if (cleared) return
        replace(restartRest(before, restTimeOf(before.exerciseId), now))
    }

    /** "Skip" (ARCH-006 D-1): no rest, no flash; the alert is cancelled. */
    fun skip() {
        if (current == null || cleared) return
        current = null
        persist()
        scope.launch { alertOrder.withLock { alert.cancel() } }
    }

    /** The workout is saved or discarded: its rest ends without a flash (ARCH-006 D-1, CP-006/US-2.AC-8). */
    fun workoutEnded() = skip()

    /** The workout's date was moved out of the 12 hours: the rest ends (ARCH-006 D-1, CP-006/US-1.AC-6). */
    fun dateMovedOut() = skip()

    /**
     * An empty set [number] of [exerciseId] in [workoutId] was marked as a drop (the screen calls this only for an empty set). The
     * rest ends only when that is the set after the one that started it (ARCH-006 D-1, CP-006/US-2.AC-7); any other set changes no rest.
     */
    fun dropMarked(workoutId: String, exerciseId: String, number: Int) {
        val rest = current ?: return
        if (rest.workoutId == workoutId && rest.exerciseId == exerciseId && number == rest.setNumber + 1) skip()
    }

    /** The session ended by itself: the rest ends without a flash, its alert with it (ARCH-006 D-1, CP-006/US-2.AC-8). */
    fun sessionEnded() = skip()

    /**
     * Set [number] of [exerciseId] in [workoutId] was removed (UXD-006 §5): the rest after a set below it moves up with it, so
     * that the row stays under the same set. The rest after the removed set itself stays in its place.
     */
    fun setRemoved(workoutId: String, exerciseId: String, number: Int) {
        val rest = current ?: return
        if (cleared || rest.workoutId != workoutId || rest.exerciseId != exerciseId || number >= rest.setNumber) return
        current = rest.copy(setNumber = rest.setNumber - 1)
        persist()
    }

    /**
     * "Undo" of a removed set (ARCH-010 D-5): the row of the rest that started at [startedAt] gets the set number it had, [number], back,
     * if that same rest still runs. Any other rest is left as it is.
     */
    fun setRestored(workoutId: String, exerciseId: String, startedAt: Instant, number: Int) {
        val rest = current ?: return
        if (cleared || rest.workoutId != workoutId || rest.exerciseId != exerciseId || rest.startedAt != startedAt) return
        if (rest.setNumber == number) return
        current = rest.copy(setNumber = number)
        persist()
    }

    private fun replace(rest: Rest) {
        current = rest
        persist()
        scope.launch { alertOrder.withLock { alert.schedule(rest.endsAt, rest.exerciseName) } }
    }

    /**
     * A rest of a workout that the device no longer keeps is dropped, without a flash (ARCH-006 D-1, Consequences).
     * [keptWorkoutIds] are the ids of the workouts the device keeps.
     */
    fun dropIfNotKept(keptWorkoutIds: Set<String>) {
        val rest = current ?: return
        if (rest.workoutId !in keptWorkoutIds) skip()
    }

    /** The copy of the last answer of the server, or null on a device that has none. */
    val lastAnswer: RestSettingsDto? get() = copy

    /** Reads what the device kept, then reads the settings and sends what is pending. Once, at the app's start. */
    suspend fun load() {
        if (ready) return
        val timer = store.read(userId)
        if (cleared) return
        kept = timer
        // What was changed before the read finished stays over what was kept.
        if (copy == null) copy = timer.settings
        if (pending.timer == null && pending.times.isEmpty()) pending = timer.pending
        if (current == null) current = timer.rest
        ready = true
        startSender()
        refresh()
        readAlert()
        wake.trySend(Unit)
    }

    /**
     * Reads the phone's state again, and removes a rest alert that was shown and not tapped, as the app is on screen
     * (CP-006/US-5.AC-2, ARCH-006 D-4). Only a rest that is over can have a shown alert, so a running one keeps its own.
     */
    private fun readAlert() {
        if (cleared) return
        scope.launch {
            alertOrder.withLock {
                val state = alert.state()
                if (cleared) return@withLock
                val before = alertState
                alertState = state
                val rest = current
                if (rest != null && rest.endsAt <= clock.now()) {
                    alert.cancel()
                } else if (rest != null && state == RestAlertState.Allowed && before == RestAlertState.AllowedMaybeLate) {
                    // The user came back with "Alarms & reminders" given: the running rest is set again, exact (ARCH-006 D-3).
                    alert.schedule(rest.endsAt, rest.exerciseName)
                }
            }
        }
    }

    /**
     * The rest timer is on in a current workout that is shown (CP-006/US-5.AC-3): when the phone was not asked yet, the explanation
     * is shown. Never at another moment, never twice in a session.
     */
    fun askIfNeeded() {
        if (cleared || askedHere || explaining || !timerOn || alertState != RestAlertState.NotAsked) return
        explaining = true
    }

    /** "Continue" in the explanation: the phone asks for permission, and its answer is the new state. */
    fun continueExplanation() {
        if (!explaining) return
        explaining = false
        askedHere = true
        scope.launch {
            alertOrder.withLock {
                val state = alert.ask()
                if (!cleared) alertState = state
            }
        }
    }

    /** "Open phone settings" and "Allow alerts on time": the phone's settings page for the state. */
    fun openSettings() {
        scope.launch { alertOrder.withLock { alert.openSettings() } }
    }

    /** The user turns the rest timer on or off: shown at once, kept, and sent (CP-006/US-1.AC-2). */
    fun setTimer(on: Boolean) {
        if (cleared) return
        pending = pending.copy(timer = PendingTimer(on, clock.now()))
        // Turned off: the rest ends without a flash, its alert with it (ARCH-006 D-1, CP-006/US-1.AC-4).
        if (!on) skip()
        changed()
    }

    /** The user changes the own rest time of [exerciseId] to [seconds]: shown at once, kept, and sent (CP-006/US-6). */
    fun setRestTime(exerciseId: String, seconds: Int) {
        if (cleared) return
        pending = pending.copy(times = pending.times + (exerciseId to PendingRestTime(seconds, clock.now())))
        changed()
    }

    /** A new workout is opened: the settings are read, and what is pending is sent at once. */
    fun opened() {
        refresh()
        wake.trySend(Unit)
    }

    /** The app returns to the screen: what is pending is sent at once, and the settings are read when the last read is old. */
    fun returned() {
        wake.trySend(Unit)
        readAlert()
        val last = lastRead
        if (last == null || clock.now() - last > READ_AFTER) refresh()
    }

    /** "Log out" and the deletion of the account: nothing of the account is kept on the device, pending changes included. */
    fun clearAll() {
        cleared = true
        sender?.cancel()
        sender = null
        copy = null
        explaining = false
        pending = PendingRestChanges()
        kept = UserTimer()
        current = null
        // Whatever is scheduled is cancelled and a shown alert removed, rest or not (ARCH-006 §9).
        scope.launch { alertOrder.withLock { alert.cancel() } }
        scope.launch { order.withLock { store.clear(userId) } }
    }

    /** The app pauses: a copy that only mirrors an answer is written to the store now. Changes are written when they are made. */
    fun flush() {
        if (copyUnwritten) persist()
    }

    /** The session ends: what is pending stays in the store and is sent at the next start. */
    fun close() {
        sender?.cancel()
        sender = null
        flush()
    }

    private fun changed() {
        persist()
        startSender()
        wake.trySend(Unit)
    }

    private fun persist() {
        copyUnwritten = false
        scope.launch {
            order.withLock {
                // Written from the state of the moment the lock is held, so that a late write never replaces a newer one.
                if (!cleared) store.write(userId, kept.copy(settings = copy, pending = pending, rest = current))
            }
        }
    }

    private fun refresh() {
        if (reading || cleared) return
        reading = true
        val before = answers
        scope.launch {
            try {
                val settings = server.settings()
                // An answer to a change came in meanwhile: it is newer than this one.
                if (answers == before && !cleared) {
                    copy = settings
                    // The device's copy is kept at once, so that it is there whenever the app is closed (ARCH-006 D-5).
                    persist()
                }
                lastRead = clock.now()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error. Nothing is shown.
            } finally {
                reading = false
            }
        }
    }

    private fun startSender() {
        if (sender?.isActive == true || cleared) return
        sender = scope.launch {
            var wait = RETRY_FIRST
            while (true) {
                if (pending.timer == null && pending.times.isEmpty()) {
                    wake.receive()
                    wait = RETRY_FIRST
                }
                sendPending()
                if (pending.timer == null && pending.times.isEmpty()) continue
                // A timer job, not withTimeoutOrNull: the timeout of a composition's dispatcher doesn't follow a test's clock.
                val timer = launch {
                    delay(wait)
                    wake.trySend(Unit)
                }
                wake.receive()
                timer.cancel()
                wait = minOf(wait * 2, RETRY_LONGEST)
            }
        }
    }

    private suspend fun sendPending() {
        pending.timer?.let { change ->
            val sent = call { server.setTimer(RestTimerInputDto(change.on, change.changedAt)) }
            // A newer change made while this one was on its way stays.
            applyAnswer(sent) { if (pending.timer == change) pending = pending.copy(timer = null) }
        }
        pending.times.toMap().forEach { (exerciseId, change) ->
            val sent = call { server.setTime(exerciseId, RestTimeInputDto(change.seconds, change.changedAt)) }
            applyAnswer(sent) {
                if (pending.times[exerciseId] == change) pending = pending.copy(times = pending.times - exerciseId)
            }
        }
    }

    private fun applyAnswer(sent: Sent, removePending: () -> Unit) {
        if (cleared) return
        when (sent) {
            is Sent.Answered -> {
                answers++
                copy = sent.settings
                removePending()
            }
            Sent.Refused -> removePending()
            Sent.Kept -> return
        }
        persist()
    }

    private suspend fun call(request: suspend () -> RestSettingsDto): Sent = try {
        Sent.Answered(request())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        if (e.status == NOT_FOUND || e.status == UNPROCESSABLE) Sent.Refused else Sent.Kept
    } catch (e: Throwable) {
        Sent.Kept
    }
}

/** The rest keeper of the signed-in session; null where there is none (tests of single screens). */
internal val LocalRestKeeper = compositionLocalOf<RestKeeper?> { null }

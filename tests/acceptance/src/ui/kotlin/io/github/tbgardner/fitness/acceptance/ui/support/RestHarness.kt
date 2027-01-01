@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.tbgardner.fitness.app.rest.RestAlert
import io.github.tbgardner.fitness.app.rest.RestAlertState
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.TimerStore
import io.ktor.http.HttpMethod
import kotlinx.serialization.encodeToString
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * The ui harness of PLAN-006/TASK-6 (TST-006 strategy ui): rest settings kept per account by the faked API ([RestSettingsBook],
 * used by [DraftApi]), a clock the test sets and moves ([SetClock]), a faked rest alert ([FakeRestAlert]), a device with stores of
 * its own ([Device], used by [RestartableApp]), the rest row drawn at steps of the clock ([sampleAtSteps], [Frame]) and the
 * live regions read from the accessibility tree ([liveRegions]).
 *
 * Nothing here names a word of the rest timer's screens: those come with the cases (ARCH-006 §3.2).
 */

/** The predefined rest times in seconds by catalogue exercise id: the `rest` of ARCH-006-catalogue.yaml (CP-006/BR-4). */
val PREDEFINED_REST: Map<String, Int> =
    mapOf(
        "barbell-bench-press" to 180,
        "incline-barbell-bench-press" to 180,
        "decline-barbell-bench-press" to 180,
        "dumbbell-bench-press" to 120,
        "incline-dumbbell-press" to 120,
        "dumbbell-fly" to 60,
        "cable-crossover" to 60,
        "machine-chest-press" to 120,
        "pec-deck" to 60,
        "weighted-dip" to 120,
        "push-up" to 120,
        "deadlift" to 180,
        "rack-pull" to 180,
        "barbell-row" to 120,
        "pendlay-row" to 120,
        "dumbbell-row" to 120,
        "t-bar-row" to 120,
        "seated-cable-row" to 120,
        "lat-pulldown" to 120,
        "weighted-pull-up" to 120,
        "weighted-chin-up" to 120,
        "barbell-shrug" to 60,
        "back-squat" to 180,
        "front-squat" to 180,
        "hack-squat" to 120,
        "goblet-squat" to 120,
        "leg-press" to 120,
        "romanian-deadlift" to 120,
        "bulgarian-split-squat" to 120,
        "walking-lunge" to 120,
        "hip-thrust" to 120,
        "leg-extension" to 60,
        "lying-leg-curl" to 60,
        "standing-calf-raise" to 60,
        "overhead-press" to 180,
        "seated-dumbbell-press" to 120,
        "arnold-press" to 120,
        "machine-shoulder-press" to 120,
        "lateral-raise" to 60,
        "cable-lateral-raise" to 60,
        "front-raise" to 60,
        "rear-delt-fly" to 60,
        "face-pull" to 60,
        "barbell-curl" to 60,
        "dumbbell-curl" to 60,
        "hammer-curl" to 60,
        "preacher-curl" to 60,
        "cable-curl" to 60,
        "close-grip-bench-press" to 120,
        "skull-crusher" to 60,
        "triceps-pushdown" to 60,
        "overhead-triceps-extension" to 60,
        "wrist-curl" to 60,
        "cable-crunch" to 60,
        "machine-crunch" to 60,
        "weighted-decline-sit-up" to 60,
        "weighted-russian-twist" to 60,
        "pallof-press" to 60,
        "cable-woodchopper" to 60,
        "landmine-rotation" to 60,
    )

/** The predefined rest time of a custom exercise: 60 seconds (ARCH-006-catalogue.yaml). */
const val PREDEFINED_REST_CUSTOM = 60

/**
 * The rest settings the faked API keeps per account (ARCH-006 §6, D-5): whether the timer is on, the user's own rest times, and
 * the predefined times. Each change is kept only when its `changedAt` is not older than the change kept for it. A case that
 * sets nothing gets the predefined answer: timer off, no own times. A moment in the future counts as the server's now ([serverNow],
 * D-5); a case that moves the set clock gives the book that clock.
 */
class RestSettingsBook(private val serverNow: () -> Instant = { Clock.System.now() }) {
    private class Account {
        var timerOn = false
        var timerChangedAt: Instant? = null
        val own = mutableMapOf<String, Int>()
        val ownChangedAt = mutableMapOf<String, Instant>()
    }

    private val accounts = mutableMapOf<String, Account>()

    /** The predefined rest times now; [setPredefined] changes one, as a new catalogue on the server does (CP-006/US-6.AC-7). */
    val predefined: MutableMap<String, Int> = PREDEFINED_REST.toMutableMap()

    /** Changes the predefined time of [exerciseId] for every account; own rest times stay. */
    fun setPredefined(exerciseId: String, seconds: Int) {
        predefined[exerciseId] = seconds
    }

    /** What getRestSettings answers [account]. */
    fun settings(account: String): RestSettingsDto {
        val kept = accounts[account]
        return RestSettingsDto(kept?.timerOn ?: false, predefined.toMap(), PREDEFINED_REST_CUSTOM, kept?.own?.toMap() ?: emptyMap())
    }

    /** Keeps the user's own times and the timer for a case that starts with them (no `changedAt` check). */
    fun seed(account: String, timerOn: Boolean? = null, own: Map<String, Int> = emptyMap()) {
        val kept = accounts.getOrPut(account) { Account() }
        timerOn?.let { kept.timerOn = it }
        kept.own += own
    }

    /** setRestTimer: kept when [changedAt] is not older than the change kept; answers the kept settings either way. */
    fun setTimer(account: String, on: Boolean, changedAtSent: Instant): RestSettingsDto {
        val changedAt = minOf(changedAtSent, serverNow())
        val kept = accounts.getOrPut(account) { Account() }
        if (kept.timerChangedAt?.let { changedAt >= it } != false) {
            kept.timerOn = on
            kept.timerChangedAt = changedAt
        }
        return settings(account)
    }

    /** setRestTime: the same rule, for one exercise; no other exercise changes. */
    fun setTime(account: String, exerciseId: String, seconds: Int, changedAtSent: Instant): RestSettingsDto {
        val changedAt = minOf(changedAtSent, serverNow())
        val kept = accounts.getOrPut(account) { Account() }
        if (kept.ownChangedAt[exerciseId]?.let { changedAt >= it } != false) {
            kept.own[exerciseId] = seconds
            kept.ownChangedAt[exerciseId] = changedAt
        }
        return settings(account)
    }

    /** Whether [exerciseId] is one the API knows: a catalogue exercise or one of the fake's exercises. */
    fun knows(exerciseId: String): Boolean = exerciseId in predefined || FakeExercises.all.any { it.id == exerciseId }
}

/**
 * What a faked API answers a call that no case sets up: the predefined rest settings for `GET /rest-settings` (a scenario without
 * rest settings of its own gets the predefined answer, so the app's read at its start can be decoded), else an empty list.
 */
fun otherAnswer(method: HttpMethod, path: String): String = if (method == HttpMethod.Get && path.trimEnd('/') == "/rest-settings") {
    ApiJson.encodeToString(RestSettingsBook().settings("account"))
} else {
    "[]"
}

/** The clock of a rest case: the test sets it ([set]) and moves it ([advance]). It only moves when the test says so. */
class SetClock(start: Instant = FixedTime.DRAFT_NOW) : Clock {
    private var current = start

    override fun now(): Instant = current

    fun set(instant: Instant) {
        current = instant
    }

    fun advance(by: Duration) {
        current += by
    }
}

/** The most that a move of the clock advances the test's frame clock: longer moves only move the app's clock beyond it. */
private const val MOST_FRAMES_MS = 30_000L

/**
 * Moves [clock] by [by] and the test's own frame clock by as much, so that what the app draws or waits for with time (the rest
 * row's countdown, a flash) goes on, and the app reads the new time when it asks.
 */
fun ComposeUiTest.moveClock(clock: SetClock, by: Duration) {
    clock.advance(by)
    // The test's frame clock costs a frame per 16 ms, about 0.8 ms each: 3:20 took 10 s (FLC-162). What the app waits for with time
    // (the countdown's wake-up, a flash) reads the app's clock, moved above, when it wakes, so a long move needs no more frames than
    // the longest wait of the app (10 s for "Undo") to wake everything up. A wait that
    // the cap does not cover is the rest keeper's retry backoff (up to 5 min): a long move lets fewer of its retries fire.
    mainClock.advanceTimeBy(minOf(by.inWholeMilliseconds, MOST_FRAMES_MS))
    waitForIdle()
}

/** What the faked rest alert was given by `schedule`. */
data class ScheduledAlert(val endsAt: Instant, val exerciseName: String)

/**
 * The rest alert faked (ARCH-006 §3.1): it records what is asked, scheduled, shown, cancelled and vibrated. [state] is the
 * notification state the phone is in, one of each [RestAlertState]; `ask` ends in [answerToAsk] and records the question.
 * "No rest alert" is asserted as nothing [scheduled]. A phone, as opposed to the web, is an alert whose state is not
 * [RestAlertState.NotAvailable].
 *
 * An alert is scheduled only while the state allows alerts ([RestAlertState.Allowed], [RestAlertState.AllowedMaybeLate]); every
 * call is kept in [scheduleCalls]. The phone shows a scheduled alert at its end moment: the test calls [showDue] with the time.
 */
class FakeRestAlert(var state: RestAlertState = RestAlertState.Allowed, var answerToAsk: RestAlertState = RestAlertState.Allowed) :
    RestAlert {
    /** How many times the phone's question was shown. */
    var asked = 0
        private set

    /** Every call of `schedule`, also one the state doesn't allow. */
    val scheduleCalls = mutableListOf<ScheduledAlert>()

    /** The alert that is scheduled now, or none. */
    var scheduled: ScheduledAlert? = null
        private set

    /** The alerts shown and not removed. */
    val shown = mutableListOf<ScheduledAlert>()

    /** Every alert that was shown, also one that was removed. */
    val everShown = mutableListOf<ScheduledAlert>()

    var cancelled = 0
        private set
    var vibrations = 0
        private set
    var settingsOpened = 0
        private set

    private val allows get() = state == RestAlertState.Allowed || state == RestAlertState.AllowedMaybeLate

    override suspend fun state(): RestAlertState = state

    override suspend fun ask(): RestAlertState {
        asked++
        state = answerToAsk
        return state
    }

    override suspend fun schedule(endsAt: Instant, exerciseName: String) {
        val alert = ScheduledAlert(endsAt, exerciseName)
        scheduleCalls += alert
        scheduled = alert.takeIf { allows }
    }

    override suspend fun cancel() {
        cancelled++
        scheduled = null
        shown.clear()
    }

    override suspend fun openSettings() {
        settingsOpened++
    }

    override fun vibrate() {
        vibrations++
    }

    /** The phone's clock reaches [now]: a scheduled alert whose end moment has come is shown. */
    fun showDue(now: Instant) {
        val alert = scheduled ?: return
        if (alert.endsAt <= now) {
            shown += alert
            everShown += alert
            scheduled = null
        }
    }
}

/**
 * The lifecycle of a device's app, which the test moves: the app is in the foreground ("resumed") until [goToBackground] (the user
 * locks the phone or switches to another app: pause, then stop) and again from [comeBack] (start, then resume). The app reads it
 * where it reads the platform's own (`LocalLifecycleOwner`), so what it does "in the background" (ARCH-006 D-2) runs here too.
 */
class DeviceLifecycle : LifecycleOwner {
    private val observers = mutableListOf<LifecycleEventObserver>()
    private var state = Lifecycle.State.RESUMED

    // The test classpath has the lifecycle's interfaces and no registry: this one keeps the state and tells its observers.
    private val registry = object : Lifecycle() {
        override val currentState: State get() = state

        override fun addObserver(observer: LifecycleObserver) {
            val watcher = observer as LifecycleEventObserver
            observers += watcher
            // As the platform's: an observer is brought up to the state the app is in.
            watcher.onStateChanged(this@DeviceLifecycle, Event.ON_CREATE)
            if (state.isAtLeast(State.STARTED)) watcher.onStateChanged(this@DeviceLifecycle, Event.ON_START)
            if (state.isAtLeast(State.RESUMED)) watcher.onStateChanged(this@DeviceLifecycle, Event.ON_RESUME)
        }

        override fun removeObserver(observer: LifecycleObserver) {
            observers -= observer as LifecycleEventObserver
        }
    }

    override val lifecycle: Lifecycle get() = registry

    /** Whether the app is in the foreground now. */
    val inForeground: Boolean get() = state.isAtLeast(Lifecycle.State.RESUMED)

    private fun dispatch(event: Lifecycle.Event, to: Lifecycle.State) {
        state = to
        observers.toList().forEach { it.onStateChanged(this, event) }
    }

    fun goToBackground() {
        dispatch(Lifecycle.Event.ON_PAUSE, Lifecycle.State.STARTED)
        dispatch(Lifecycle.Event.ON_STOP, Lifecycle.State.CREATED)
    }

    fun comeBack() {
        dispatch(Lifecycle.Event.ON_START, Lifecycle.State.STARTED)
        dispatch(Lifecycle.Event.ON_RESUME, Lifecycle.State.RESUMED)
    }
}

/**
 * One device: the stores that outlive the app's composition ([drafts], [timers]), its rest [alert] and its [lifecycle]. A second
 * device is a second [Device]: stores of its own, the same faked API.
 */
class Device(
    val drafts: DraftStore = InMemoryDraftStore(),
    val timers: TimerStore = InMemoryTimerStore(),
    val alert: FakeRestAlert = FakeRestAlert(),
    val lifecycle: DeviceLifecycle = DeviceLifecycle(),
    /** The hints shown, the keyboard, the text size and the way back (PLAN-010/TASK-6); every hint shown unless the test says not. */
    val phone: Phone = Phone(),
)

/** A line of one drawn frame of a node: the colour of the pixel at its middle, as ARGB. */
data class Frame(val at: Instant, val colour: Int)

/**
 * Draws [node] at steps of the set [clock]: [count] frames, the first at the clock's time now, each [step] after the one before.
 * The row's flash is counted from them with [changes] (CP-006/NFR-3: at most 2 flashes a second).
 */
fun ComposeUiTest.sampleAtSteps(clock: SetClock, node: SemanticsNodeInteraction, step: Duration, count: Int): List<Frame> =
    (0 until count).map { i ->
        if (i > 0) moveClock(clock, step)
        val image = node.captureToImage().toPixelMap()
        Frame(clock.now(), image[image.width / 2, image.height / 2].toArgb())
    }

/** How many times the colour changes from one frame to the next. */
fun List<Frame>.changes(): Int = zipWithNext().count { (a, b) -> a.colour != b.colour }

/** What a live region says to the screen reader: its [mode] and its [text]. */
data class LiveRegionText(val mode: LiveRegionMode, val text: String)

/** The live regions of the accessibility tree now, in tree order: their mode and their text (or label when they have no text). */
fun ComposeUiTest.liveRegions(): List<LiveRegionText> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), useUnmergedTree = true).fetchSemanticsNodes().map { node ->
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
            .ifBlank { node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ") }
        LiveRegionText(node.config[SemanticsProperties.LiveRegion], text)
    }

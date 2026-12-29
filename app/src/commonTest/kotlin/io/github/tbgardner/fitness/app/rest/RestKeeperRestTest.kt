@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.remainingSeconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The rest half of the rest keeper (ARCH-006 D-1, CP-006/BR-2). */
class RestKeeperRestTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private class Clk(var at: Instant) : Clock {
        override fun now() = at
    }

    private class Alert : RestAlert {
        val scheduled = mutableListOf<Pair<Instant, String>>()
        var cancels = 0

        override suspend fun state() = RestAlertState.Allowed

        override suspend fun ask() = RestAlertState.Allowed

        override suspend fun schedule(endsAt: Instant, exerciseName: String) {
            scheduled += endsAt to exerciseName
        }

        override suspend fun cancel() {
            cancels++
        }

        override suspend fun openSettings() = Unit

        override fun vibrate() = Unit
    }

    private val settings = RestSettingsDto(true, mapOf("back-squat" to 180), 60, mapOf("fly" to 60))

    private val server = object : RestServer {
        override suspend fun settings() = settings

        override suspend fun setTimer(input: RestTimerInputDto) = settings

        override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = settings
    }

    @Test
    fun `a rest starts with the rest time of the exercise, is kept in the store and schedules its alert`() = runTest {
        val store = InMemoryTimerStore()
        val alert = Alert()
        val keeper = RestKeeper("u1", store, server, Clk(start), backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        assertEquals(180, keeper.rest?.remainingSeconds(start))
        assertEquals(keeper.rest, store.read("u1").rest)
        assertEquals(listOf((start + 180.seconds) to "Back Squat"), alert.scheduled)
    }

    @Test
    fun `a new rest replaces the old one and its alert`() = runTest {
        val alert = Alert()
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, Clk(start), backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        keeper.start("w1", "fly", "Dumbbell Fly", 1, start + 110.seconds)
        runCurrent()
        assertEquals("fly", keeper.rest?.exerciseId)
        assertEquals(60, keeper.rest?.lengthSeconds)
        assertEquals((start + 170.seconds) to "Dumbbell Fly", alert.scheduled.last())
    }

    @Test
    fun `the rest is read from the store at the start and cleared with the account`() = runTest {
        val store = InMemoryTimerStore()
        val first = RestKeeper("u1", store, server, Clk(start), backgroundScope, Alert())
        first.load()
        runCurrent()
        first.start("w1", "back-squat", "Back Squat", 2, start)
        runCurrent()
        val alert = Alert()
        val again = RestKeeper("u1", store, server, Clk(start), backgroundScope, alert)
        again.load()
        runCurrent()
        assertEquals(2, again.rest?.setNumber)
        again.clearAll()
        runCurrent()
        assertNull(again.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    private suspend fun kotlinx.coroutines.test.TestScope.started(alert: Alert, clock: Clk): RestKeeper {
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, clock, backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 2, start)
        runCurrent()
        return keeper
    }

    @Test
    fun `plus 15 moves the end moment and the alert, and changes no rest time`() = runTest {
        val alert = Alert()
        val keeper = started(alert, Clk(start))
        val now = start + 100.seconds
        keeper.add(now)
        runCurrent()
        assertEquals(95, keeper.rest?.remainingSeconds(now))
        assertEquals(180, keeper.restTimeOf("back-squat"))
        assertEquals((start + 195.seconds) to "Back Squat", alert.scheduled.last())
    }

    @Test
    fun `plus 15 does nothing when more than 10-00 would be left`() = runTest {
        val keeper = started(Alert(), Clk(start))
        keeper.restart(start)
        keeper.setRestTime("back-squat", 600)
        keeper.restart(start)
        val before = keeper.rest
        keeper.add(start + 1.seconds)
        assertEquals(before, keeper.rest)
    }

    @Test
    fun `minus 15 with 15 seconds or less left skips and cancels the alert`() = runTest {
        val alert = Alert()
        val keeper = started(alert, Clk(start))
        keeper.takeOff(start + 100.seconds)
        assertEquals(65, keeper.rest?.remainingSeconds(start + 100.seconds))
        keeper.takeOff(start + 170.seconds)
        runCurrent()
        assertNull(keeper.rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `restart starts a rest with the rest time of now and skip ends it`() = runTest {
        val alert = Alert()
        val keeper = started(alert, Clk(start))
        keeper.restart(start + 100.seconds)
        runCurrent()
        assertEquals(180, keeper.rest?.remainingSeconds(start + 100.seconds))
        keeper.skip()
        runCurrent()
        assertNull(keeper.rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `removing a set above the rest moves it up, removing the set itself or one below does not`() = runTest {
        val keeper = started(Alert(), Clk(start))
        keeper.setRemoved("w1", "back-squat", 2)
        assertEquals(2, keeper.rest?.setNumber)
        keeper.setRemoved("w1", "back-squat", 3)
        assertEquals(2, keeper.rest?.setNumber)
        keeper.setRemoved("w1", "back-squat", 1)
        assertEquals(1, keeper.rest?.setNumber)
    }

    /** A keeper with a rest running after set 1 of Back Squat; the store and alert are returned for the checks. */
    private suspend fun kotlinx.coroutines.test.TestScope.running(): Triple<RestKeeper, InMemoryTimerStore, Alert> {
        val store = InMemoryTimerStore()
        val alert = Alert()
        val keeper = RestKeeper("u1", store, server, Clk(start), backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        return Triple(keeper, store, alert)
    }

    @Test
    fun `turning the timer off ends the rest and cancels its alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.setTimer(false)
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `turning the timer on leaves a running rest alone`() = runTest {
        val (keeper, _, alert) = running()
        keeper.setTimer(true)
        runCurrent()
        assertEquals(180, keeper.rest?.remainingSeconds(start))
        assertEquals(0, alert.cancels)
    }

    @Test
    fun `a rest of a workout the device does not keep is dropped, one of the kept workout stays`() = runTest {
        val (keeper, store, alert) = running()
        keeper.dropIfNotKept(setOf("w1"))
        runCurrent()
        assertEquals(180, keeper.rest?.remainingSeconds(start))
        keeper.dropIfNotKept(emptySet())
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `logging out ends the rest and cancels the alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.clearAll()
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `workoutEnded ends the rest, empties the store and cancels the alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.workoutEnded()
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `dateMovedOut ends the rest, empties the store and cancels the alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.dateMovedOut()
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `marking the next set as a drop ends the rest, empties the store and cancels the alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.dropMarked("w1", "back-squat", 2)
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `marking a set that is not the next one, or of another exercise or workout, as a drop leaves the rest`() = runTest {
        val (keeper, store, alert) = running()
        keeper.dropMarked("w1", "back-squat", 3)
        keeper.dropMarked("w1", "back-squat", 1)
        keeper.dropMarked("w1", "fly", 2)
        keeper.dropMarked("w2", "back-squat", 2)
        runCurrent()
        assertEquals(180, keeper.rest?.remainingSeconds(start))
        assertEquals(keeper.rest, store.read("u1").rest)
        assertEquals(0, alert.cancels)
    }

    @Test
    fun `sessionEnded ends the rest, empties the store and cancels the alert`() = runTest {
        val (keeper, store, alert) = running()
        keeper.sessionEnded()
        runCurrent()
        assertNull(keeper.rest)
        assertNull(store.read("u1").rest)
        assertEquals(1, alert.cancels)
    }
}

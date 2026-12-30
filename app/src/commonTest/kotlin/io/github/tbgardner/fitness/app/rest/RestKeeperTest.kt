@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.UserTimer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private class SetClock(var at: Instant) : Clock {
    override fun now(): Instant = at
}

private class FakeRestServer : RestServer {
    var timerOn = false
    var failure: (() -> Throwable)? = null
    var readAnswer: (suspend () -> RestSettingsDto)? = null
    val timerCalls = mutableListOf<Pair<Long, RestTimerInputDto>>()
    val timeCalls = mutableListOf<Pair<String, RestTimeInputDto>>()
    var reads = 0
    var now: () -> Long = { 0 }
    var hold: CompletableDeferred<Unit>? = null

    fun kept() = RestSettingsDto(timerOn, mapOf("back-squat" to 180), 60, emptyMap())

    override suspend fun settings(): RestSettingsDto {
        reads++
        return readAnswer?.invoke() ?: kept()
    }

    override suspend fun setTimer(input: RestTimerInputDto): RestSettingsDto {
        timerCalls += now() to input
        hold?.await()
        failure?.let { throw it() }
        timerOn = input.on
        return kept()
    }

    override suspend fun setTime(exerciseId: String, input: RestTimeInputDto): RestSettingsDto {
        timeCalls += exerciseId to input
        failure?.let { throw it() }
        return kept().copy(own = mapOf(exerciseId to input.seconds))
    }
}

class RestKeeperTest {
    private val start = Instant.parse("2026-12-28T18:00:00Z")

    private class Fixture(scope: TestScope, start: Instant) {
        val clock = SetClock(start)
        val server = FakeRestServer().also { it.now = { scope.currentTime } }
        val store = InMemoryTimerStore()
        val keeper = RestKeeper("u1", store, server, clock, scope.backgroundScope)
    }

    private fun TestScope.fixture() = Fixture(this, start)

    @Test
    fun `a device without a copy shows the timer off until the answer comes and the answer replaces the copy`() = runTest {
        val f = fixture()
        val answer = CompletableDeferred<RestSettingsDto>()
        f.server.readAnswer = { answer.await() }
        f.keeper.load()
        runCurrent()
        assertFalse(f.keeper.timerOn)
        answer.complete(f.server.kept().copy(timerOn = true))
        runCurrent()
        assertTrue(f.keeper.timerOn)
    }

    @Test
    fun `a custom exercise gets the predefined time for custom exercises from the server and 60 without a copy`() = runTest {
        val f = fixture()
        assertEquals(60, f.keeper.restTimeOf("custom-1"))
        f.server.readAnswer = { f.server.kept().copy(predefinedCustom = 90) }
        f.keeper.load()
        runCurrent()
        assertEquals(90, f.keeper.restTimeOf("custom-1"))
        assertEquals(180, f.keeper.restTimeOf("back-squat"))
    }

    @Test
    fun `an answer never overwrites a pending change`() = runTest {
        val f = fixture()
        val answer = CompletableDeferred<RestSettingsDto>()
        f.server.readAnswer = { answer.await() }
        f.server.failure = { IllegalStateException("no connection") }
        f.keeper.load()
        runCurrent()
        f.keeper.setTimer(true)
        runCurrent()
        // The read answers with the timer off: the pending change stays over it.
        answer.complete(f.server.kept().copy(timerOn = false))
        runCurrent()
        assertTrue(f.keeper.timerOn)
        assertTrue(f.keeper.ownTimes.isEmpty())
    }

    @Test
    fun `a change is shown and kept at once and sent with its changedAt`() = runTest {
        val f = fixture()
        f.keeper.load()
        runCurrent()
        f.clock.at = start + 5.seconds
        f.keeper.setTimer(true)
        runCurrent()
        assertEquals(1, f.server.timerCalls.size)
        assertEquals(RestTimerInputDto(true, start + 5.seconds), f.server.timerCalls.single().second)
        assertTrue(f.keeper.timerOn)
        // The answer is the copy; nothing is pending any more.
        assertEquals(true, f.store.read("u1").settings?.timerOn)
        assertTrue(f.store.read("u1").pending.timer == null)
    }

    @Test
    fun `with no connection a change is sent again after 5 seconds doubling to 5 minutes`() = runTest {
        val f = fixture()
        f.server.failure = { IllegalStateException("no connection") }
        f.keeper.load()
        runCurrent()
        f.keeper.setTimer(true)
        runCurrent()
        // The change is shown as on and kept in the store while it can't be sent.
        assertTrue(f.keeper.timerOn)
        assertTrue(f.store.read("u1").pending.timer?.on == true)
        advanceTimeBy(11 * 60 * 1000L)
        runCurrent()
        // The attempts are at 0, 5, 15, 35, 75, 155, 315 and then every 300 s: 615.
        assertEquals(listOf(0L, 5, 15, 35, 75, 155, 315, 615).map { it * 1000 }, f.server.timerCalls.map { it.first }.take(8))
        f.server.failure = null
        advanceTimeBy(5.minutes.inWholeMilliseconds)
        runCurrent()
        assertTrue(f.store.read("u1").pending.timer == null)
        assertTrue(f.keeper.timerOn)
    }

    @Test
    fun `404 and 422 drop a pending change 429 and 5xx keep it`() = runTest {
        for ((status, dropped) in listOf(404 to true, 422 to true, 429 to false, 500 to false, 503 to false)) {
            val f = fixture()
            f.server.failure = { ApiException(status, null) }
            f.keeper.load()
            runCurrent()
            f.keeper.setTimer(true)
            f.keeper.setRestTime("back-squat", 240)
            runCurrent()
            val pending = f.store.read("u1").pending
            assertEquals(!dropped, pending.timer != null, "timer, status $status")
            assertEquals(!dropped, pending.times.isNotEmpty(), "time, status $status")
        }
    }

    @Test
    fun `a dropped change shows what the server has`() = runTest {
        val f = fixture()
        f.server.failure = { ApiException(422, null) }
        f.keeper.load()
        runCurrent()
        f.keeper.setTimer(true)
        runCurrent()
        assertFalse(f.keeper.timerOn)
    }

    @Test
    fun `a change made while another is on its way stays pending after the answer`() = runTest {
        val f = fixture()
        f.keeper.load()
        runCurrent()
        f.server.failure = { IllegalStateException("no connection") }
        f.keeper.setTimer(true)
        runCurrent()
        f.clock.at = start + 1.seconds
        f.keeper.setTimer(false)
        runCurrent()
        assertFalse(f.keeper.timerOn)
        assertEquals(false, f.store.read("u1").pending.timer?.on)
    }

    @Test
    fun `a pending change is sent at once when the app starts again`() = runTest {
        val f = fixture()
        f.server.failure = { IllegalStateException("no connection") }
        f.keeper.load()
        runCurrent()
        f.keeper.setTimer(true)
        runCurrent()
        f.keeper.close()
        f.server.failure = null
        val again = RestKeeper("u1", f.store, f.server, f.clock, backgroundScope)
        again.load()
        runCurrent()
        assertTrue(again.timerOn)
        assertTrue(f.store.read("u1").pending.timer == null)
        assertTrue(f.server.timerOn)
    }

    @Test
    fun `opening a workout sends at once and reads and a return reads only after 15 minutes`() = runTest {
        val f = fixture()
        f.keeper.load()
        runCurrent()
        assertEquals(1, f.server.reads)
        f.keeper.opened()
        runCurrent()
        assertEquals(2, f.server.reads)
        f.clock.at = start + 14.minutes
        f.keeper.returned()
        runCurrent()
        assertEquals(2, f.server.reads)
        f.clock.at = start + 16.minutes
        f.keeper.returned()
        runCurrent()
        assertEquals(3, f.server.reads)
    }

    @Test
    fun `log out clears the copy with the changes that never reached the server`() = runTest {
        val f = fixture()
        f.server.failure = { IllegalStateException("no connection") }
        f.keeper.load()
        runCurrent()
        f.keeper.setTimer(true)
        runCurrent()
        f.keeper.clearAll()
        runCurrent()
        assertFalse(f.keeper.timerOn)
        assertEquals(null, f.store.read("u1").settings)
        assertTrue(f.store.read("u1").pending.timer == null)
    }

    @Test
    fun `a change on its way when the user logs out writes nothing back to the device`() = runTest {
        val f = fixture()
        f.keeper.load()
        runCurrent()
        val answer = CompletableDeferred<Unit>()
        f.server.hold = answer
        f.keeper.setTimer(true)
        runCurrent()
        assertEquals(1, f.server.timerCalls.size, "the change is on its way")
        f.keeper.clearAll()
        answer.complete(Unit)
        runCurrent()
        assertEquals(UserTimer(), f.store.read("u1"))
        assertFalse(f.keeper.timerOn)
    }

    @Test
    fun `a copy that only mirrors an answer is written when the app pauses`() = runTest {
        val f = fixture()
        f.keeper.load()
        runCurrent()
        assertEquals(null, f.store.read("u1").settings)
        f.keeper.flush()
        runCurrent()
        assertEquals(f.server.kept(), f.store.read("u1").settings)
    }
}

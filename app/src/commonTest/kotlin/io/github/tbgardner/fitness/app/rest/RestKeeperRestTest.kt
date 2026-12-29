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
}

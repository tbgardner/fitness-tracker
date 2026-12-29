@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The zero of a rest reached on screen (ARCH-006 D-1, CP-006/US-4.AC-1, US-5.AC-1). */
class RestKeeperZeroTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private class Clk(var at: Instant) : Clock {
        override fun now() = at
    }

    private class Alert : RestAlert {
        var scheduled: Instant? = null
        var cancels = 0
        var vibrations = 0

        override suspend fun state() = RestAlertState.Allowed

        override suspend fun ask() = RestAlertState.Allowed

        override suspend fun schedule(endsAt: Instant, exerciseName: String) {
            scheduled = endsAt
        }

        override suspend fun cancel() {
            scheduled = null
            cancels++
        }

        override suspend fun openSettings() = Unit

        override fun vibrate() {
            vibrations++
        }
    }

    private val settings = RestSettingsDto(true, mapOf("back-squat" to 180), 60, emptyMap())

    private val server = object : RestServer {
        override suspend fun settings() = settings

        override suspend fun setTimer(input: RestTimerInputDto) = settings

        override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = settings
    }

    @Test
    fun `reaching zero on screen cancels the scheduled rest alert and vibrates once`() = runTest {
        val alert = Alert()
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, Clk(start), backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        val rest = keeper.rest!!
        assertEquals(start + 180.seconds, alert.scheduled)
        assertNull(keeper.reachedZeroAt(rest))

        keeper.reachedZero(rest, rest.endsAt)
        keeper.reachedZero(rest, rest.endsAt + 1.seconds)
        runCurrent()

        assertNull(alert.scheduled)
        assertEquals(1, alert.cancels)
        assertEquals(1, alert.vibrations)
        assertEquals(rest.endsAt, keeper.reachedZeroAt(rest))
    }

    @Test
    fun `a rest over when the app opened never flashes or vibrates`() = runTest {
        val store = InMemoryTimerStore()
        val first = RestKeeper("u1", store, server, Clk(start), backgroundScope, Alert())
        first.load()
        runCurrent()
        first.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        val alert = Alert()
        val later = RestKeeper("u1", store, server, Clk(start + 200.seconds), backgroundScope, alert)
        later.load()
        runCurrent()
        val rest = assertNotNull(later.rest)
        assertNull(later.reachedZeroAt(rest))
        assertEquals(0, alert.vibrations)
    }

    @Test
    fun `a rest that was replaced meanwhile does not flash`() = runTest {
        val alert = Alert()
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, Clk(start), backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        val old = keeper.rest!!
        keeper.start("w1", "back-squat", "Back Squat", 2, start + 100.seconds)
        runCurrent()
        keeper.reachedZero(old, old.endsAt)
        assertEquals(0, alert.vibrations)
        assertNull(keeper.reachedZeroAt(old))
    }
}

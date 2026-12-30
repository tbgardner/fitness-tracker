@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package io.github.tbgardner.fitness.app.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The explanation, the phone's question and the stale alert of the rest keeper (CP-006/US-5.AC-2 to AC-4, ARCH-006 D-3, D-4). */
class RestKeeperAlertTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private class Clk(var at: Instant) : Clock {
        override fun now() = at
    }

    private class Alert(var state: RestAlertState, val answer: RestAlertState = RestAlertState.Allowed) : RestAlert {
        var asked = 0
        var cancels = 0
        var settings = 0
        val scheduled = mutableListOf<Pair<Instant, String>>()

        override suspend fun state() = state

        override suspend fun ask(): RestAlertState {
            asked++
            state = answer
            return answer
        }

        override suspend fun schedule(endsAt: Instant, exerciseName: String) {
            scheduled += endsAt to exerciseName
        }

        override suspend fun cancel() {
            cancels++
        }

        override suspend fun openSettings() {
            settings++
        }

        override fun vibrate() = Unit
    }

    private fun server(timerOn: Boolean) = object : RestServer {
        private val settings = RestSettingsDto(timerOn, mapOf("back-squat" to 180), 60, emptyMap())

        override suspend fun settings() = settings

        override suspend fun setTimer(input: RestTimerInputDto) = settings.copy(timerOn = input.on)

        override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = settings
    }

    private suspend fun TestScope.loaded(alert: Alert, clock: Clk = Clk(start), timerOn: Boolean = true): RestKeeper {
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server(timerOn), clock, backgroundScope, alert)
        keeper.load()
        runCurrent()
        return keeper
    }

    @Test
    fun `with the timer on and nobody asked yet the explanation comes first, and Continue makes the phone ask`() = runTest {
        val alert = Alert(RestAlertState.NotAsked)
        val keeper = loaded(alert)
        keeper.askIfNeeded()
        assertTrue(keeper.explaining)
        assertEquals(0, alert.asked)
        keeper.continueExplanation()
        runCurrent()
        assertFalse(keeper.explaining)
        assertEquals(1, alert.asked)
        assertEquals(RestAlertState.Allowed, keeper.alertState)
        keeper.askIfNeeded()
        assertFalse(keeper.explaining)
    }

    @Test
    fun `with the timer off nothing is explained or asked`() = runTest {
        val alert = Alert(RestAlertState.NotAsked)
        val keeper = loaded(alert, timerOn = false)
        keeper.askIfNeeded()
        assertFalse(keeper.explaining)
        assertEquals(0, alert.asked)
    }

    @Test
    fun `turning the timer on asks afterwards, and an answered phone is never asked again`() = runTest {
        val alert = Alert(RestAlertState.NotAsked, answer = RestAlertState.Refused)
        val keeper = loaded(alert, timerOn = false)
        keeper.setTimer(true)
        keeper.askIfNeeded()
        assertTrue(keeper.explaining)
        keeper.continueExplanation()
        runCurrent()
        keeper.setTimer(false)
        keeper.setTimer(true)
        keeper.askIfNeeded()
        assertFalse(keeper.explaining)
        assertEquals(1, alert.asked)
        assertEquals(RestAlertState.Refused, keeper.alertState)
    }

    @Test
    fun `a phone that was asked before is not explained to`() = runTest {
        for (state in listOf(
            RestAlertState.Allowed,
            RestAlertState.Refused,
            RestAlertState.AllowedMaybeLate,
            RestAlertState.NotAvailable,
        )) {
            val alert = Alert(state)
            val keeper = loaded(alert)
            keeper.askIfNeeded()
            assertFalse(keeper.explaining, "$state")
            assertEquals(0, alert.asked)
        }
    }

    @Test
    fun `the state is read again at every return to the app`() = runTest {
        val alert = Alert(RestAlertState.Refused)
        val keeper = loaded(alert)
        assertEquals(RestAlertState.Refused, keeper.alertState)
        alert.state = RestAlertState.Allowed
        keeper.returned()
        runCurrent()
        assertEquals(RestAlertState.Allowed, keeper.alertState)
    }

    @Test
    fun `a return removes the alert of a rest that is over, and leaves a running rest's alone`() = runTest {
        val alert = Alert(RestAlertState.Allowed)
        val clock = Clk(start)
        val keeper = loaded(alert, clock)
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        keeper.returned()
        runCurrent()
        assertEquals(0, alert.cancels)
        clock.at = start + 181.seconds
        keeper.returned()
        runCurrent()
        assertEquals(1, alert.cancels)
    }

    @Test
    fun `the next rest removes the alert of a rest that was over`() = runTest {
        val alert = Alert(RestAlertState.Allowed)
        val clock = Clk(start)
        val keeper = loaded(alert, clock)
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        runCurrent()
        clock.at = start + 181.seconds
        keeper.start("w1", "back-squat", "Back Squat", 2, clock.at)
        runCurrent()
        assertEquals(1, alert.cancels)
        assertEquals(2, alert.scheduled.size)
    }

    @Test
    fun `the link opens the phone's settings`() = runTest {
        val alert = Alert(RestAlertState.Refused)
        val keeper = loaded(alert)
        keeper.openSettings()
        runCurrent()
        assertEquals(1, alert.settings)
    }
}

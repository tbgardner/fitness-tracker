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
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** A running rest is set again, exact, when the user returns with "Alarms & reminders" given (ARCH-006 D-3, PLAN-006/TASK-31). */
class RestKeeperExactAgainTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private class Clk(var at: Instant) : Clock {
        override fun now() = at
    }

    private class Alert(var state: RestAlertState) : RestAlert {
        val scheduled = mutableListOf<Pair<Instant, String>>()

        override suspend fun state() = state

        override suspend fun ask() = state

        override suspend fun schedule(endsAt: Instant, exerciseName: String) {
            scheduled += endsAt to exerciseName
        }

        override suspend fun cancel() = Unit

        override suspend fun openSettings() = Unit

        override fun vibrate() = Unit
    }

    private val server = object : RestServer {
        private val settings = RestSettingsDto(true, mapOf("back-squat" to 90), 60, emptyMap())

        override suspend fun settings() = settings

        override suspend fun setTimer(input: RestTimerInputDto) = settings

        override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = settings
    }

    @Test
    fun `a running rest is scheduled again when the state goes from maybe late to allowed, and not at another return`() = runTest {
        val alert = Alert(RestAlertState.AllowedMaybeLate)
        val clock = Clk(start)
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, clock, backgroundScope, alert)
        keeper.load()
        runCurrent()
        keeper.start("w1", "back-squat", "Back Squat", 2, start)
        runCurrent()
        assertEquals(1, alert.scheduled.size)

        alert.state = RestAlertState.Allowed
        keeper.returned()
        runCurrent()
        assertEquals(2, alert.scheduled.size)
        assertEquals(alert.scheduled[0], alert.scheduled[1])

        keeper.returned()
        runCurrent()
        assertEquals(2, alert.scheduled.size)
    }
}

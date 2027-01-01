@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** ARCH-006 §3.1: the rest alert that does nothing says "not available". */
class RestAlertTest {
    @Test
    fun theUnavailableAlertSaysNotAvailableAndDoesNothing() = runTest {
        val alert: RestAlert = UnavailableRestAlert
        assertEquals(RestAlertState.NotAvailable, alert.state())
        assertEquals(RestAlertState.NotAvailable, alert.ask())
        alert.schedule(Instant.fromEpochMilliseconds(0), "Back Squat")
        alert.cancel()
        alert.openSettings()
        alert.vibrate()
        assertEquals(RestAlertState.NotAvailable, alert.state())
    }
}

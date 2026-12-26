@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.workouts.UnsavedState
import io.github.tbgardner.fitness.app.workouts.UnsavedWorkout
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** CP-005/US-3.AC-3, AC-4: the workout that is saving or not saved is shown whatever the month's list did, on every layout. */
class UnsavedWorkoutCardTest {
    private fun ComposeUiTest.showCalendar(wide: Boolean, state: UnsavedState) {
        // Every request fails: no connection, so the month's list fails too.
        val api = FitnessApiClient(
            baseUrl = "https://api.example.com",
            tokenProvider = AccessTokenProvider { "fake-access-token" },
            engine = MockEngine { respondError(HttpStatusCode.InternalServerError) },
        )
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2026-12-25T18:05:00Z")
        }
        val unsaved = UnsavedWorkout("w-1", state, LocalDate(2026, 12, 25), "18:05", listOf("Back Squat"), null)
        setContent {
            CompositionLocalProvider(LocalClock provides clock, LocalTimeZone provides TimeZone.UTC) {
                CalendarScreen(
                    api,
                    onOpenWorkout = {},
                    onLogWorkout = {},
                    onDay = {},
                    wide = wide,
                    saves = SaveView(unsaved, null, 0, onTryAgain = {}, onOpen = {}),
                )
            }
        }
    }

    private suspend fun ComposeUiTest.waitForText(text: String) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        assertEquals(1, onAllNodes(hasText(text)).fetchSemanticsNodes().size, "\"$text\" is shown")
    }

    @Test
    fun `the wide layout shows Not saved with Try again and Open workout when the month cannot be loaded`() = runComposeUiTest {
        showCalendar(wide = true, UnsavedState.NotSaved)
        waitForText("Not saved")
        waitForText("Try again")
        waitForText("Open workout")
    }

    @Test
    fun `the wide layout shows Saving workout when the month cannot be loaded`() = runComposeUiTest {
        showCalendar(wide = true, UnsavedState.Saving)
        waitForText("Saving workout…")
    }
}

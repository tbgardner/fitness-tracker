@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** ARCH-005 D-7: selecting the same day again sends no second getWorkout request. */
class DayWorkoutRequestsTest {
    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun `selecting the same day again sends no second getWorkout request`() = runComposeUiTest {
        var getWorkoutCalls = 0
        val api = FitnessApiClient(
            baseUrl = "https://api.example.com",
            tokenProvider = AccessTokenProvider { "fake-access-token" },
            engine = MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/workouts/w-1") -> {
                        getWorkoutCalls++
                        respond(
                            """{"id":"w-1","performedAt":"2026-12-03T18:30:00+00:00","localDate":"2026-12-03","exercises":[{"exerciseId":"bench-press","exerciseName":"Bench Press","mainMuscleGroup":"chest","sets":[{"reps":5,"weightKg":100.0}]}],"createdAt":"2026-12-03T19:00:00Z","updatedAt":"2026-12-03T19:00:00Z"}""",
                            headers = json,
                        )
                    }
                    path.endsWith("/workouts") ->
                        respond(
                            """[{"id":"w-1","performedAt":"2026-12-03T18:30:00+00:00","localDate":"2026-12-03","mainMuscleGroups":["chest"],"exerciseNames":["Bench Press"]}]""",
                            headers = json,
                        )
                    else -> respond("[]", headers = json)
                }
            },
        )
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2026-12-10T10:00:00Z")
        }
        setContent {
            CompositionLocalProvider(LocalClock provides clock, LocalTimeZone provides TimeZone.UTC) {
                CalendarScreen(api, onOpenWorkout = {}, onLogWorkout = {}, onDay = {})
            }
        }
        suspend fun select(day: String) {
            waitFor { onAllNodes(hasContentDescription("Calendar day $day", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            onNode(hasContentDescription("Calendar day $day", substring = true)).performClick()
            waitForIdle()
        }

        select("2026-12-03")
        waitFor { onAllNodes(hasText("5 × 100")).fetchSemanticsNodes().isNotEmpty() }
        select("2026-12-04")
        select("2026-12-03")
        waitFor { onAllNodes(hasText("5 × 100")).fetchSemanticsNodes().isNotEmpty() }

        assertEquals(1, getWorkoutCalls, "getWorkout requests for one workout over two selections of its day")
    }

    /** As in the other app tests: other coroutines run in between, since on the web the test and the mock API share a thread. */
    private suspend fun ComposeUiTest.waitFor(condition: () -> Boolean) {
        repeat(500) {
            waitForIdle()
            if (condition()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        assertEquals(true, condition(), "the condition holds")
    }
}

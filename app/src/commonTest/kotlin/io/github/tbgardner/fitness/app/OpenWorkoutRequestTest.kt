@file:OptIn(ExperimentalTime::class, ExperimentalTestApi::class)

package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.rest.OpenWorkoutRequest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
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
import kotlin.test.assertFalse
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The tap on a rest alert opens the unfinished workout (PLAN-006/TASK-31, CP-006/US-5.AC-2, ARCH-006 D-3): from the calendar, and
 * when the request was made before the screens were shown (the app started by the tap). Beyond the acceptance cases.
 */
class OpenWorkoutRequestTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")
    private val clock = object : Clock {
        override fun now() = start
    }
    private val api = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine {
            val body = if ("rest-settings" in
                it.url.encodedPath
            ) {
                """{"timerOn":true,"predefined":{},"predefinedCustom":60,"own":{}}"""
            } else {
                "[]"
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        },
    )

    private suspend fun drafts(withWorkout: Boolean) = InMemoryDraftStore().also {
        if (withWorkout) {
            it.write(
                "user-1",
                WorkoutDraft(
                    DraftKind.NEW,
                    "w-rest",
                    "2026-12-28",
                    "18:00",
                    start.toEpochMilliseconds(),
                    listOf(DraftExercise("back-squat", "Back Squat", listOf(MuscleGroup.LEGS), false, listOf(DraftSet("5", "100")))),
                ),
            )
        }
    }

    private suspend fun ComposeUiTest.show(request: OpenWorkoutRequest, withWorkout: Boolean = true) {
        val store = drafts(withWorkout)
        setContent {
            App(
                SignedInClient,
                api,
                clock,
                TimeZone.of("UTC+2"),
                draftStore = store,
                timerStore = InMemoryTimerStore(),
                openWorkoutRequest = request,
            )
        }
    }

    @Test
    fun `a tap on the rest alert opens the workout from the calendar`() = runComposeUiTest {
        val request = OpenWorkoutRequest()
        show(request)
        waitFor(hasText("Continue workout") and hasClickAction())
        request.request()
        waitFor((hasText("Add exercise") or hasContentDescription("Add exercise")))
        onAllNodes(hasText("Continue workout") and hasClickAction()).assertCountEquals(0)
        assertFalse(request.pending)
    }

    @Test
    fun `a tap that started the app opens the workout once the screens are shown`() = runComposeUiTest {
        val request = OpenWorkoutRequest().also { it.request() }
        show(request)
        waitFor((hasText("Add exercise") or hasContentDescription("Add exercise")))
        assertFalse(request.pending)
    }

    @Test
    fun `a tap with no unfinished workout opens nothing and is taken`() = runComposeUiTest {
        val request = OpenWorkoutRequest().also { it.request() }
        show(request, withWorkout = false)
        waitFor(hasText("Log workout") and hasClickAction())
        waitForIdle()
        onAllNodes((hasText("Add exercise") or hasContentDescription("Add exercise"))).assertCountEquals(0)
        assertFalse(request.pending)
    }

    private suspend fun ComposeUiTest.waitFor(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

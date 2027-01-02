@file:OptIn(ExperimentalTime::class, ExperimentalTestApi::class)

package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.UserTimer
import io.github.tbgardner.fitness.shared.rest.startRest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * "Rest over" on the screens that are not the workout (PLAN-006/TASK-30): next to "Continue workout" on the calendar, and at the
 * bottom of the exercise picker, where it opens the workout. Beyond the acceptance cases; not a case of the Test design.
 */
class RestOverOnOtherScreensTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")
    private val performedAt = PerformedAt(LocalDateTime.parse("2026-12-28T10:00"), UtcOffset(hours = 2))
    private val summary = WorkoutSummaryDto("saved-1", performedAt, performedAt.localDate, listOf(MuscleGroup.CHEST), listOf("Bench Press"))
    private val saved = WorkoutDto(
        "saved-1",
        performedAt,
        performedAt.localDate,
        listOf(WorkoutExerciseDto("bench-press", listOf(SetDto(5, 80.0)), "Bench Press", MuscleGroup.CHEST)),
        start,
        start,
    )
    private val api = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            // The rest settings the device kept, answered again; everything else is an empty list.
            val path = request.url.encodedPath
            val body = when {
                "rest-settings" in path -> """{"timerOn":true,"predefined":{},"predefinedCustom":60,"own":{}}"""
                path.endsWith("/workouts") -> ApiJson.encodeToString(ListSerializer(WorkoutSummaryDto.serializer()), listOf(summary))
                "/workouts/" in path -> ApiJson.encodeToString(WorkoutDto.serializer(), saved)
                else -> "[]"
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        },
    )

    private suspend fun openWithOverRest(test: androidx.compose.ui.test.ComposeUiTest, whileRunning: Boolean, wide: Boolean = false) {
        with(test) {
            val now = if (whileRunning) start + 30.seconds else start + 120.seconds
            val clock = object : Clock {
                override fun now() = now
            }
            val drafts = InMemoryDraftStore()
            drafts.write(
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
            val timers = InMemoryTimerStore()
            timers.write(
                "user-1",
                UserTimer(
                    RestSettingsDto(true, emptyMap(), 60, emptyMap()),
                    rest = startRest("w-rest", "back-squat", "Back Squat", 1, 60, start),
                ),
            )
            setContent { App(SignedInClient, api, clock, TimeZone.of("UTC+2"), draftStore = drafts, timerStore = timers, allowWide = wide) }
            waitFor(hasText("Continue workout") and hasClickAction())
        }
    }

    private val restOver = hasText("Rest over") and hasClickAction()

    @Test
    fun `while the rest runs the calendar shows nothing of it`() = runComposeUiTest {
        openWithOverRest(this, whileRunning = true)
        waitForIdle()
        onAllNodes(hasText("Rest over")).assertCountEquals(0)
    }

    @Test
    fun `an over rest shows next to Continue workout on the calendar and at the bottom of the exercise picker and opens the workout`() =
        runComposeUiTest {
            openWithOverRest(this, whileRunning = false)
            waitFor(restOver)
            onAllNodes(hasText("Continue workout") and hasClickAction()).assertCountEquals(1)

            // The calendar's bar opens the workout, where the rest row says it too.
            onNode(restOver).performClick()
            waitForIdle()
            // The mouse that clicked above may rest on the icon and show its name in a label: the button is the one with a click.
            onAllNodes(
                (hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction(),
            ).onFirst().performScrollTo().performClick()
            waitForIdle()

            // The picker shows the bar, and choosing it returns to the workout.
            waitFor(restOver)
            onAllNodes(restOver).assertCountEquals(1)
            onNode(restOver).performClick()
            waitForIdle()
            onNode(hasText("Add exercise") or hasContentDescription("Add exercise")).assertExists()
            onAllNodes(restOver).assertCountEquals(0)
        }

    @Test
    fun `in a wide window the bar stands above Continue workout and does not overlap it`() = runComposeUiTest {
        openWithOverRest(this, whileRunning = false, wide = true)
        waitFor(restOver)
        val bar = onNode(restOver).getBoundsInRoot()
        val start = onNode(hasText("Continue workout") and hasClickAction()).getBoundsInRoot()
        assertTrue(bar.bottom <= start.top, "the bar ($bar) is above Continue workout ($start)")
    }

    @Test
    fun `a saved workout opened from the calendar shows no Rest over`() = runComposeUiTest {
        openWithOverRest(this, whileRunning = false)
        waitFor(restOver)
        val day = hasContentDescription("Calendar day 2026-12-28", substring = true) and hasClickAction()
        waitFor(day)
        onNode(day).performClick()
        waitFor(hasText("Bench Press", substring = true))
        onAllNodes(hasText("Bench Press", substring = true)).onFirst().performClick()
        waitFor((hasText("Save workout") or hasContentDescription("Save workout")))
        waitForIdle()
        onAllNodes(hasText("Rest over")).assertCountEquals(0)
    }

    /** Waits for a node, letting the mock API answer in between: on the web the test and the mock API share one thread. */
    private suspend fun ComposeUiTest.waitFor(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

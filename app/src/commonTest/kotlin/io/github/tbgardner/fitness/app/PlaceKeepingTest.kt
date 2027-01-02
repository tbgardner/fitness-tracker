@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.delete_account_warning
import io.github.tbgardner.fitness.app.resources.workout_first_time
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * FLC-042: what loads after the first frame does not move the controls below it. Each test records the place of a control
 * before the answer and compares it with the place after.
 */
class PlaceKeepingTest {
    @Test
    fun theWordmarkHasItsFullSizeInTheFirstFrame() = runComposeUiTest {
        setContent { Wordmark() }

        val first = onNodeWithContentDescription("Fiare").getBoundsInRoot()
        // The bounds are rounded to whole pixels.
        assertTrue(abs(first.width.value - 102.34f) < 1f, "width ${first.width}")
        assertTrue(abs(first.height.value - 32f) < 1f, "height ${first.height}")
    }

    @Test
    fun aFirstTimeAnswerDoesNotMoveTheButtonsWithOneExercise() = runComposeUiTest {
        val api = PreviousApi(answer = PreviousPerformanceResultDto(null))
        openWithExercises(api, "Bench Press")
        val before = settledPlaces("Bench Press")

        api.gate.complete(Unit)
        waitForNode(hasText(getString(Res.string.workout_first_time)))

        assertOnlyMovedDown(before, places("Bench Press"))
    }

    @Test
    fun aFirstTimeAnswerDoesNotMoveTheButtonsWithTwoExercises() = runComposeUiTest {
        val api = PreviousApi(answer = PreviousPerformanceResultDto(null))
        openWithExercises(api, "Bench Press", "Back Squat")
        // Only the exercise added last is open (CP-010/US-8): Bench Press is a closed card with no "Add set" button.
        val before = settledPlaces("Back Squat")

        api.gate.complete(Unit)
        waitForNode(hasText(getString(Res.string.workout_first_time)))

        assertOnlyMovedDown(before, places("Back Squat"))
    }

    /**
     * CP-010/US-1.AC-5: the place kept is one line, as a date needs, so that a date doesn't leave an empty line; "First time logging
     * this exercise" may need more lines, and then what is below moves down by them. Nothing else changes: not the size, not the
     * side, and nothing moves up.
     */
    private fun assertOnlyMovedDown(before: List<DpRect>, after: List<DpRect>) {
        assertEquals(before.size, after.size)
        before.zip(after).forEach { (was, now) ->
            assertEquals(was.left, now.left)
            assertEquals(was.width, now.width)
            // Moved down, a button can reach the edge of the window, where its box is cut: it never gets taller.
            assertTrue(now.height <= was.height, "$now is taller than $was")
            assertTrue(now.top >= was.top, "$now stands higher than $was")
        }
    }

    @Test
    fun anEarlierWorkoutsDateDoesNotMoveTheFieldsOfAnExerciseWithAsManySets() = runComposeUiTest {
        val earlier = PreviousPerformanceDto("w-0", PerformedAt.parse("2026-11-12T18:00:00+02:00"), listOf(SetDto(8, 60.0)))
        val api = PreviousApi(answer = PreviousPerformanceResultDto(earlier))
        openWithExercises(api, "Bench Press")
        press("Add set to Bench Press")
        val before = settledPlaces("Bench Press")
        val reps = onNode(firstReps).getBoundsInRoot()

        api.gate.complete(Unit)
        waitForNode(hasText("12 November"))

        assertEquals(before, places("Bench Press"))
        assertEquals(reps, onNode(firstReps).getBoundsInRoot())
    }

    @Test
    fun theLineThatOnlyKeepsThePlaceIsNotInTheAccessibilityTree() = runComposeUiTest {
        val api = PreviousApi(answer = PreviousPerformanceResultDto(null))
        openWithExercises(api, "Bench Press")

        onAllNodes(hasText(getString(Res.string.workout_first_time))).assertCountEquals(0)
    }

    /** The warning is loaded when the confirmation is first drawn: it is there in the frame that shows the screen. */
    @Test
    fun theDeletionWarningIsThereInTheFirstFrameOfTheConfirmation() = runComposeUiTest {
        val api = PreviousApi(answer = PreviousPerformanceResultDto(null))
        setContent { App(SignedInClient, api.client, draftStore = InMemoryDraftStore()) }
        press("Profile")
        waitForNode(hasText("Delete account") and hasClickAction())
        press("Delete account")

        onNode(hasText(getString(Res.string.delete_account_warning))).assertExists()
    }

    private suspend fun ComposeUiTest.openWithExercises(api: PreviousApi, vararg names: String) {
        val now = Instant.parse("2026-11-19T16:30:00Z")
        val clock = object : Clock {
            override fun now() = now
        }
        setContent { App(SignedInClient, api.client, clock, TimeZone.of("UTC+2"), draftStore = InMemoryDraftStore()) }
        pressInView("Log workout")
        names.forEach { name ->
            press("Add exercise")
            waitForNode(hasText(name) and hasClickAction())
            press(name)
        }
    }

    /** The reps field of set 1, named by its accessibility label (no caption is drawn). */
    private val firstReps = hasSetTextAction() and hasContentDescription("Bench Press set 1 reps")

    /** The place of every "Add set to ..." and of "Add exercise", which is below all the entries. */
    private fun ComposeUiTest.places(vararg names: String): List<DpRect> = names.map {
        onNode((hasText("Add set to $it") or hasContentDescription("Add set to $it")) and hasClickAction()).getBoundsInRoot()
    } +
        onNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction()).getBoundsInRoot()

    /** The places once the texts of the screen itself (resources fetched on the web) are loaded: two reads 50 ms apart agree. */
    private suspend fun ComposeUiTest.settledPlaces(vararg names: String): List<DpRect> {
        var last = places(*names)
        repeat(100) {
            withContext(Dispatchers.Default) { delay(50) }
            waitForIdle()
            val now = places(*names)
            if (now == last) return now
            last = now
        }
        return last
    }

    private fun ComposeUiTest.press(text: String) {
        val node = onNode((hasText(text) or hasContentDescription(text)) and hasClickAction())
        var parent = node.fetchSemanticsNode().parent
        var scrolls = false
        while (parent != null) {
            if (SemanticsActions.ScrollBy in parent.config) scrolls = true
            parent = parent.parent
        }
        (if (scrolls) node.performScrollTo() else node).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pressInView(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

/**
 * CP-010/NFR-2, UXD-010 §5 "Large text": at 200% text on a phone 360 dp wide a set row breaks into two lines (the previous
 * performance, then the fields and the link icon), and nothing is cut or leaves the screen.
 */
class LargeTextRowsTest {
    @Test
    fun aSetRowBreaksIntoTwoLinesAndNothingIsCutAt200PercentAnd360Dp() = runComposeUiTest {
        val earlier = PreviousPerformanceDto(
            "w-0",
            PerformedAt.parse("2026-11-12T18:00:00+02:00"),
            listOf(SetDto(10, 102.5), SetDto(8, 100.0)),
        )
        val api = PreviousApi(answer = PreviousPerformanceResultDto(earlier))
        val now = Instant.parse("2026-11-19T16:30:00Z")
        val clock = object : Clock {
            override fun now() = now
        }
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                Box(Modifier.width(360.dp)) {
                    App(SignedInClient, api.client, clock, TimeZone.of("UTC+2"), draftStore = InMemoryDraftStore())
                }
            }
        }
        onNode(hasText("Log workout") and hasClickAction()).performClick()
        waitForIdle()
        onNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction()).performClick()
        waitForNode(hasText("Bench Press") and hasClickAction())
        onNode(hasText("Bench Press") and hasClickAction()).performClick()
        waitForIdle()
        // An added exercise has no set yet: two sets are added.
        repeat(2) {
            onNode(hasContentDescription("Add set to Bench Press") and hasClickAction())
                .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()
        }
        api.gate.complete(Unit)
        waitForNode(hasText("12 November"))

        val reps = hasSetTextAction() and hasContentDescription("Bench Press set 2 reps")
        val weight = hasSetTextAction() and hasContentDescription("Bench Press set 2 weight (kg)")
        onNode(reps).performScrollTo().performTextInput("10")
        onNode(weight).performTextInput("102.5")
        waitForIdle()

        val previous = onNode(hasContentDescription("Previous performance set 2"), useUnmergedTree = true)
        val previousBox = previous.getBoundsInRoot()
        val repsBox = onNode(reps).getBoundsInRoot()
        val weightBox = onNode(weight).getBoundsInRoot()
        val link = onNode(hasContentDescription("Bench Press set 2 is a drop of set 1") and hasClickAction()).getBoundsInRoot()
        // Two lines: the previous performance above, the fields and the link icon in one line below it.
        assertTrue(repsBox.top >= previousBox.bottom - 1.dp, "the fields ($repsBox) stand under the previous performance ($previousBox)")
        assertEquals(repsBox.top, weightBox.top)
        assertTrue(link.left >= weightBox.right - 1.dp, "the link icon ($link) follows the fields ($weightBox)")
        // Nothing leaves the 360 dp of the screen.
        listOf(previousBox, repsBox, weightBox, link).forEach { assertTrue(it.left >= 0.dp && it.right <= 360.dp, "$it is inside 360 dp") }
        // The previous performance, the date and the first-time line are drawn in full.
        assertDrawnInFull(previous.fetchSemanticsNode())
        assertDrawnInFull(onNode(hasText("12 November"), useUnmergedTree = true).fetchSemanticsNode())
        // Both numbers fit in their fields.
        assertEquals("10", onNode(reps).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text)
        assertEquals("102.5", onNode(weight).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text)
        assertTrue(repsBox.width >= 48.dp && weightBox.width >= 48.dp, "the fields keep room: $repsBox, $weightBox")
    }

    private fun assertDrawnInFull(node: SemanticsNode) {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.first()
        assertTrue(!layout.didOverflowHeight && !layout.didOverflowWidth, "the text is not cut off")
        assertEquals(layout.layoutInput.text.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
    }

    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

/** The link icon stays reachable with the keyboard, and a press on it leaves the cursor where it was (CP-010/NFR-2, CP-005/US-2). */
class LinkIconFocusTest {
    @Test
    fun aPressLeavesTheCursorAndTheKeyboardTogglesTheIcon() = runComposeUiTest {
        val api = PreviousApi(answer = PreviousPerformanceResultDto(null))
        api.gate.complete(Unit)
        val now = Instant.parse("2026-11-19T16:30:00Z")
        val clock = object : Clock {
            override fun now() = now
        }
        setContent { App(SignedInClient, api.client, clock, TimeZone.of("UTC+2"), draftStore = InMemoryDraftStore()) }
        onNode(hasText("Log workout") and hasClickAction()).performClick()
        waitForIdle()
        onNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction()).performClick()
        repeat(500) {
            waitForIdle()
            if (onAllNodes(hasText("Bench Press") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) return@repeat
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(hasText("Bench Press") and hasClickAction()).performClick()
        waitForIdle()
        repeat(2) {
            onNode(hasContentDescription("Add set to Bench Press") and hasClickAction())
                .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()
        }
        val reps = hasSetTextAction() and hasContentDescription("Bench Press set 1 reps")
        val link = hasContentDescription("Bench Press set 2 is a drop of set 1") and hasClickAction()
        onNode(reps).performScrollTo().requestFocus()
        waitForIdle()
        onNode(reps).assertIsFocused()
        // A press on the icon turns it on and leaves the cursor in the field.
        onNode(link).performScrollTo().performClick()
        waitForIdle()
        onNode(link).assert(isOn())
        onNode(reps).assertIsFocused()
        // The keyboard reaches it and toggles it.
        onNode(link).requestFocus()
        onNode(link).assertIsFocused()
        onNode(link).performKeyInput {
            keyDown(Key.Spacebar)
            keyUp(Key.Spacebar)
        }
        waitForIdle()
        onNode(link).assert(isOff())
    }
}

/** listExercises answers two exercises, getPreviousPerformance answers [answer] once [gate] is open, getProfile a profile. */
private class PreviousApi(private val answer: PreviousPerformanceResultDto) {
    val gate = CompletableDeferred<Unit>()
    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("previous-performance") -> {
                    gate.await()
                    respond(ApiJson.encodeToString(PreviousPerformanceResultDto.serializer(), answer), headers = json)
                }
                path.endsWith("profile") -> respond(
                    """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                    headers = json,
                )
                else -> {
                    val exercises = listOf(
                        ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE),
                        ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, source = ExerciseSource.CATALOGUE),
                    )
                    respond(ApiJson.encodeToString(ListSerializer(ExerciseDto.serializer()), exercises), headers = json)
                }
            }
        },
    )
}

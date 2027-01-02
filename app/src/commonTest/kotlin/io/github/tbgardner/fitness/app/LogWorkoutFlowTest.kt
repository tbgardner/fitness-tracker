@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import io.github.tbgardner.fitness.app.resources.workout_error_no_sets
import io.github.tbgardner.fitness.app.resources.workout_error_not_saved
import io.github.tbgardner.fitness.app.resources.workout_error_weight
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The log-workout screen (SPEC-001/US-4), beyond the acceptance cases. Now is 2026-11-19 18:30 in UTC+2. */
class LogWorkoutFlowTest {
    private val now = Instant.parse("2026-11-19T16:30:00Z")

    @Test
    fun aPastWorkoutIsSentAsTypedAndTheCalendarIsShownAgain() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api, weight = "62,5")
        type("Date and time", "2025-01-15 07:05")

        press("Save workout")

        waitForCreated(api)
        val sent = api.created.single()
        assertEquals("2025-01-15T07:05:00+02:00", sent.performedAt.toString())
        assertEquals(listOf(SetDto(10, 62.5)), sent.exercises.single().sets)
    }

    @Test
    fun aFutureDateIsNotSent() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api)
        type("Date and time", "2026-11-19 18:31")

        press("Save workout")

        waitForNode(hasText(getString(Res.string.workout_error_future_date)))
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun aPastDaySelectedOnTheCalendarDatesTheWorkoutAtTheTimeOfNow() = savedFromTheCalendar("2026-11-12T18:30:00+02:00") {
        selectDay("2026-11-12")
    }

    @Test
    fun aFutureDaySelectedOnTheCalendarLeavesTheWorkoutDatedNow() = savedFromTheCalendar("2026-11-19T18:30:00+02:00") {
        selectDay("2026-11-20")
    }

    @Test
    fun aDaySelectedInAMonthNoLongerShownLeavesTheWorkoutDatedNow() = savedFromTheCalendar("2026-11-19T18:30:00+02:00") {
        selectDay("2026-11-12")
        // The arrow has no drawn words, only the label for screen readers (CP-005/US-8.AC-1).
        onNode(hasContentDescription("Previous month") and hasClickAction()).performClick()
        waitForIdle()
        waitForNode(dayCell("2026-10-01"))
    }

    /** Saves a workout started from the calendar after [select] and checks the date and time it is sent with. */
    private fun savedFromTheCalendar(performedAt: String, select: suspend ComposeUiTest.() -> Unit) = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api, onCalendar = select)

        press("Save workout")

        waitForCreated(api)
        assertEquals(performedAt, api.created.single().performedAt.toString())
    }

    @Test
    fun aTextThatIsNoDateIsNotSent() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api)
        type("Date and time", "2026-02-30 10:00")

        press("Save workout")

        waitForNode(hasText(getString(Res.string.auth_error_unexpected)))
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun aWeightWithThreeDecimalsShowsItsErrorAndIsNotSent() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api, weight = "60.125")

        waitForNode(hasText(getString(Res.string.workout_error_weight)))
        press("Save workout")

        assertEquals(emptyList(), api.created)
    }

    @Test
    fun theMessageForAMissingSetNamesTheExercise() = runComposeUiTest {
        openWithExercise(WorkoutApi())

        press("Save workout")

        waitForNode(hasText(getString(Res.string.workout_error_no_sets, "Bench Press")))
    }

    @Test
    fun theNextSetAppearsWhenTheLastSetIsLeftAndTheFocusAndPlaceStay() = runComposeUiTest {
        openWithOneSet(WorkoutApi())
        val reps = field("Bench Press set 1 reps")
        val weight = field("Bench Press set 1 weight (kg)")
        onNode(weight).performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        val before = onNode(weight).getBoundsInRoot()
        onAllNodes(field("Bench Press set 2 reps")).assertCountEquals(0)

        // The user leaves the weight field: the focus goes to the reps field of the same set.
        onNode(reps).performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()

        onNode(field("Bench Press set 2 reps")).assertExists()
        onNode(reps).assertIsFocused()
        assertEquals(before, onNode(weight).getBoundsInRoot(), "the set did not move when set 2 appeared")
    }

    @Test
    fun anEmptySetIsLeftOutWhenSavingWithoutAnError() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api)
        press("Add set to Bench Press")
        press("Save workout")

        waitForCreated(api)
        assertEquals(listOf(SetDto(10, 60.0, finishedAt = now)), api.created.single().exercises.single().sets)
    }

    @Test
    fun aSetWhoseFieldStillHasTheCursorIsSavedWithItsSetTime() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api)
        onNode(field("Bench Press set 1 weight (kg)")).performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()

        press("Save workout")

        waitForCreated(api)
        assertEquals(listOf(SetDto(10, 60.0, finishedAt = now)), api.created.single().exercises.single().sets)
    }

    @Test
    fun theServersFutureDateRefusalLeavesTheWorkoutNotSavedAndOpensWithTheDateMessage() = refused(
        HttpStatusCode.UnprocessableEntity,
        """{"code":"FUTURE_DATE","message":"x"}""",
        Res.string.workout_error_future_date,
    )

    @Test
    fun anyOtherRefusalLeavesTheWorkoutNotSavedAndOpensWithTheNotSavedMessage() =
        refused(HttpStatusCode.InternalServerError, "{}", Res.string.workout_error_not_saved)

    private fun refused(status: HttpStatusCode, body: String, message: org.jetbrains.compose.resources.StringResource) = runComposeUiTest {
        openWithOneSet(WorkoutApi(refusal = status to body))

        press("Save workout")

        // The calendar says "Not saved" at once; "Open workout" shows what was entered with the message (CP-005/US-3.AC-3).
        waitForNode(hasText("Open workout") and hasClickAction())
        press("Open workout")
        waitForNode(hasText(getString(message)))
        onNode(hasSetTextAction() and (hasText("Bench Press set 1 reps") or hasContentDescription("Bench Press set 1 reps"))).assertExists()
        onNode((hasText("Save workout") or hasContentDescription("Save workout")) and hasClickAction()).assertExists()
    }

    private suspend fun ComposeUiTest.openWithExercise(api: WorkoutApi, onCalendar: suspend ComposeUiTest.() -> Unit = {}) {
        val clock =
            object : Clock {
                override fun now() = this@LogWorkoutFlowTest.now
            }
        setContent { App(SignedInClient, api.client, clock, TimeZone.of("UTC+2"), draftStore = InMemoryDraftStore()) }
        onCalendar()
        pressInView("Log workout")
        press("Add exercise")
        waitForNode(hasText("Bench Press") and hasClickAction())
        press("Bench Press")
    }

    private suspend fun ComposeUiTest.openWithOneSet(
        api: WorkoutApi,
        weight: String = "60",
        onCalendar: suspend ComposeUiTest.() -> Unit = {},
    ) {
        openWithExercise(api, onCalendar)
        press("Add set to Bench Press")
        type("Bench Press set 1 reps", "10")
        type("Bench Press set 1 weight (kg)", weight)
    }

    @Test
    fun aTouchOnAnEmptySpotOfASetThatIsNotSwipedRemovesNothing() = runComposeUiTest {
        val api = WorkoutApi()
        openWithOneSet(api)
        val weight = onNode(field("Bench Press set 1 weight (kg)")).getBoundsInRoot()
        // Set 1 has no link icon: the place right of its weight field is empty, and the bin lies behind it (ARCH-010 D-6).
        onRoot().performTouchInput { click(Offset((weight.right + 24.dp).toPx(), (weight.top + weight.bottom).toPx() / 2)) }
        waitForIdle()

        onAllNodes(field("Bench Press set 1 reps")).assertCountEquals(1)
    }

    private fun field(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

    private fun dayCell(isoDate: String) = hasContentDescription("Calendar day $isoDate", substring = true) and hasClickAction()

    private suspend fun ComposeUiTest.selectDay(isoDate: String) {
        waitForNode(dayCell(isoDate))
        onNode(dayCell(isoDate)).performSemanticsAction(SemanticsActions.OnClick) { it() }
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        val node = onNode((hasText(text) or hasContentDescription(text)) and hasClickAction())
        // "Save workout" is in the bottom bar, outside the scrolling area: nothing to scroll there.
        var parent = node.fetchSemanticsNode().parent
        var scrolls = false
        while (parent != null) {
            if (SemanticsActions.ScrollBy in parent.config) scrolls = true
            parent = parent.parent
        }
        (if (scrolls) node.performScrollTo() else node).performClick()
        waitForIdle()
    }

    /** A button that stays in view outside the scrolling area ("Log workout" on Calendar, UXD-002 §3): nothing to scroll to. */
    private fun ComposeUiTest.pressInView(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.type(label: String, value: String) {
        onNode(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).performTextReplacement(value)
        waitForIdle()
    }

    /** The calendar is shown at once and the keeper sends the save behind it (ARCH-005 D-6): wait until the API has it. */
    private suspend fun ComposeUiTest.waitForCreated(api: WorkoutApi) {
        repeat(500) {
            waitForIdle()
            if (api.created.isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
    }

    /** As in LoginAndProfileTest: on the web the mock API needs the test to yield. */
    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

/** listExercises answers one exercise; createWorkout stores what it gets, unless [refusal] answers instead. */
private class WorkoutApi(refusal: Pair<HttpStatusCode, String>? = null) {
    val created = mutableListOf<WorkoutInputDto>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            when {
                request.method != HttpMethod.Post -> {
                    val bench = ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE)
                    respond(ApiJson.encodeToString(ListSerializer(ExerciseDto.serializer()), listOf(bench)), headers = json)
                }
                refusal != null -> respond(refusal.second, refusal.first, json)
                else -> {
                    // A new workout is sent with its own id (ARCH-005 D-1).
                    val input = ApiJson.decodeFromString(CreateWorkoutInputDto.serializer(), request.body.toByteArray().decodeToString())
                        .let { WorkoutInputDto(it.performedAt, it.exercises) }
                    created += input
                    val now = Instant.parse("2026-11-19T16:30:00Z")
                    val saved = WorkoutDto("w-1", input.performedAt, input.performedAt.localDate, emptyList(), now, now)
                    respond(ApiJson.encodeToString(WorkoutDto.serializer(), saved), HttpStatusCode.Created, json)
                }
            }
        },
    )
}

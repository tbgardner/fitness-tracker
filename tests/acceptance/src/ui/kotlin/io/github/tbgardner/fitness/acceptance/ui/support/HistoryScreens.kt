@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import org.jetbrains.compose.resources.getString
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui tests of the calendar, the PR dashboard, editing and deleting (SPEC-001/US-8 to US-11) find things.
 *
 * The words DES-001 §3.2 gives are used as they are: the screen names "Calendar", "PRs", the "Calendar day <yyyy-MM-dd>" cell,
 * the "<Muscle group> dot", and the log-workout controls (WorkoutTexts), which the edit screen shares. The Spec gives "Delete
 * workout" and "Cancel". Everything else below is a PROPOSAL (PLAN-001/TASK-23 Q-TASK-23-1), kept in this one object so that one
 * answer settles every test; the e2e levels have their own copies of the same words.
 */
object HistoryTexts {
    const val CALENDAR = "Calendar" // DES-001 §3.2
    const val PRS = "PRs" // DES-001 §3.2
    const val DELETE_WORKOUT = "Delete workout" // SPEC-001/US-11.AC-2
    const val CANCEL = "Cancel" // SPEC-001/US-11.AC-2: the dialog's cancel button
    const val FUTURE_DATE = "Workouts can't be dated in the future" // SPEC-001/US-4.AC-9

    // Proposals (Q-TASK-23-1)
    const val PREVIOUS_MONTH = "Previous month"
    const val NEXT_MONTH = "Next month"
    const val LEGEND = "Legend" // a node with this label holds one entry per muscle group, whose text is the group's name

    /** The month shown, "<Month name> <year>", for example "March 2027". */
    fun monthTitle(monthName: String, year: Int) = "$monthName $year"

    /** The weekday headers, in the order of the week, Monday first. */
    val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** The offer, shown when saving is blocked because the last exercise was removed, to delete the workout instead (US-10.AC-3). */
    const val DELETE_INSTEAD = "Delete workout instead"

    /** The control that removes an exercise from the workout being edited. */
    fun removeExercise(exercise: String) = "Remove $exercise"

    /** The date in the confirmation of "Delete workout": "<day> <month name> <year>", for example "3 March 2027". */
    fun deletionDate(day: Int, monthName: String, year: Int) = "$day $monthName $year"

    fun dayCell(isoDate: String) = "Calendar day $isoDate" // DES-001 §3.2

    /** The filter of the PR dashboard: the same "<Group> filter" label as the exercise picker's (ExerciseTexts.filter). */
    fun filter(group: MuscleGroup) = ExerciseTexts.filter(group)

    fun group(group: MuscleGroup) = ExerciseTexts.group(group)
}

/**
 * The API faked from the contract (TST-001 ui level) for history: listWorkouts, getWorkout, updateWorkout, deleteWorkout,
 * listPersonalRecords, listExercises and getPreviousPerformance. Every request is recorded.
 */
class FakeHistoryApi(
    val workouts: MutableList<WorkoutDto> = mutableListOf(),
    val records: MutableList<PersonalRecordDto> = mutableListOf(),
    /** With it, getPreviousPerformance answers from [workouts] as the API does: the latest earlier workout with the exercise. */
    val derivePrevious: Boolean = false,
) {
    val requests = mutableListOf<Pair<HttpMethod, String>>()

    /** While true getWorkout answers with a server error, so that the sets of a listed workout cannot be loaded (TST-005 TC-7.2.1). */
    var failWorkoutDetails: Boolean = false
    val updated = mutableListOf<Pair<String, WorkoutInputDto>>()

    /** The workouts the app asked the API to store (createWorkout). */
    val created = mutableListOf<WorkoutInputDto>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    val updateCalls: Int get() = requests.count { it.first == HttpMethod.Put }
    val deleteCalls: Int get() = requests.count { it.first == HttpMethod.Delete }

    fun client(): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // The test and the app share the browser's one thread, and the helpers never yield it: the fake answers on the calling
        // coroutine, so the answer is there when waitForIdle() returns (as in ExerciseScreens.kt).
        engine =
        MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    requests += request.method to path
                    val id = path.removePrefix("/workouts/").takeIf { path.startsWith("/workouts/") }
                    when {
                        path == "/exercises" -> respond(ApiJson.encodeToString(FakeExercises.all), headers = json)
                        path.endsWith("/previous-performance") ->
                            respond(
                                ApiJson.encodeToString(
                                    PreviousPerformanceResultDto.serializer(),
                                    PreviousPerformanceResultDto(previousFor(request)),
                                ),
                                headers = json,
                            )
                        path == "/workouts" && request.method == HttpMethod.Post -> {
                            // The app sends the workout's own id with a new workout (ARCH-005 D-1); the fake stores the content as before.
                            val input = ApiJson.decodeFromString<CreateWorkoutInputDto>(request.body.toByteArray().decodeToString())
                                .let { WorkoutInputDto(it.performedAt, it.exercises) }
                            created += input
                            respond(ApiJson.encodeToString(createdWorkout(input)), HttpStatusCode.Created, json)
                        }
                        path == "/workouts" && request.method == HttpMethod.Get -> {
                            val from = LocalDate.parse(request.url.parameters["from"]!!)
                            val to = LocalDate.parse(request.url.parameters["to"]!!)
                            val inRange = workouts.filter { it.localDate in from..to }.sortedBy { it.performedAt.instant }
                            respond(
                                ApiJson.encodeToString(ListSerializer(WorkoutSummaryDto.serializer()), inRange.map(::summary)),
                                headers = json,
                            )
                        }
                        path == "/personal-records" -> respond(
                            ApiJson.encodeToString(ListSerializer(PersonalRecordDto.serializer()), records),
                            headers = json,
                        )
                        id != null && request.method == HttpMethod.Get && failWorkoutDetails ->
                            respond(
                                """{"code":"INTERNAL_ERROR","message":"the workout cannot be read"}""",
                                HttpStatusCode.InternalServerError,
                                json,
                            )
                        id != null && request.method == HttpMethod.Get ->
                            workouts.firstOrNull { it.id == id }?.let { respond(ApiJson.encodeToString(it), headers = json) }
                                ?: respond("""{"code":"NOT_FOUND","message":"no such workout"}""", HttpStatusCode.NotFound, json)
                        id != null && request.method == HttpMethod.Put -> {
                            val input = ApiJson.decodeFromString<WorkoutInputDto>(request.body.toByteArray().decodeToString())
                            updated += id to input
                            respond(ApiJson.encodeToString(workouts.first { it.id == id }), headers = json)
                        }
                        id != null && request.method == HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                        else -> respond(otherAnswer(request.method, request.url.encodedPath), headers = json)
                    }
                }
            },
        ),
    )

    private fun previousFor(request: io.ktor.client.request.HttpRequestData): PreviousPerformanceDto? {
        if (!derivePrevious) return null
        val exerciseId = request.url.encodedPath.trimEnd('/').removeSuffix("/previous-performance").substringAfterLast('/')
        val before = PerformedAt.parse(request.url.parameters["before"]!!).instant
        val exclude = request.url.parameters["excludeWorkoutId"]
        val workout =
            workouts.filter { it.id != exclude && it.performedAt.instant < before && it.exercises.any { e -> e.exerciseId == exerciseId } }
                .maxByOrNull { it.performedAt.instant } ?: return null
        return PreviousPerformanceDto(workout.id, workout.performedAt, workout.exercises.first { it.exerciseId == exerciseId }.sets)
    }

    private fun createdWorkout(input: WorkoutInputDto) = WorkoutDto(
        id = "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e02",
        performedAt = input.performedAt,
        localDate = input.performedAt.localDate,
        exercises =
        input.exercises.map { entry ->
            val exercise = FakeExercises.all.first { it.id == entry.exerciseId }
            WorkoutExerciseDto(entry.exerciseId, entry.sets, exercise.name, exercise.mainMuscleGroup)
        },
        createdAt = input.performedAt.instant,
        updatedAt = input.performedAt.instant,
    )

    private fun summary(workout: WorkoutDto) = WorkoutSummaryDto(
        id = workout.id,
        performedAt = workout.performedAt,
        localDate = workout.localDate,
        mainMuscleGroups = workout.exercises.map { it.mainMuscleGroup }.distinct().sortedBy { it.ordinal },
        exerciseNames = workout.exercises.map { it.exerciseName },
    )
}

/** A saved workout of the fake API: [at] is ISO 8601 with offset, for example "2027-03-03T08:00:00+02:00". */
fun savedWorkout(id: String, at: String, vararg exercises: Triple<String, String, MuscleGroup>, sets: List<SetDto>): WorkoutDto {
    val performedAt = PerformedAt.parse(at)
    return WorkoutDto(
        id = id,
        performedAt = performedAt,
        localDate = performedAt.localDate,
        exercises = exercises.map { (exerciseId, name, group) ->
            WorkoutExerciseDto(
                exerciseId,
                sets,
                name,
                group,
                bodyweight =
                exerciseId == "weighted-pull-up",
            )
        },
        createdAt = performedAt.instant,
        updatedAt = performedAt.instant,
    )
}

fun personalRecord(name: String, group: MuscleGroup, reps: Int, weightKg: Double, workoutId: String, at: String) = PersonalRecordDto(
    exerciseId = name.lowercase().replace(' ', '-'),
    exerciseName = name,
    mainMuscleGroup = group,
    reps = reps,
    weightKg = weightKg,
    setScore = reps * weightKg,
    workoutId = workoutId,
    performedAt = PerformedAt.parse(at),
    setNumber = 1,
)

/**
 * Starts the app root with the faked clients and a fixed clock (the time zone is UTC+2), and logs in. [widthDp] is the width of the
 * window, for a case on a phone; null is the whole test root (1024 dp).
 */
suspend fun ComposeUiTest.startHistoryApp(api: FakeHistoryApi, now: Instant, widthDp: Int? = null): FakeCognitoClient {
    // The app's message resources load asynchronously, and waitUntil blocks the browser's event loop, so a message the test
    // waits for would never get its text: load the file once, here, where the test can suspend (the cases that check a
    // message by its text do the same with getString).
    getString(Res.string.workout_error_future_date)
    val cognito = FakeCognitoClient()
    val client = api.client()
    setAppContent(cognito, client, widthDp = widthDp, clock = FixedTime.clock(now), timeZone = FixedTime.UTC_PLUS_2)
    logInAs("user@example.com", "Lift2026")
    return cognito
}

private fun ComposeUiTest.waitUntilShown(matcher: SemanticsMatcher, what: String) {
    waitUntil("$what is shown", 5_000) { onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
}

private fun labelled(label: String) = hasContentDescription(label) or hasText(label)

/**
 * Waits for a control to press, in the merged tree, where it is then pressed: a button's click action and its text are on
 * separate nodes of the unmerged one (as startNewWorkout notes).
 */
private fun ComposeUiTest.waitUntilControlShown(matcher: SemanticsMatcher, what: String) {
    waitUntil("$what is shown", 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
}

/** Chooses a screen by its name: "Calendar", "PRs" (DES-001 §3.2). */
fun ComposeUiTest.openScreen(name: String) {
    // On a phone a workout has no navigation bar (CP-010/US-1.AC-1): the user goes back first, and the screen is chosen from there.
    val entry = hasText(name) and hasClickAction()
    val back = hasContentDescription("Back") and hasClickAction()
    if (onAllNodes(entry).fetchSemanticsNodes().isEmpty() && onAllNodes(back).fetchSemanticsNodes().isNotEmpty()) {
        onNode(back).performClick()
        waitForIdle()
    }
    waitUntilControlShown(hasText(name) and hasClickAction(), "the screen name \"$name\"")
    onNode(hasText(name) and hasClickAction()).performClick()
    waitForIdle()
    scanAccessibility()
}

/** Taps a day of the calendar by its cell's label. */
fun ComposeUiTest.openDay(isoDate: String) {
    val cell = dayCellMatcher(isoDate) and hasClickAction()
    waitUntilShown(cell, "the cell of $isoDate")
    onNode(cell).performClick()
    waitForIdle()
    scanAccessibility()
}

/** A row of the day's workout list: a button whose text holds [time] ("HH:mm") and the names of its exercises. */
fun ComposeUiTest.openWorkoutAt(time: String) {
    val row = hasText(time, substring = true) and hasClickAction()
    waitUntilControlShown(row, "the workout at $time")
    onNode(row).performClick()
    waitForIdle()
}

fun ComposeUiTest.shown(text: String): Boolean =
    onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true)
        .fetchSemanticsNodes().isNotEmpty()

fun ComposeUiTest.assertShownText(text: String) = assertTrue(shown(text), "\"$text\" is shown")

fun ComposeUiTest.assertNotShownText(text: String) = assertTrue(!shown(text), "\"$text\" is not shown")

/** The texts of the screen that are not buttons or fields: its messages and labels. */
fun ComposeUiTest.messageTexts(): Set<String> = onAllNodes(!hasClickAction() and !hasSetTextAction(), useUnmergedTree = true)
    .fetchSemanticsNodes().flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }.toSet()

/** The texts that appeared on the screen after [action]: what it shows as a result of it (a message, an error). */
fun ComposeUiTest.newMessagesAfter(action: () -> Unit): Set<String> {
    val before = messageTexts()
    action()
    waitForIdle()
    return messageTexts() - before
}

/** Whether the entry field with [label] shows an error (the field's error state in the accessibility tree). */
fun ComposeUiTest.fieldShowsError(label: String): Boolean =
    onAllNodes(hasSetTextAction() and labelled(label)).fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.Error) != null }

/** Replaces what the field with [label] holds. */
fun ComposeUiTest.replaceValue(label: String, value: String) {
    onNode(hasSetTextAction() and labelled(label)).performTextClearance()
    onNode(hasSetTextAction() and labelled(label)).performTextInput(value)
    waitForIdle()
}

/** The vertical and horizontal position of the first node showing [text] exactly. */
private fun ComposeUiTest.positionOf(text: String): Pair<Float, Float> {
    val node = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    assertTrue(node != null, "\"$text\" is shown")
    return node.boundsInRoot.top to node.boundsInRoot.left
}

/** Asserts that [texts] are shown from top to bottom in that order. */
fun ComposeUiTest.assertOrderedTopToBottom(texts: List<String>) {
    val tops = texts.map { positionOf(it).first }
    assertEquals(tops.sorted(), tops, "$texts are listed in that order from top to bottom")
}

/** Asserts that [texts] are shown from left to right in that order. */
fun ComposeUiTest.assertOrderedLeftToRight(texts: List<String>) {
    val lefts = texts.map { positionOf(it).second }
    assertEquals(lefts.sorted(), lefts, "$texts are shown in that order from left to right")
}

fun ComposeUiTest.assertButtonShown(label: String) {
    waitUntilControlShown(labelled(label) and hasClickAction(), "the control \"$label\"")
}

/** Presses the control with this text or accessibility label. */
fun ComposeUiTest.pressControl(label: String) {
    waitUntilControlShown(labelled(label) and hasClickAction(), "the control \"$label\"")
    // A control below the window gets the click only after it is scrolled into view (as "Save workout" does).
    scrollToAndClick(labelled(label) and hasClickAction())
    scanAccessibility()
}

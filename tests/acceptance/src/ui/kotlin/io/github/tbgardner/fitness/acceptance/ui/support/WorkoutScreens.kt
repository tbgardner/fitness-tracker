@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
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
import kotlinx.serialization.encodeToString
import org.jetbrains.compose.resources.getString
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui tests of "Log a workout" (SPEC-001/US-4) find things on the log-workout screen.
 *
 * The Spec gives the two limit messages and the words "calendar" and "workout", and nothing else about this screen. Every other
 * label below is a proposal (PLAN-001/TASK-20 Q-TASK-20-1); they are all in this one object so that one answer settles every
 * test. Labels that name an exercise or a set are written as the accessibility label of the control, so that two entries on the
 * screen never share a label.
 */
object WorkoutTexts {
    const val LOG_WORKOUT = "Log workout"
    const val ADD_EXERCISE = "Add exercise"
    const val SEARCH_EXERCISES = "Search exercises"
    const val SAVE_WORKOUT = "Save workout"
    const val DATE_TIME = "Date and time"

    // Given by SPEC-001/US-4.AC-10 and AC-11, tested as written
    const val TOO_MANY_EXERCISES = "A workout can have at most 40 exercises"
    const val TOO_MANY_SETS = "An exercise can have at most 50 sets"

    fun addSet(exercise: String) = "Add set to $exercise"

    fun reps(exercise: String, set: Int) = "$exercise set $set reps"

    fun weight(exercise: String, set: Int) = "$exercise set $set weight (kg)"
}

/** The exercises of the faked API: three catalogue exercises (DES-001-catalogue.yaml) and 45 numbered ones for the limit cases. */
object FakeExercises {
    const val BENCH_PRESS = "Barbell Bench Press"
    const val BARBELL_ROW = "Barbell Row"
    const val BACK_SQUAT = "Back Squat"

    /** The catalogue's bodyweight exercise (ARCH-005 D-3: id weighted-pull-up, name Pull-Up, `bodyweight`). */
    const val PULL_UP = "Pull-Up"

    /** The user's own exercise of TC-4.6.1 (source CUSTOM; a custom exercise is never a bodyweight one). */
    const val BELT_SQUAT = "Belt Squat"

    fun numbered(n: Int) = "Exercise ${n.toString().padStart(2, '0')}"

    val all: List<ExerciseDto> =
        listOf(
            exercise("barbell-bench-press", BENCH_PRESS, MuscleGroup.CHEST),
            exercise("barbell-row", BARBELL_ROW, MuscleGroup.BACK),
            exercise("back-squat", BACK_SQUAT, MuscleGroup.LEGS),
            exercise("weighted-pull-up", PULL_UP, MuscleGroup.BACK, bodyweight = true),
            exercise("custom-belt-squat", BELT_SQUAT, MuscleGroup.LEGS, source = ExerciseSource.CUSTOM),
        ) + (1..45).map { exercise("exercise-${numbered(it).takeLast(2)}", numbered(it), MuscleGroup.CORE) }

    private fun exercise(
        id: String,
        name: String,
        main: MuscleGroup,
        bodyweight: Boolean = false,
        source: ExerciseSource = ExerciseSource.CATALOGUE,
    ) = ExerciseDto(id = id, name = name, mainMuscleGroup = main, secondaryMuscleGroup = null, source = source, bodyweight = bodyweight)
}

/**
 * The API faked from the contract (TST-001 ui level): listExercises answers [FakeExercises], createWorkout echoes the workout it
 * got (201, DES-001.openapi.yaml#/paths/~1workouts), and every other call answers an empty list. With [offline] set every call
 * fails as a call without a connection does. Every request is recorded.
 */
class FakeWorkoutApi {
    var offline = false
    val requests = mutableListOf<Pair<HttpMethod, String>>()
    val createdWorkouts = mutableListOf<WorkoutInputDto>()

    fun client(): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // The test and the app share the browser's one thread, and the helpers below never yield it: the fake answers on the
        // calling coroutine, so the answer is there when waitForIdle() returns (as in ExerciseScreens.kt).
        engine =
        MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    requests += request.method to request.url.encodedPath
                    if (offline) throw kotlinx.io.IOException("no connection")
                    val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    when {
                        request.method == HttpMethod.Get && request.url.encodedPath == "/exercises" ->
                            respond(ApiJson.encodeToString(FakeExercises.all), headers = json)
                        request.method == HttpMethod.Post && request.url.encodedPath == "/workouts" -> {
                            // The app sends the workout's own id with a new workout (ARCH-005 D-1); the fake keeps the content.
                            val input = ApiJson.decodeFromString<CreateWorkoutInputDto>(request.body.toByteArray().decodeToString())
                                .let { WorkoutInputDto(it.performedAt, it.exercises) }
                            createdWorkouts += input
                            respond(ApiJson.encodeToString(created(input)), HttpStatusCode.Created, json)
                        }
                        else -> respond(otherAnswer(request.method, request.url.encodedPath), headers = json)
                    }
                }
            },
        ),
    )

    private fun created(input: WorkoutInputDto) = WorkoutDto(
        id = "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e01",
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

    /** The number of workouts the app asked the API to store. */
    val createCalls: Int get() = requests.count { it.first == HttpMethod.Post && it.second == "/workouts" }
}

/**
 * Starts the app root with the faked clients and logs in, so that the signed-in app is shown ("a logged-in user"). A fixed
 * [clock] is handed to the app as its clock and time zone (App(clock, timeZone), FLC-003); without one the app has the system's.
 *
 * The app's string resources are read first. On the web they load asynchronously, on the one thread the test and the app share
 * and the helpers below never yield, so a message not read before would stay empty for the whole case.
 */
suspend fun ComposeUiTest.startLoggedInApp(api: FakeWorkoutApi, clock: FixedClock? = null): FakeCognitoClient {
    Res.allStringResources.values.forEach { getString(it) }
    val cognito = FakeCognitoClient()
    val client = api.client()
    if (clock == null) {
        setAppContent(cognito, client)
    } else {
        setAppContent(cognito, client, clock = FixedTime.clock(clock.now), timeZone = FixedTime.UTC_PLUS_2)
    }
    enter(AuthTexts.EMAIL, "user@example.com")
    enter(AuthTexts.PASSWORD, "Lift2026")
    click(AuthTexts.LOG_IN)
    return cognito
}

/** The clock of a case: the moment now. The time zone is UTC+2, the case's device time zone. */
class FixedClock(val now: Instant)

private fun ComposeUiTest.waitUntilShown(matcher: SemanticsMatcher, what: String) {
    waitUntil("$what is shown", 5_000) { onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
}

/**
 * Whether a node matching [matcher] is on the screen, scrolling a scrollable list to it when it is not composed yet: a long list
 * (40 entries, 50 sets) may compose only the visible rows (PLAN-001/REV-TASK-20-r2 F-12).
 */
fun ComposeUiTest.reachable(matcher: SemanticsMatcher): Boolean {
    fun composed() = onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    if (composed()) return true
    val lists = onAllNodes(hasScrollToNodeAction())
    if (lists.fetchSemanticsNodes().isEmpty()) return false
    return try {
        lists[0].performScrollToNode(matcher)
        waitForIdle()
        composed()
    } catch (_: AssertionError) {
        false // the list has no such row
    }
}

/** Scrolls to [matcher] when needed and fails with [what] when it is not there. */
private fun ComposeUiTest.reveal(matcher: SemanticsMatcher, what: String) {
    assertTrue(reachable(matcher), "$what is on the screen")
}

private fun labelled(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/**
 * On the signed-in screen: starts a new workout with the calendar's own "Log workout" button. An empty month has a second button with
 * that text, inside the group "Empty month" (DES-002 §3.2), which is not the one pressed here.
 */
fun ComposeUiTest.startNewWorkout() {
    // In the merged tree, as click() looks: a button's click action and its text are on separate nodes of the unmerged one.
    val button =
        hasText(WorkoutTexts.LOG_WORKOUT) and hasClickAction() and
            !hasAnyAncestor(hasContentDescription(NavigationTexts.EMPTY_MONTH)) and
            !hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL))
    waitUntil("the \"${WorkoutTexts.LOG_WORKOUT}\" button is shown", 5_000) { onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
    // A window wider than the test's root (1280 dp in a 1024 dp root) puts the button, at the bottom right (CP-005/US-8.AC-5), where a
    // mouse click can't start: its click action is invoked instead. In a window inside the root it is pressed as a user does.
    val centre = onNode(button).fetchSemanticsNode().boundsInRoot.center
    val root = onRoot().fetchSemanticsNode().size
    if (centre.x < root.width && centre.y < root.height) {
        onNode(button).performClick()
    } else {
        onNode(button).performSemanticsAction(SemanticsActions.OnClick) { it() }
    }
    waitForIdle()
    scanAccessibility()
}

/**
 * Adds [name]: presses "Add exercise", and, when the exercise picker opens, searches for the name and chooses it. A refused
 * addition (the limit message) never opens the picker, or leaves it open; the caller asserts on the result.
 */
fun ComposeUiTest.addExercise(name: String) {
    // A button with words today, an icon with a name after UXD-010 (ARCH-010 §3.2): found by either.
    val button = (hasText(WorkoutTexts.ADD_EXERCISE) or hasContentDescription(WorkoutTexts.ADD_EXERCISE)) and hasClickAction()
    reveal(button, "the \"${WorkoutTexts.ADD_EXERCISE}\" button")
    scrollToAndClick(button)
    if (onAllNodes(labelled(WorkoutTexts.SEARCH_EXERCISES)).fetchSemanticsNodes().isNotEmpty()) {
        onNode(labelled(WorkoutTexts.SEARCH_EXERCISES)).performTextClearance()
        onNode(labelled(WorkoutTexts.SEARCH_EXERCISES)).performTextInput(name)
        waitForIdle()
        onNode(hasText(name) and hasClickAction() and !hasSetTextAction()).performClick()
        waitForIdle()
    }
}

/** Presses the "Add set" button of [exercise]. */
fun ComposeUiTest.addSet(exercise: String) {
    reveal(addSetMatcher(exercise), "the \"${WorkoutTexts.addSet(exercise)}\" button")
    scrollToAndClick(addSetMatcher(exercise))
}

/**
 * A click is a touch at the node's place, which a node below the window never gets: the page is scrolled to it first, as a user
 * does.
 */
internal fun ComposeUiTest.scrollToAndClick(matcher: SemanticsMatcher) {
    // A node in a bar outside the scrolling area (the bottom bar, UXD-002 §3) has nothing to scroll in and is always in view.
    val node = onNode(matcher)
    var parent = node.fetchSemanticsNode().parent
    var scrolls = false
    while (parent != null) {
        if (SemanticsActions.ScrollBy in parent.config) scrolls = true
        parent = parent.parent
    }
    val target = if (scrolls) node.performScrollTo() else node
    // A window higher than the test root (an iPhone's 956 dp in a 768 dp root) has its lower part outside the root, where no touch can
    // start, and a scroller with nothing left to scroll counts a node there as in view. The button is pressed by its action then.
    // (With a popup shown there is a second root: the first is the app's.)
    val rootBottom = onAllNodes(isRoot())[0].fetchSemanticsNode().boundsInRoot.bottom
    val centre = target.fetchSemanticsNode().boundsInRoot.center.y
    if (centre >= rootBottom) target.performSemanticsAction(SemanticsActions.OnClick) else target.performClick()
    waitForIdle()
}

/** The "Add set" button of [exercise]: found by its text or its accessibility label (Q-TASK-20-1). */
private fun addSetMatcher(exercise: String) =
    (hasText(WorkoutTexts.addSet(exercise)) or hasContentDescription(WorkoutTexts.addSet(exercise))) and hasClickAction()

/** Enters reps and weight of set [n] of [exercise]. */
fun ComposeUiTest.enterSet(exercise: String, n: Int, reps: Int, weightKg: String) {
    onNode(labelled(WorkoutTexts.reps(exercise, n))).performTextInput(reps.toString())
    onNode(labelled(WorkoutTexts.weight(exercise, n))).performTextInput(weightKg)
    waitForIdle()
}

/** What the entry field with [label] holds. */
fun ComposeUiTest.valueOf(label: String): String =
    onNode(labelled(label)).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

fun ComposeUiTest.saveWorkout() {
    // The button with words today, the icon "Save workout" of the top bar after UXD-010 (ARCH-010 §3.2).
    scrollToAndClick((hasText(WorkoutTexts.SAVE_WORKOUT) or hasContentDescription(WorkoutTexts.SAVE_WORKOUT)) and hasClickAction())
}

/** A text of the screen that is not a button or a field: a message. The number of nodes whose text contains [part]. */
fun ComposeUiTest.messageCount(part: String): Int = onAllNodes(
    hasText(part, substring = true, ignoreCase = true) and !hasClickAction() and !hasSetTextAction(),
    useUnmergedTree = true,
).fetchSemanticsNodes().size

/** The text of a message is shown as written (the limit messages of SPEC-001/US-4.AC-10 and AC-11). */
fun ComposeUiTest.assertMessageShownAs(text: String) {
    waitUntilShown(hasText(text), "the message \"$text\"")
}

/** How many of [exercises] have an entry: each entry has its "Add set to <name>" button, found by scrolling when needed. */
fun ComposeUiTest.entryCount(exercises: List<String>): Int =
    exercises.count { reachable(addSetMatcher(it)) || reachable(closedCardMatcher(it)) }

fun ComposeUiTest.assertEntryCountOf(exercise: String, expected: Int) {
    val shown = onAllNodes(addSetMatcher(exercise)).fetchSemanticsNodes().size
    assertEquals(expected, shown, "the number of entries of $exercise")
}

fun ComposeUiTest.assertShown(text: String) {
    assertTrue(
        onAllNodes(hasText(text) or hasContentDescription(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        "\"$text\" is shown",
    )
}

fun ComposeUiTest.assertFieldShown(label: String, shown: Boolean = true) {
    assertEquals(
        shown,
        onAllNodes(labelled(label)).fetchSemanticsNodes().isNotEmpty(),
        "the field \"$label\" is ${if (shown) "" else "not "}shown",
    )
}

fun ComposeUiTest.assertOnWorkoutScreen() {
    assertTrue(
        onAllNodes(
            hasText(WorkoutTexts.SAVE_WORKOUT) or hasContentDescription(WorkoutTexts.SAVE_WORKOUT),
        ).fetchSemanticsNodes().isNotEmpty(),
        "the log-workout screen is still shown",
    )
}

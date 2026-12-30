@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString

/*
 * How the ui tests find things on the exercise-picker and exercise-details screens. The words DES-001 §3.2 gives ("Log workout",
 * "Add exercise", "Search exercises", "Add set to <exercise>", "<exercise> set <n> reps", "<exercise> set <n> weight (kg)") are
 * WorkoutTexts (WorkoutScreens.kt). What §3.2 does not give is a PROPOSAL (PLAN-001/TASK-21 Q-TASK-21-1), kept in this one object.
 * The e2e levels have their own copies (browser: ExerciseJourney.kt; Android and iOS: ExerciseE2eTest.kt); one answer to
 * Q-TASK-21-1 is applied to all four.
 */
object ExerciseTexts {
    // Proposal: the create-exercise form (US-7)
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME_FIELD = "Name"
    const val MAIN_GROUP_FIELD = "Main muscle group"
    const val SECONDARY_GROUP_FIELD = "Secondary muscle group"
    const val SAVE = "Save"

    // Proposal: the picker's filter: one control per muscle group, with the accessibility label "<Group> filter"
    fun filter(group: MuscleGroup) = "${group(group)} filter"

    // Proposal: the exercise details (US-6.AC-3): a button "Details of <name>" on each row, then "<label>: <group>" lines;
    // the secondary line is left out when no secondary group is set
    fun detailsOf(name: String) = "Details of $name"
    const val BACK = "Back"

    // Proposal: the previous-performance cell of a set row (US-5.AC-1, AC-2)
    fun previousOfSet(number: Int) = "Previous performance set $number"

    /** The display name of a muscle group (title case of the Spec's glossary word). */
    fun group(group: MuscleGroup) = group.name.lowercase().replaceFirstChar { it.uppercase() }
}

/** The fake API of the ui level (TST-001: answers from the contract): the catalogue, the user's custom exercises, one previous performance. */
class FakeApi(var previous: PreviousPerformanceDto? = null) {
    val custom = mutableListOf<ExerciseDto>()
    val requests = mutableListOf<String>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun exercises(): List<ExerciseDto> = CATALOGUE.map {
        ExerciseDto(it.id, it.name, it.main, it.secondary, ExerciseSource.CATALOGUE)
    } + custom

    val client: FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // The test and the app share the browser's one thread, and the helpers below never yield it: the fake answers on the
        // calling coroutine, so the answer is there when waitForIdle() returns. The default engine dispatcher would need a yield.
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    requests += "${request.method.value} $path"
                    when {
                        path.endsWith("/exercises") && request.method == HttpMethod.Get ->
                            respond(ApiJson.encodeToString(ListSerializer(ExerciseDto.serializer()), exercises()), HttpStatusCode.OK, json)

                        path.endsWith("/exercises") && request.method == HttpMethod.Post -> {
                            val input = ApiJson.decodeFromString(ExerciseInputDto.serializer(), (request.body as TextContent).text)
                            val created = ExerciseDto(
                                "custom-${custom.size + 1}",
                                input.name.trim(),
                                input.mainMuscleGroup,
                                input.secondaryMuscleGroup,
                                ExerciseSource.CUSTOM,
                            )
                            custom += created
                            respond(ApiJson.encodeToString(ExerciseDto.serializer(), created), HttpStatusCode.Created, json)
                        }

                        path.endsWith("/previous-performance") ->
                            respond(
                                ApiJson.encodeToString(PreviousPerformanceResultDto.serializer(), PreviousPerformanceResultDto(previous)),
                                HttpStatusCode.OK,
                                json,
                            )

                        else -> respond(otherAnswer(request.method, request.url.encodedPath), HttpStatusCode.OK, json)
                    }
                }
            },
        ),
    )
}

/** Logs in on the login screen with the faked Cognito client (its sign-in succeeds), which shows the signed-in screens. */
fun ComposeUiTest.logInAs(email: String, password: String) {
    enter(AuthTexts.EMAIL, email)
    enter(AuthTexts.PASSWORD, password)
    click(AuthTexts.LOG_IN)
}

/** From the signed-in screen to the exercise picker: "Log workout", then "Add exercise" (DES-001 §3.2). */
fun ComposeUiTest.openExercisePicker() {
    startNewWorkout()
    click(WorkoutTexts.ADD_EXERCISE)
}

private fun ComposeUiTest.searchField() = onNode(
    hasSetTextAction() and
        (
            hasText(WorkoutTexts.SEARCH_EXERCISES, ignoreCase = true) or
                hasContentDescription(WorkoutTexts.SEARCH_EXERCISES, ignoreCase = true)
            ),
)

/** Types [text] in the picker's search field, replacing what was there. */
fun ComposeUiTest.search(text: String) {
    searchField().performTextClearance()
    searchField().performTextInput(text)
    waitForIdle()
}

/** Selects the muscle group filter. */
fun ComposeUiTest.selectFilter(group: MuscleGroup) {
    // By its own label: a picker row that shows "Arms" as its main muscle group is not the filter
    onNode(hasContentDescription(ExerciseTexts.filter(group)) and hasClickAction()).performClick()
    waitForIdle()
}

/** The names of the catalogue and [extra] exercises that the picker lists now: a node whose text is exactly the name. */
fun ComposeUiTest.listedExercises(extra: List<String> = emptyList()): List<String> = (
    CATALOGUE.map {
        it.name
    } + extra
    ).filter { onAllNodes(hasText(it), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.sorted()

fun ComposeUiTest.openDetailsOf(name: String) {
    // Scrolled into view first: a card is taller than a row was, so the button can be below the window (harness fix, TASK-19).
    onNode(hasContentDescription(ExerciseTexts.detailsOf(name)) and hasClickAction()).performScrollTo().performClick()
    waitForIdle()
}

/** On the details: the group line "<label>: <group>" is shown (as text or accessibility label). */
fun ComposeUiTest.hasGroupLine(label: String, group: MuscleGroup): Boolean {
    val line = "$label: ${ExerciseTexts.group(group)}"
    return onAllNodes(hasText(line, ignoreCase = true) or hasContentDescription(line, ignoreCase = true), useUnmergedTree = true)
        .fetchSemanticsNodes().isNotEmpty()
}

fun ComposeUiTest.hasAnyGroupLine(label: String): Boolean = onAllNodes(
    hasText(label, substring = true, ignoreCase = true) or hasContentDescription(label, substring = true, ignoreCase = true),
    useUnmergedTree = true,
).fetchSemanticsNodes().isNotEmpty()

/** The text shown in the node with this accessibility label, or "" when it shows none. */
fun ComposeUiTest.textOfLabelled(label: String): String {
    val nodes = onAllNodes(hasContentDescription(label), useUnmergedTree = true)
    nodes.assertCountEquals(1)
    val config = nodes.fetchSemanticsNodes().single().config
    val key = androidx.compose.ui.semantics.SemanticsProperties.Text
    val texts: List<androidx.compose.ui.text.AnnotatedString> = if (key in config) config[key] else emptyList()
    return texts.map { annotated -> annotated.text }.joinToString(" ").trim()
}

/** Enters sets (weight in kg, reps) of [exercise]: "Add set to <exercise>" for each, then reps and weight of its row. */
fun ComposeUiTest.enterSets(exercise: String, sets: List<Pair<Int, Int>>) {
    sets.forEachIndexed { index, (weight, reps) ->
        addSet(exercise)
        enterSet(exercise, index + 1, reps, weight.toString())
    }
}

/** Starts the app root with the faked Cognito client and the fake API, and logs in (the faked sign-in succeeds). */
fun ComposeUiTest.startLoggedIn(api: FakeApi, email: String = "user@example.com", password: String = "Lift2026"): FakeCognitoClient {
    val cognito = FakeCognitoClient()
    setAppContent(cognito, api.client)
    logInAs(email, password)
    return cognito
}

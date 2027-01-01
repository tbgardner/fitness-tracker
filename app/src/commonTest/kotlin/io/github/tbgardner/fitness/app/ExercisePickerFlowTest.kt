package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.exercise_error_duplicate_name
import io.github.tbgardner.fitness.app.resources.exercise_error_main_group_missing
import io.github.tbgardner.fitness.app.resources.exercise_error_name_missing
import io.github.tbgardner.fitness.app.resources.exercise_error_secondary_same_as_main
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** The exercise picker and the create-exercise form (SPEC-001/US-6, US-7), beyond the acceptance cases. */
@OptIn(ExperimentalTestApi::class)
class ExercisePickerFlowTest {
    @Test
    fun aCreatedExerciseIsListedAtOnceUnderTheNameTheApiSaved() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        enterName("  Landmine Press\t")
        choose("Main muscle group", "Shoulders")
        choose("Secondary muscle group", "Chest")
        press("Save")

        waitForPicker()
        onNode(hasText("Landmine Press")).assertExists()
        assertEquals(listOf(ExerciseInputDto("Landmine Press", MuscleGroup.SHOULDERS, MuscleGroup.CHEST)), api.created)
        assertEquals(1, api.lists, "the created exercise is added to the list, which is not read again")
    }

    @Test
    fun aSecondaryGroupCanBeLeftOutAgain() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        enterName("Sled Push")
        choose("Main muscle group", "Legs")
        choose("Secondary muscle group", "Core")
        choose("Secondary muscle group", "None")
        press("Save")

        waitForPicker()
        assertEquals(listOf(ExerciseInputDto("Sled Push", MuscleGroup.LEGS)), api.created)
    }

    @Test
    fun anEmptyFormIsNotSentAndSaysWhatIsMissing() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        press("Save")

        waitForMessage(Res.string.exercise_error_name_missing)
        waitForMessage(Res.string.exercise_error_main_group_missing)
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun aNameOfWhitespaceIsNotSent() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        enterName(" \t 　")
        choose("Main muscle group", "Legs")
        press("Save")

        waitForMessage(Res.string.exercise_error_name_missing)
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun theSameMainAndSecondaryGroupIsNotSent() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        enterName("Sled Push")
        choose("Main muscle group", "Legs")
        choose("Secondary muscle group", "Legs")
        press("Save")

        waitForMessage(Res.string.exercise_error_secondary_same_as_main)
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun aListedNameIsNotSent() = runComposeUiTest {
        val api = ExerciseApi()
        openForm(api)

        enterName(" bench press ")
        choose("Main muscle group", "Chest")
        press("Save")

        waitForMessage(Res.string.exercise_error_duplicate_name)
        assertEquals(emptyList(), api.created)
    }

    @Test
    fun aNameTheApiAlreadyHasKeepsTheFormOpen() = refused(
        Res.string.exercise_error_duplicate_name,
        HttpStatusCode.Conflict,
        """{"code":"DUPLICATE_NAME","message":"taken"}""",
    )

    @Test
    fun anotherRefusalKeepsTheFormOpen() = refused(
        Res.string.auth_error_unexpected,
        HttpStatusCode.UnprocessableEntity,
        """{"code":"VALIDATION_ERROR","message":"too long","field":"name"}""",
    )

    @Test
    fun anExerciseThatCannotBeSentKeepsTheFormOpen() = runComposeUiTest {
        openForm(ExerciseApi(createFails = { throw IllegalStateException("unreachable") }))

        enterName("Sled Push")
        choose("Main muscle group", "Legs")
        press("Save")

        waitForMessage(Res.string.auth_error_network)
        onNode(hasSetTextAction() and hasText("Name")).assertExists()
        onNode(hasContentDescription("Save") and hasClickAction()).assertExists()
    }

    @Test
    fun aListThatCannotBeReadIsSaid() = runComposeUiTest {
        openPicker(ExerciseApi(listStatus = HttpStatusCode.InternalServerError))

        waitForMessage(Res.string.auth_error_unexpected)
    }

    @Test
    fun aFilterPressedAgainIsOffAndBackLeavesThePicker() = runComposeUiTest {
        openPicker(ExerciseApi())
        waitForNode(hasText("Bench Press"))
        val arms = hasContentDescription("Arms filter")

        onNode(arms).performClick()
        onNode(arms).assertIsSelected()
        onNode(hasText("Bench Press")).assertDoesNotExist()
        onNode(arms).performClick()
        onNode(arms).assertIsNotSelected()
        onNode(hasText("Bench Press")).assertExists()

        // The icon named exactly "Back", not the muscle group's chip, whose text is also "Back".
        onNode(hasContentDescription("Back") and hasClickAction()).performClick()
        waitForIdle()

        onNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction()).assertExists()
    }

    @Test
    fun aChosenExerciseClosesThePickerAndIsNamedOnTheWorkout() = runComposeUiTest {
        openPicker(ExerciseApi())
        waitForNode(hasText("Bench Press"))

        onNode(hasText("Bench Press") and hasClickAction()).performClick()
        waitForIdle()

        onNode(hasSetTextAction() and hasText("Search exercises")).assertDoesNotExist()
        onNode(hasText("Bench Press")).assertExists()
    }

    private fun refused(message: StringResource, status: HttpStatusCode, body: String) = runComposeUiTest {
        openForm(ExerciseApi(createFails = { status to body }))

        enterName("Sled Push")
        choose("Main muscle group", "Legs")
        press("Save")

        waitForMessage(message)
        onNode(hasSetTextAction() and hasText("Name")).assertExists()
    }

    private fun ComposeUiTest.openPicker(api: ExerciseApi) {
        setContent { App(cognitoClient = SignedInClient, apiClient = api.client, draftStore = InMemoryDraftStore()) }
        press("Log workout")
        press("Add exercise")
    }

    private suspend fun ComposeUiTest.openForm(api: ExerciseApi) {
        openPicker(api)
        waitForNode(hasText("Bench Press"))
        press("Create exercise")
    }

    private fun ComposeUiTest.press(text: String) {
        // An icon of the top bar has its name as the accessibility label, a button its text.
        onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.enterName(name: String) {
        onNode(hasSetTextAction() and hasText("Name")).performTextReplacement(name)
    }

    /** Opens the list of the field [label] and picks [option], the last node with that text. */
    private fun ComposeUiTest.choose(label: String, option: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
        onAllNodes(hasText(option) and hasClickAction()).onLast().performClick()
        waitForIdle()
    }

    private suspend fun ComposeUiTest.waitForPicker() = waitForNode(hasSetTextAction() and hasText("Search exercises"))

    private suspend fun ComposeUiTest.waitForMessage(message: StringResource) = waitForNode(hasText(getString(message)))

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

/** listExercises answers one catalogue exercise; createExercise saves what it gets, unless [createFails] answers instead. */
private class ExerciseApi(listStatus: HttpStatusCode = HttpStatusCode.OK, createFails: (() -> Pair<HttpStatusCode, String>)? = null) {
    val created = mutableListOf<ExerciseInputDto>()
    var lists = 0

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                val refusal = createFails?.invoke()
                if (refusal != null) {
                    respond(refusal.second, refusal.first, json)
                } else {
                    val input = ApiJson.decodeFromString(ExerciseInputDto.serializer(), request.body.toByteArray().decodeToString())
                    created += input
                    val saved =
                        ExerciseDto("c-1", input.name, input.mainMuscleGroup, input.secondaryMuscleGroup, ExerciseSource.CUSTOM)
                    respond(ApiJson.encodeToString(ExerciseDto.serializer(), saved), HttpStatusCode.Created, json)
                }
            } else if (request.url.encodedPath.trimEnd('/') != "/exercises") {
                // Only listExercises is a read of the exercise list: not the rest keeper's read of the account's rest settings
                // (ARCH-006 D-5), nor the calendar's of the month's workouts, which on iOS is sent before the calendar is left (FLC-123).
                respond("{}", HttpStatusCode.NotFound, json)
            } else {
                lists++
                val bench = ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE)
                respond(ApiJson.encodeToString(ListSerializer(ExerciseDto.serializer()), listOf(bench)), listStatus, json)
            }
        },
    )
}

internal object SignedInClient : CognitoClient {
    override val session = MutableStateFlow<SessionState>(SessionState.SignedIn("user-1", "user@example.com"))

    override suspend fun signUp(email: String, password: String, privacyNoticeVersion: String) = error("not used")

    override suspend fun confirmSignUpAndSignIn(email: String, code: String, password: String) = error("not used")

    override suspend fun confirmSignUp(email: String, code: String) = error("not used")

    override suspend fun resendCode(email: String) = error("not used")

    override suspend fun signIn(email: String, password: String) = error("not used")

    override suspend fun signOut() = AuthResult.Success(AuthSuccess.SignedOut)

    override suspend fun startPasswordReset(email: String) = error("not used")

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String) = error("not used")

    override suspend fun accessToken() = error("not used")
}

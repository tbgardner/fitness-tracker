package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The keyboard leaves room for the field with the cursor on every screen with a field (CP-010/US-1.AC-3, ARCH-010 D-2,
 * PLAN-010/TASK-19): the app alone keeps the keyboard's height free, with the height it is given, and the field is scrolled into view.
 * The window is 360 × 640 dp and the keyboard 300 dp, so that a form is longer than what is left.
 */
@OptIn(ExperimentalTestApi::class)
class KeyboardRoomTest {
    private val keyboard = 300.dp

    /** The keyboard comes up when the screen is there, as the user taps a field. */
    private var shownKeyboard by mutableStateOf(0.dp)

    private fun ComposeUiTest.show(client: CognitoClient, api: FitnessApiClient = emptyApi()) {
        setContent {
            Box(Modifier.requiredSize(360.dp, 640.dp).testTag(WINDOW)) {
                App(cognitoClient = client, apiClient = api, draftStore = InMemoryDraftStore(), keyboardHeight = { shownKeyboard })
            }
        }
    }

    @Test
    fun theFieldsOfLogInAreVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(FakeCognitoClient())
        assertEveryFieldAboveTheKeyboard("Log in")
    }

    @Test
    fun theFieldsOfSignUpAreVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(FakeCognitoClient())
        press("Sign up")
        assertEveryFieldAboveTheKeyboard("Sign up")
    }

    @Test
    fun theFieldOfForgotPasswordIsVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(FakeCognitoClient())
        press("Forgot password")
        assertEveryFieldAboveTheKeyboard("Forgot password")
    }

    @Test
    fun theFieldsOfTheResetCodeAreVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(FakeCognitoClient())
        press("Forgot password")
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("user@example.com ")
        waitForNode(hasText("Send reset code") and hasClickAction())
        press("Send reset code")
        waitForNode(hasSetTextAction() and hasText("Code"))
        assertEveryFieldAboveTheKeyboard("the reset code")
    }

    @Test
    fun theCodeAfterSignUpIsVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(FakeCognitoClient())
        press("Sign up")
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("new.user@example.com ")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        waitForNode(hasText("privacy notice", substring = true))
        onNode(hasText("privacy notice", substring = true)).performClick()
        press("Sign up")
        waitForNode(hasText("Send a new code") and hasClickAction())
        assertEveryFieldAboveTheKeyboard("the code")
    }

    @Test
    fun theNameOfCreateExerciseIsVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(SignedInClient)
        press("Log workout")
        press("Add exercise")
        waitForNode(hasText("Bench Press"))
        press("Create exercise")
        waitForNode(hasSetTextAction() and hasText("Name"))
        assertEveryFieldAboveTheKeyboard("Create exercise")
    }

    @Test
    fun theFieldOfDeleteAccountIsVisibleWithTheKeyboardOpen() = runComposeUiTest {
        show(SignedInClient)
        press("Profile")
        waitForNode(hasText("Delete account") and hasClickAction())
        press("Delete account")
        waitForNode(hasSetTextAction())
        assertEveryFieldAboveTheKeyboard("Delete account")
    }

    /** Puts the cursor in each field of the screen, one after the other: it lies inside the window and above the keyboard. */
    private fun ComposeUiTest.assertEveryFieldAboveTheKeyboard(screen: String) {
        shownKeyboard = keyboard
        waitForIdle()
        val window = onNodeWithTag(WINDOW).getBoundsInRoot()
        val fields = onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size
        assertTrue(fields > 0, "$screen has a field")
        repeat(fields) { index ->
            val field = onAllNodes(hasSetTextAction())[index]
            field.performSemanticsAction(SemanticsActions.RequestFocus)
            waitForIdle()
            val box = onAllNodes(hasSetTextAction())[index].getBoundsInRoot()
            val limit: Dp = window.bottom - keyboard
            assertTrue(
                box.top >= window.top && box.bottom <= limit,
                "$screen, field ${index + 1} at $box is between ${window.top} and $limit",
            )
        }
    }

    private fun ComposeUiTest.press(text: String) {
        onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).performClick()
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

    private companion object {
        const val WINDOW = "keyboard-room-window"

        /** Answers the exercise list with one exercise and the profile, and nothing else. */
        fun emptyApi() = FitnessApiClient(
            baseUrl = "https://api.example.com",
            tokenProvider = AccessTokenProvider { "fake-access-token" },
            engine = MockEngine { request ->
                val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                when (request.url.encodedPath.trimEnd('/')) {
                    "/exercises" ->
                        respond(
                            ApiJson.encodeToString(
                                ListSerializer(ExerciseDto.serializer()),
                                listOf(ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE)),
                            ),
                            HttpStatusCode.OK,
                            json,
                        )
                    "/profile" ->
                        respond(
                            """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1",""" +
                                """"privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                            HttpStatusCode.OK,
                            json,
                        )
                    else -> respond("{}", HttpStatusCode.NotFound, json)
                }
            },
        )
    }
}

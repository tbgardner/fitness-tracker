@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.App
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The texts of the screens that SPEC-001 gives, and the labels of the form fields and buttons that it does not give
 * (the field labels are those of PLAN-001/TASK-14 Q-TASK-14-1, AuthTexts; the verify button is PLAN-001/TASK-16 Q-TASK-16-1). Auth messages are never written here: tests compare
 * them with the value of their string resource (DES-001 §3.1 "Message resources").
 */
object ScreenText {
    // The labels of TASK-14's AuthTexts (Q-TASK-14-1, confirmed)
    const val LOG_IN = AuthTexts.LOG_IN
    const val VERIFY_YOUR_EMAIL = AuthTexts.VERIFY_YOUR_EMAIL
    const val EMAIL_FIELD = AuthTexts.EMAIL
    const val PASSWORD_FIELD = AuthTexts.PASSWORD
    const val CODE_FIELD = AuthTexts.CODE
    const val SIGN_UP_BUTTON = AuthTexts.SIGN_UP

    // Proposal (Q-TASK-16-1)
    const val VERIFY_BUTTON = "Verify"
}

/**
 * Starts the app root with a faked Cognito client. Calling [start] again replaces the app by a new one with another client, as
 * the table rows of a case need (the old composition and its in-memory state are dropped).
 */
/** The API client answering from a mock engine, as TASK-14's startApp does (TST-001 ui level: the API is faked). */
private fun fakeApiClient(): FitnessApiClient = FitnessApiClient(
    baseUrl = "https://api.example.com",
    tokenProvider = AccessTokenProvider { "fake-access-token" },
    engine = MockEngine { request ->
        respond(
            otherAnswer(request.method, request.url.encodedPath),
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
        )
    },
)

class AppHost(private val test: ComposeUiTest) {
    private var client by mutableStateOf<ScriptedCognitoClient?>(null)
    private var composed = false

    fun start(fake: ScriptedCognitoClient) {
        client = fake
        if (!composed) {
            composed = true
            test.setContent {
                client?.let { current -> key(current) { App(cognitoClient = current, apiClient = remember { fakeApiClient() }) } }
            }
        }
        test.waitForIdle()
    }
}

fun ComposeUiTest.type(label: String, value: String) {
    field(label).performTextClearance()
    field(label).performTextInput(value)
}

fun ComposeUiTest.press(text: String) {
    onNode(hasText(text) and hasClickAction()).performClick()
    waitForIdle()
    scanAccessibility()
}

/** On the login screen: chooses "Verify your email" (SPEC-001/US-1.AC-7). */
fun ComposeUiTest.chooseVerifyYourEmail() {
    onNodeWithText(ScreenText.VERIFY_YOUR_EMAIL).performClick()
    waitForIdle()
}

/** On the "Verify your email" form: enters the email and the code and submits. */
fun ComposeUiTest.enterEmailAndCode(email: String, code: String) {
    type(ScreenText.EMAIL_FIELD, email)
    type(ScreenText.CODE_FIELD, code)
    press(ScreenText.VERIFY_BUTTON)
}

/** On the code entry shown after sign-up: enters the code and submits. */
fun ComposeUiTest.enterCode(code: String) {
    type(ScreenText.CODE_FIELD, code)
    press(ScreenText.VERIFY_BUTTON)
}

/** Signs up on the sign-up form, which leads to the code entry shown after sign-up (SPEC-001/US-1.AC-1, AC-3). */
fun ComposeUiTest.signUpAndOpenCodeEntry(email: String, password: String) {
    // Open the sign-up form from the login screen, fill it (TASK-14's fillSignUp), and submit it
    fillSignUp(email, password, acceptPrivacyNotice = true)
    press(ScreenText.SIGN_UP_BUTTON)
    waitUntilExists(hasSetTextAction() and hasText(ScreenText.CODE_FIELD))
}

/** The text and the accessibility label of the message with the string resource whose value is [value] are shown. */
fun ComposeUiTest.waitForMessage(value: String) {
    waitUntilExists(hasText(value))
    waitUntilExists(hasContentDescription(value))
}

private fun ComposeUiTest.waitUntilExists(matcher: SemanticsMatcher) {
    // Fails with the timeout's message when the node never appears: the screen does not show it.
    waitUntil("a node matching $matcher is shown", 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
}

fun ComposeUiTest.assertNoMessage(value: String) {
    assertTrue(onAllNodes(hasText(value)).fetchSemanticsNodes().isEmpty(), "the message is not shown yet")
}

fun ComposeUiTest.assertFormOpen(vararg labels: String) {
    labels.forEach { onNode(hasSetTextAction() and hasText(it)).assertExists() }
}

/** "The user is not logged in": the session state is signed out and the screen never asked for a sign-in. */
fun assertNotLoggedIn(fake: ScriptedCognitoClient) {
    assertEquals(SessionState.SignedOut, fake.session.value, "the session is signed out")
    assertFalse(fake.called("signIn"), "no sign-in was made")
}

fun ComposeUiTest.assertOffersSendNewCode(sendNewCode: String) {
    assertTrue(onAllNodesWithText(sendNewCode).fetchSemanticsNodes().isNotEmpty(), "the offer to send a new code is shown")
}

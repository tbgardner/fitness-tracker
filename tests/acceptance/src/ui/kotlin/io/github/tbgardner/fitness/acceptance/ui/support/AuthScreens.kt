package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.assertTrue

/*
 * How the ui tests find things on the auth screens.
 *
 * The Spec gives these texts, tested as written: "Sign up" (US-1), "Log in", "Forgot password", "Verify your email". An auth
 * message is found by its string-resource key (DES-001 §3.1 "Message resources"): the shown text and the accessibility label
 * equal the resource's value, whatever its wording (TST-001 Q-4).
 *
 * Neither the Spec nor the Design names the field labels, the privacy-notice checkbox or the password-reset buttons. The labels
 * below are the plain words of the glossary and the Spec; they are all in this one object, so that one open question
 * (PLAN-001/TASK-14 Q-TASK-14-1) settles every test.
 */
object AuthTexts {
    const val SIGN_UP = "Sign up"
    const val LOG_IN = "Log in"
    const val FORGOT_PASSWORD = "Forgot password"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val LOG_OUT = "Log out"

    // Q-TASK-14-1 (answered, tech lead: confirmed): not given by the Spec or the Design; the implementing screens use these words.
    const val EMAIL = "Email"
    const val PASSWORD = "Password"
    const val NEW_PASSWORD = "New password"
    const val CODE = "Code"
    const val PRIVACY_NOTICE = "privacy notice"
    const val SEND_RESET_CODE = "Send reset code"
    const val CHANGE_PASSWORD = "Change password"
}

/** Starts the app root with the faked clients (PLAN-001/TASK-6): the API client answers from a mock engine. */
@OptIn(ExperimentalTestApi::class)
suspend fun ComposeUiTest.startApp(cognito: FakeCognitoClient): FitnessApiClient {
    loadAppMessages()
    val apiClient =
        FitnessApiClient(
            baseUrl = "https://api.example.com",
            tokenProvider = AccessTokenProvider { "fake-access-token" },
            engine =
            MockEngine { request ->
                respond(
                    otherAnswer(request.method, request.url.encodedPath),
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            },
        )
    setAppContent(cognito, apiClient)
    return apiClient
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.button(text: String): SemanticsNodeInteraction = onNode(
    (hasText(text) or hasContentDescription(text)) and hasClickAction(),
    useUnmergedTree = false,
)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.field(label: String): SemanticsNodeInteraction =
    onNode(hasSetTextAction() and (hasText(label, ignoreCase = true) or hasContentDescription(label, ignoreCase = true)))

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.enter(label: String, value: String) {
    field(label).scrollIntoView().performTextInput(value)
}

/**
 * Scrolls the node into view when it sits in a scrolling screen: with the provider buttons above the form (PLAN-004/TASK-19) the
 * login screen is taller than the short windows some cases use (360 dp), and a click on a node outside the window never reaches
 * it. A node that has no scrolling parent, or is already in view, is left as it is.
 */
@OptIn(ExperimentalTestApi::class)
private fun SemanticsNodeInteraction.scrollIntoView(): SemanticsNodeInteraction {
    runCatching { performScrollTo() }
    return this
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.click(text: String) {
    button(text).scrollIntoView().performClick()
    waitForIdle()
    scanAccessibility()
}

/** The privacy-notice checkbox: the node whose text or label names the privacy notice. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.privacyCheckbox(): SemanticsNodeInteraction = onNode(
    (
        hasText(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true) or
            hasContentDescription(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true)
        ) and hasClickAction(),
)

/** The sign-up form filled with [email] and [password]; the privacy notice is ticked only when [acceptPrivacyNotice]. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.fillSignUp(email: String, password: String, acceptPrivacyNotice: Boolean) {
    click(AuthTexts.SIGN_UP)
    enter(AuthTexts.EMAIL, email)
    enter(AuthTexts.PASSWORD, password)
    if (acceptPrivacyNotice) {
        privacyCheckbox().performClick()
    }
    waitForIdle()
}

/** The checkbox is highlighted: it carries an error in the semantics tree. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertPrivacyCheckboxHighlighted() {
    onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Error) and
            (
                hasText(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true) or
                    hasContentDescription(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true)
                ),
    ).assertExists("the privacy-notice checkbox is highlighted")
}

/** The message of [key] is shown, as text and as accessibility label, equal to the resource's value (DES-001 §3.1). */
@OptIn(ExperimentalTestApi::class)
suspend fun ComposeUiTest.assertMessageShown(key: StringResource) {
    val value = getString(key)
    onNode(hasText(value), useUnmergedTree = true).assertExists("the text of the message is shown")
    onNode(hasContentDescription(value), useUnmergedTree = true).assertExists("the accessibility label of the message is shown")
}

/** The message of [key] is not shown, neither as text nor as accessibility label. */
@OptIn(ExperimentalTestApi::class)
suspend fun ComposeUiTest.assertMessageNotShown(key: StringResource) {
    val value = getString(key)
    onAllNodes(hasText(value), useUnmergedTree = true).assertCountEquals(0)
    onAllNodes(hasContentDescription(value), useUnmergedTree = true).assertCountEquals(0)
}

/** No signed-in screen is shown: no navigation entry is (the user is not logged in, DES-002 D-5). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoSignedInScreen() = assertTrue(!isSignedInShown(), "no navigation entry is shown")

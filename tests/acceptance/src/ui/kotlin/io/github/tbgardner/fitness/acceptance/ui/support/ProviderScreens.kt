@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.ProfileDto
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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * The ui harness of PLAN-004/TASK-7 (TST-004 strategy ui, ARCH-004 §3.1 and §3.2): how the ui cases of social sign-in start the
 * login, sign-up, notice step and deletion screens with the API and the shared provider client faked by their public results,
 * and how they find the buttons and messages.
 *
 * The provider client of COMP-1 (beginProviderSignIn, completeProviderSignIn and the results ProviderCancelled and
 * ProviderFailed) is not built yet: this file compiles against the app as it is. The results are therefore the harness's own
 * [ProviderOutcome], which [FakeCognitoClient.providerOutcome] holds; the task that adds the client's operations maps the
 * outcome to its result in the fake (a harness fix, _shared.md §2a SA-6). Messages are found by the KEY of their string
 * resource through [messageResource], so no test refers to a resource that does not exist yet at compile time.
 */

/** The words of ARCH-004 §3.2 the ui cases find controls by. Every other word is that of AuthTexts and AccountTexts. */
object ProviderTexts {
    const val CONTINUE_WITH_APPLE = "Continue with Apple"
    const val CONTINUE_WITH_GOOGLE = "Continue with Google"
    const val OR = "or"
    const val SIGNING_YOU_IN = "Signing you in"
    const val ONE_MORE_STEP = "One more step"
    const val ACCEPT_PRIVACY_NOTICE = "I accept the privacy notice"
    const val READ_THE_NOTICE = "Read the notice"
    const val CONTINUE = "Continue"
    const val LOG_IN_WITH_YOUR_EMAIL = "Already have an account? Log in with your email"
    const val TYPE_DELETE_TO_CONFIRM = "Type DELETE to confirm"
}

/** The string-resource keys of the messages (ARCH-004 §3.1, §3.2). */
object ProviderMessageKeys {
    const val CANCELLED = "auth_error_provider_cancelled"
    const val FAILED = "auth_error_provider_failed"
    const val ACCOUNT_EXISTS = "auth_error_account_exists"
    const val REMOVE_APPLE_ACCESS = "account_info_remove_apple_access"
}

/** The public results of the shared provider client that a ui case fakes (TST-004 strategy ui). */
enum class ProviderOutcome { Success, Cancelled, Failed, AccountExists, NoticeRequired }

/** The provider buttons the ui cases press. */
enum class ProviderButton(val text: String) {
    Apple(ProviderTexts.CONTINUE_WITH_APPLE),
    Google(ProviderTexts.CONTINUE_WITH_GOOGLE),
}

/** The string resource with [key]: found in the app's resources by name, so a missing key fails the test with a clear message. */
fun messageResource(key: String): StringResource = Res.allStringResources[key] ?: error("the app has no string resource \"$key\" yet")

/** The value of the message with [key]. */
suspend fun messageText(key: String): String = getString(messageResource(key))

/** The message with [key] is shown, as text and as accessibility label, equal to the resource's value. */
suspend fun ComposeUiTest.assertMessageKeyShown(key: String) = assertMessageShown(messageResource(key))

/** The message with [key] is not shown, neither as text nor as accessibility label. */
suspend fun ComposeUiTest.assertMessageKeyNotShown(key: String) = assertMessageNotShown(messageResource(key))

/** The provider button [which]: the clickable node with its words as text or as accessibility label. */
fun ComposeUiTest.providerButton(which: ProviderButton): SemanticsNodeInteraction =
    onNode((hasText(which.text) or hasContentDescription(which.text)) and hasClickAction())

/** Whether the provider button [which] is shown. */
fun ComposeUiTest.providerButtonShown(which: ProviderButton): Boolean =
    onAllNodes((hasText(which.text) or hasContentDescription(which.text)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

/** Presses the provider button [which], lets the screen settle and runs the accessibility scan, as [click] does. */
fun ComposeUiTest.pressProviderButton(which: ProviderButton) {
    click(which.text)
}

/** Every control named [texts] is at least 48 dp high and wide (CP-004/NFR-5: touch targets). */
fun ComposeUiTest.assertTouchTargetsAtLeast48dp(vararg texts: String) {
    val min: Dp = 48.dp
    texts.forEach { text ->
        val bounds = onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).getBoundsInRoot()
        val width = bounds.right - bounds.left
        val height = bounds.bottom - bounds.top
        assertTrue(width >= min && height >= min, "\"$text\" is at least 48 dp: $width × $height")
    }
}

/** The size of the control named [text], in dp, for a case that asserts a size of its own. */
fun ComposeUiTest.touchTargetSize(text: String): Pair<Dp, Dp> =
    onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).getBoundsInRoot()
        .let { (it.right - it.left) to (it.bottom - it.top) }

/**
 * The API faked from the contract (ARCH-004.openapi.yaml) for the screens of social sign-in: getProfile, acceptPrivacyNotice
 * and requestAccountDeletion. Every request is recorded. [noticeAccepted] false makes getProfile answer 403
 * PRIVACY_NOTICE_REQUIRED until acceptPrivacyNotice is called; [appleAccessRemoved] is the deletion's answer; the deletion
 * is refused with 422 CONFIRMATION_MISMATCH unless the confirmation is DELETE in any capitalisation, untrimmed.
 */
class FakeProviderApi(private val email: String, var noticeAccepted: Boolean = true, var appleAccessRemoved: Boolean = true) {
    val requests = mutableListOf<Pair<HttpMethod, String>>()

    /** The confirmations the deletion requests carried, as typed. */
    val deletions = mutableListOf<String>()
    val acceptedVersions = mutableListOf<String>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @OptIn(ExperimentalTime::class)
    private fun profile(version: String) = ApiJson.encodeToString(
        ProfileDto(
            userId = "00000000-0000-4000-8000-000000000001",
            email = email,
            privacyNoticeVersion = version,
            privacyAcceptedAt = Instant.parse("2026-03-01T10:00:00Z"),
        ),
    )

    fun client(): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // As FakeAccountApi: answers on the calling coroutine, the test and the app share one thread.
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    requests += request.method to path
                    when {
                        path == "/profile" && request.method == HttpMethod.Get ->
                            if (noticeAccepted) {
                                respond(profile("1"), headers = json)
                            } else {
                                respond(
                                    """{"code":"PRIVACY_NOTICE_REQUIRED","message":"the privacy notice is not accepted"}""",
                                    HttpStatusCode.Forbidden,
                                    json,
                                )
                            }
                        path == "/profile/privacy-notice" && request.method == HttpMethod.Put -> {
                            val body = request.body.toByteArray().decodeToString()
                            acceptedVersions += Regex("\"privacyNoticeVersion\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)
                                .orEmpty()
                            noticeAccepted = true
                            respond(profile(acceptedVersions.last()), headers = json)
                        }
                        path == "/profile/deletion" && request.method == HttpMethod.Post -> {
                            val raw = request.body.toByteArray().decodeToString()
                            val confirmation = Regex("\"confirmation\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1).orEmpty()
                            deletions += confirmation
                            if (confirmation.equals("DELETE", ignoreCase = true)) {
                                respond("""{"appleAccessRemoved":$appleAccessRemoved}""", HttpStatusCode.Accepted, json)
                            } else {
                                respond(
                                    """{"code":"CONFIRMATION_MISMATCH","message":"the confirmation is not DELETE"}""",
                                    HttpStatusCode.UnprocessableEntity,
                                    json,
                                )
                            }
                        }
                        else -> respond(otherAnswer(request.method, request.url.encodedPath), headers = json)
                    }
                }
            },
        ),
    )
}

/**
 * Starts the app root on the login screen with [cognito] and [api] faked, the app's messages loaded, and the provider
 * client's next result set to [outcome]. Returns the client so that the case can change the outcome and read the calls.
 */
suspend fun ComposeUiTest.startLoginScreen(
    outcome: ProviderOutcome = ProviderOutcome.Success,
    api: FakeProviderApi = FakeProviderApi("user@example.com"),
    cognito: FakeCognitoClient = FakeCognitoClient(),
): FakeCognitoClient {
    loadAppMessages()
    cognito.providerOutcome = outcome
    setAppContent(cognito, api.client())
    return cognito
}

/** Starts the app root on the sign-up screen (the sign-up button of the first screen pressed), as [startLoginScreen]. */
suspend fun ComposeUiTest.startSignUpScreen(
    outcome: ProviderOutcome = ProviderOutcome.Success,
    api: FakeProviderApi = FakeProviderApi("user@example.com"),
    cognito: FakeCognitoClient = FakeCognitoClient(),
): FakeCognitoClient {
    startLoginScreen(outcome, api, cognito)
    click(AuthTexts.SIGN_UP)
    return cognito
}

/**
 * Starts the app signed in with the notice not accepted, so that getProfile answers 403 PRIVACY_NOTICE_REQUIRED and the app
 * shows the notice step (CP-004/US-5).
 */
suspend fun ComposeUiTest.startNoticeStep(
    api: FakeProviderApi = FakeProviderApi("user@example.com", noticeAccepted = false),
    cognito: FakeCognitoClient = FakeCognitoClient(),
): FakeCognitoClient {
    api.noticeAccepted = false
    startLoginScreen(ProviderOutcome.NoticeRequired, api, cognito)
    logInAs("user@example.com", "Lift2026")
    return cognito
}

/** Starts the app signed in on the Profile screen with the deletion dialog open, on [api]. */
suspend fun ComposeUiTest.startDeletionDialog(
    api: FakeProviderApi = FakeProviderApi("user@example.com"),
    cognito: FakeCognitoClient = FakeCognitoClient(),
): FakeCognitoClient {
    loadAppMessages()
    setAppContent(cognito, api.client())
    logInAs("user@example.com", "Lift2026")
    openScreen(AccountTexts.PROFILE)
    startAccountDeletion()
    return cognito
}

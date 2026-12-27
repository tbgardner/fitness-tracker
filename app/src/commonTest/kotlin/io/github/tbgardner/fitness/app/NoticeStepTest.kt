package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.auth.NoticeStep
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.ScreenFrame
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** The link of the notice step (CP-004/US-5.AC-5, ARCH-004 D-5), beyond the acceptance case TC-5.5.1. */
@OptIn(ExperimentalTestApi::class)
class NoticeStepTest {
    private val link = "Already have an account? Log in with your email"

    @Test
    fun theLinkSendsTheConfirmationWordWithoutADialogAndThenLeaves() = runComposeUiTest {
        val api = NoticeApi()
        var left = 0
        showStep(api, onLeave = { left++ })

        press(link)
        waitUntilTrue { left == 1 }

        assertEquals(listOf("POST /profile/deletion" to """{"confirmation":"DELETE"}"""), api.requests)
    }

    @Test
    fun theCallIsNeverMadeForAnAccountThatAccepted() = runComposeUiTest {
        val api = NoticeApi()
        var accepted = 0
        var left = 0
        showStep(api, onAccepted = { accepted++ }, onLeave = { left++ })

        // Tick the box and continue: the account accepts, and the step is left by onAccepted.
        onNode(hasText("I accept the privacy notice")).performClick()
        press("Continue")
        waitUntilTrue { accepted == 1 }
        // The step may still be on screen here (the test's host does not remove it): the link must not delete the account.
        press(link)
        waitForIdle()

        assertEquals(listOf("PUT /profile/privacy-notice"), api.requests.map { it.first })
        assertEquals(1, left)
    }

    @Test
    fun continueWithoutTheTickSendsNothing() = runComposeUiTest {
        val api = NoticeApi()
        showStep(api)

        press("Continue")

        assertEquals(emptyList(), api.requests)
    }

    @Test
    fun aFailedDeletionKeepsTheStepWithTheUnexpectedMessage() = runComposeUiTest {
        val api = NoticeApi(deletion = HttpStatusCode.InternalServerError)
        var left = 0
        showStep(api, onLeave = { left++ })

        press(link)
        waitForNode(hasText(getString(Res.string.auth_error_unexpected)))

        assertEquals(0, left)
        onNode(hasText(link) and hasClickAction()).assertExists()
    }

    @Test
    fun aDeletionThatNeverArrivesKeepsTheStepWithTheNetworkMessage() = runComposeUiTest {
        val api = NoticeApi(deletion = null)
        var left = 0
        showStep(api, onLeave = { left++ })

        press(link)
        waitForNode(hasText(getString(Res.string.auth_error_network)))

        assertEquals(0, left)
    }

    @Test
    fun theControlsAreDisabledWhileTheDeletionRuns() = runComposeUiTest {
        val api = NoticeApi(hold = true)
        showStep(api)

        press(link)
        waitUntilTrue { api.requests.isNotEmpty() }

        onNode(hasText("Continue") and hasClickAction()).assertIsNotEnabled()
        onNode(hasText(link) and hasClickAction()).assertIsNotEnabled()
        api.release()
    }

    private fun ComposeUiTest.showStep(api: NoticeApi, onAccepted: () -> Unit = {}, onLeave: () -> Unit = {}) {
        setContent { ScreenFrame { NoticeStep(api.client, onAccepted, onLeave) } }
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private suspend fun ComposeUiTest.waitUntilTrue(condition: () -> Boolean) {
        repeat(500) {
            waitForIdle()
            if (condition()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        assertEquals(true, condition())
    }

    private suspend fun ComposeUiTest.waitForNode(matcher: androidx.compose.ui.test.SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

/**
 * Records the requests the notice step sends. [deletion] is the status requestAccountDeletion answers, or null for a request that
 * fails before an answer; with [hold] it answers only after [release].
 */
private class NoticeApi(private val deletion: HttpStatusCode? = HttpStatusCode.Accepted, private val hold: Boolean = false) {
    val requests = mutableListOf<Pair<String, String>>()
    private var released = !hold

    fun release() {
        released = true
    }

    val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            requests += "${request.method.value} ${request.url.encodedPath}" to request.body.toByteArray().decodeToString()
            val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            if (request.url.encodedPath == "/profile/deletion") {
                while (!released) delay(10)
                val status = deletion ?: error("network down")
                respond(if (status.isSuccess()) """{"appleAccessRemoved":true}""" else "", status, json)
            } else {
                respond(
                    """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1",""" +
                        """"privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                    headers = json,
                )
            }
        },
    )
}

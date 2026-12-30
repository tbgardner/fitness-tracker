@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf

/*
 * What TST-003's ui cases need (PLAN-003/TASK-3): the shared screens started with the prod build configuration, the target of
 * the privacy-notice link, the version a sign-up sends and the version an account has stored.
 *
 * The prod build configuration is the app's web address, a build-time value (`fitness.webUrl`, app/build.gradle.kts). The ui
 * level is built with `-Pfitness.webUrl=https://fiare.app` (pr-pipeline.yml, release-matrix.yml); [ProdBuild.WEB_ADDRESS] is
 * the value those runs must give. A run without it has no link on the sign-up screen.
 */

/** The prod build configuration the ui level is built with (ARCH-003 §3.2, TST-003 ui). */
object ProdBuild {
    const val WEB_ADDRESS = "https://fiare.app"
    const val PRIVACY_NOTICE_URL = "$WEB_ADDRESS/privacy"
}

/** The words of the sign-up screen's privacy-notice link (ARCH-003 §3.2). */
object NoticeTexts {
    const val READ_THE_NOTICE = "Read the notice"
}

/** A link opener that opens nothing and remembers the addresses it was asked to open, in order. */
class RecordingUriHandler : UriHandler {
    val opened = mutableListOf<String>()

    override fun openUri(uri: String) {
        opened += uri
    }
}

/**
 * Starts the app root with the faked clients and a [RecordingUriHandler], built with the prod configuration. The messages are
 * loaded first (as [startApp] does). Returns the API client, to be closed by the test, and the handler.
 */
suspend fun ComposeUiTest.startProdApp(cognito: FakeCognitoClient): Pair<FitnessApiClient, RecordingUriHandler> {
    loadAppMessages()
    val handler = RecordingUriHandler()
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
    setAppContent(cognito, apiClient, uriHandler = handler)
    return apiClient to handler
}

/** Opens the sign-up screen: the form's own entry button. */
fun ComposeUiTest.openSignUp() {
    click(AuthTexts.SIGN_UP)
}

/**
 * Presses "Read the notice" on the sign-up screen and returns the address the app asked to open: the link target. Waits until
 * the press has been handled. Fails when the screen has no such link (a build without a web address leaves it out).
 */
fun ComposeUiTest.readNoticeLinkTarget(handler: RecordingUriHandler): String {
    val before = handler.opened.size
    click(NoticeTexts.READ_THE_NOTICE)
    val opened = handler.opened.size - before
    check(opened == 1) { "pressing \"${NoticeTexts.READ_THE_NOTICE}\" opened $opened links, not 1" }
    return handler.opened.last()
}

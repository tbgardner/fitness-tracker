@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import io.github.tbgardner.fitness.app.App
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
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
import kotlinx.serialization.encodeToString
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui tests of account deletion (SPEC-001/US-3.AC-2) find things. DES-001 §3.2 gives the screen name "Profile". It does not
 * give the words of the deletion dialog. They are a PROPOSAL (PLAN-001/TASK-25 Q-TASK-25-1), kept in this one object so that one
 * answer settles every test; the e2e levels have their own copies of the same words.
 */
object AccountTexts {
    const val PROFILE = "Profile" // DES-001 §3.2

    // Proposals (Q-TASK-25-1)
    const val DELETE_ACCOUNT = "Delete account" // on the Profile screen: starts the deletion and opens the confirmation dialog
    const val CONFIRM_EMAIL_FIELD = "Confirm your email" // in the dialog: the field where the user types their email
    const val CONFIRM_DELETION = "Confirm deletion" // in the dialog: the button that deletes the account
}

/**
 * The API faked from the contract (TST-001 ui level) for the profile: getProfile and requestAccountDeletion. Every request is
 * recorded. The deletion is answered with 202 as the contract says.
 */
class FakeAccountApi(private val email: String) {
    val requests = mutableListOf<Pair<HttpMethod, String>>()
    val deletions = mutableListOf<AccountDeletionRequestDto>()

    /** The deletions the API accepted (answered 202). The contract answers 422 when confirmEmail differs from the account's email. */
    val accepted = mutableListOf<AccountDeletionRequestDto>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    fun client(): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // The test and the app share the browser's one thread, and the helpers never yield it: the fake answers on the calling
        // coroutine, as FakeApi does (ExerciseScreens.kt). The default engine dispatcher would need a yield.
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    requests += request.method to path
                    when {
                        path == "/profile" && request.method == HttpMethod.Get -> respond(
                            ApiJson.encodeToString(
                                ProfileDto(
                                    userId = "00000000-0000-4000-8000-000000000001",
                                    email = email,
                                    privacyNoticeVersion = "1",
                                    privacyAcceptedAt = Instant.parse("2026-03-01T10:00:00Z"),
                                ),
                            ),
                            headers = json,
                        )
                        path == "/profile/deletion" && request.method == HttpMethod.Post -> {
                            val body = ApiJson.decodeFromString<AccountDeletionRequestDto>(request.body.toByteArray().decodeToString())
                            deletions += body
                            if (body.confirmEmail == email) {
                                accepted += body
                                respond("", HttpStatusCode.Accepted)
                            } else {
                                respond(
                                    """{"code":"VALIDATION_ERROR","message":"confirmEmail does not match"}""",
                                    HttpStatusCode.UnprocessableEntity,
                                    json,
                                )
                            }
                        }
                        else -> respond("[]", headers = json)
                    }
                }
            },
        ),
    )
}

/** Starts the app root with the faked clients, logs in as [email], and opens the Profile screen. */
fun ComposeUiTest.startOnProfile(api: FakeAccountApi, email: String): FakeCognitoClient {
    val cognito = FakeCognitoClient()
    val client = api.client()
    setContent { App(cognitoClient = cognito, apiClient = client) }
    logInAs(email, "Lift2026")
    openScreen(AccountTexts.PROFILE)
    return cognito
}

/** The user starts account deletion: the confirmation dialog is shown. */
fun ComposeUiTest.startAccountDeletion() {
    pressControl(AccountTexts.DELETE_ACCOUNT)
    assertButtonShown(AccountTexts.CONFIRM_DELETION)
}

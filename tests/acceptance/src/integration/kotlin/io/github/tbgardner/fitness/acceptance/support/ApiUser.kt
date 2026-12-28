package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/**
 * A verified, logged-in test user with a client of the HTTP API (DES-001.openapi.yaml), built through the public interfaces
 * (TST-001 test_data: verified account, then login with the COMP-1 Cognito client).
 */
class ApiUser(val email: String, val app: App, val api: FitnessApiClient) {
    /**
     * requestAccountDeletion with [typed] as the confirmation text (ARCH-004/D-5): POST /profile/deletion with the body
     * {"confirmation":"<typed>"}, written as JSON here and sent with the user's token through the test's own HTTP client, so no
     * acceptance code refers to the shared request type. Returns the HTTP status; the caller asserts on it.
     */
    suspend fun requestDeletion(typed: String): Int = requestDeletionAnswer(typed).status

    /** [requestDeletion] with the answer's error `code` too (never the body: CP-004/NFR-2), to tell CONFIRMATION_MISMATCH from VALIDATION_ERROR. */
    suspend fun requestDeletionAnswer(typed: String): RawAnswer = withContext(Dispatchers.IO) {
        val token = (app.client.accessToken() as? AuthResult.Success)?.value?.value ?: fail("no access token for the deletion request")
        val body = buildJsonObject { put("confirmation", typed) }.toString()
        val request = HttpRequest.newBuilder(URI.create(DevStack.API_URL.trimEnd('/') + "/profile/deletion"))
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = HttpClient.newHttpClient().use { it.send(request, HttpResponse.BodyHandlers.ofString()) }
        val code = runCatching { Json.parseToJsonElement(response.body()).jsonObject["code"]?.jsonPrimitive?.content }.getOrNull()
        RawAnswer(response.statusCode(), code)
    }
}

/** Fails unless [block] is rejected by the API with [status]. Returns the exception, so a test can look at it. */
suspend fun expectRejected(status: Int, what: String, block: suspend () -> Unit): ApiException {
    try {
        block()
    } catch (e: ApiException) {
        assertEquals(status, e.status, "$what: the API's status")
        return e
    }
    fail("$what: the API accepted the request; expected status $status")
}

/**
 * Runs an API integration test with a verified, logged-in user of its own. By default the user is the test's fixed account
 * (TST-001 test_data, FLC-046): verified and with no data when the test starts, and kept afterwards. With [fresh] (a test that
 * deletes the account) it is a brand-new user, whose data and account are removed at the end through account deletion (AP-8), the
 * Cognito admin delete of the fixture being the fallback (TST-001 test_data: Removal).
 */
fun apiTest(caseEmail: String = "user@example.com", fresh: Boolean = false, block: suspend ApiUser.() -> Unit): Unit =
    apiTestAs(caseEmail, fresh, FixedAccounts.callerKey(), block)

/** [apiTest] for the test that [testKey] names (see [FixedAccounts.callerKey]). */
internal fun apiTestAs(caseEmail: String, fresh: Boolean, testKey: String, block: suspend ApiUser.() -> Unit): Unit = runBlocking {
    withTimeout(10.minutes) {
        SignUpFixture(testKey).use { fixture ->
            val email =
                if (fresh) {
                    fixture.verifiedAccount(caseEmail).email
                } else {
                    FixedAccounts.email(caseEmail, testKey).also { FixedAccounts.prepare(it, CASE_PASSWORD) }
                }
            val app = App()
            assertIs<AuthResult.Success<*>>(
                app.client.signIn(email, CASE_PASSWORD),
                "given: the verified user logs in",
            )
            val api = FitnessApiClient(
                DevStack.API_URL,
                AccessTokenProvider { (app.client.accessToken() as? AuthResult.Success)?.value?.value },
            )
            val user = ApiUser(email, app, api)
            try {
                user.block()
            } finally {
                if (fresh) {
                    try {
                        user.requestDeletion("DELETE")
                    } catch (_: Exception) {
                        // The fixture's admin delete removes the user instead.
                    }
                }
                api.close()
            }
        }
    }
}

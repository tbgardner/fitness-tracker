package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/**
 * A verified, logged-in test user with a client of the HTTP API (DES-001.openapi.yaml), built through the public interfaces
 * (TST-001 test_data: verified account, then login with the COMP-1 Cognito client).
 */
class ApiUser(val email: String, val app: App, val api: FitnessApiClient)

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
 * Runs an API integration test with a verified, logged-in user of its own. At the end the user's data and account are removed
 * through account deletion (AP-8); the Cognito admin delete of the fixture is the fallback (TST-001 test_data: Removal).
 */
fun apiTest(caseEmail: String = "user@example.com", block: suspend ApiUser.() -> Unit): Unit = runBlocking {
    withTimeout(10.minutes) {
        SignUpFixture().use { fixture ->
            val account = fixture.verifiedAccount(caseEmail)
            val app = App()
            assertIs<AuthResult.Success<*>>(
                app.client.signIn(account.email, CASE_PASSWORD),
                "given: the verified user logs in",
            )
            val api = FitnessApiClient(
                DevStack.API_URL,
                AccessTokenProvider { (app.client.accessToken() as? AuthResult.Success)?.value?.value },
            )
            try {
                ApiUser(account.email, app, api).block()
            } finally {
                try {
                    api.requestAccountDeletion(AccountDeletionRequestDto(account.email))
                } catch (_: Exception) {
                    // The fixture's admin delete removes the user instead.
                }
                api.close()
            }
        }
    }
}

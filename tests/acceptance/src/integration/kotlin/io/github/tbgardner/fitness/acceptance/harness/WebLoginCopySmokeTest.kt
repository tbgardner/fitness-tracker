package io.github.tbgardner.fitness.acceptance.harness

import io.github.tbgardner.fitness.acceptance.support.WebLoginCopy
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Harness smoke test (PLAN-007/TASK-5; no case id): copies what the web stores of a login, asks the API and Cognito for new tokens
 * with the copy, logs out, and asks again, the way TC-4.3.3 will run. It asserts nothing of what the implementing tasks add.
 */
class WebLoginCopySmokeTest {
    @Test
    fun `web login copy smoke test the copy refreshes tokens and reaches the API until the log-out`() = apiTest {
        val copy = WebLoginCopy.of(app)
        assertEquals(email.lowercase(), copy.email.lowercase(), "the copy holds the account's email")
        assertTrue(copy.userId.isNotEmpty(), "the copy holds the user id")

        val before = copy.restoredApp()
        assertIs<AuthResult.Success<*>>(before.client.accessToken(), "Cognito gives new tokens for the copy of a live login")
        copy.apiClient(before).use { assertTrue(it.getProfile().email.isNotEmpty(), "the API answers a request made with the copy") }

        app.client.signOut()
        val after = copy.restoredApp()
        val refused = assertIs<AuthResult.Failure>(after.client.accessToken(), "Cognito refuses the copy after the log-out")
        assertEquals(AuthError.SessionExpired, refused.error, "the refusal is an expired session")
    }
}

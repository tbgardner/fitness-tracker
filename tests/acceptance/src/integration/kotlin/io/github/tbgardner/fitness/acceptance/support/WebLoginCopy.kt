package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import io.github.tbgardner.fitness.shared.auth.StoredTokens
import kotlin.test.assertNotNull

/**
 * A copy of what the web keeps of a login in its storage (PLAN-007/TASK-5, TST-007 integration; ARCH-007 §3.1 "The remembered
 * login"): the refresh token, the user id and the email. The access token lives only in memory on the web (ARCH-007 §9), so it is
 * not part of the copy. The copy is a plain value: it outlives the log-out of the app it was taken from, so a case can log out and
 * then ask the API and Cognito with what the web's storage held before.
 */
class WebLoginCopy private constructor(private val refreshToken: String, val userId: String, val email: String) {
    /**
     * A new app (a COMP-1 client with its own in-memory storage) that holds only the copy, as the web does after a reload: no access
     * token yet, so its first request refreshes it with Cognito.
     */
    fun restoredApp(): App = App(
        InMemoryTokenStorage().also {
            it.seed(StoredTokens(accessToken = "", idToken = "", refreshToken = refreshToken, userId = userId, email = email))
        },
    )

    /** A client of the HTTP API that gets its access token from [app], through its refresh. Close it when done. */
    fun apiClient(app: App = restoredApp()): FitnessApiClient =
        FitnessApiClient(DevStack.API_URL, AccessTokenProvider { (app.client.accessToken() as? AuthResult.Success)?.value?.value })

    companion object {
        /** Copies what the web would keep of the login that [app] holds now. Fails when [app] holds none. */
        suspend fun of(app: App): WebLoginCopy {
            val stored = assertNotNull(app.storage.read(), "given: the app holds a login to copy")
            return WebLoginCopy(stored.refreshToken, stored.userId, stored.email)
        }

        // InMemoryTokenStorage.write is a suspend function; seeding happens before any coroutine runs, so use a blocking call.
        private fun InMemoryTokenStorage.seed(tokens: StoredTokens) = kotlinx.coroutines.runBlocking { write(tokens) }
    }
}

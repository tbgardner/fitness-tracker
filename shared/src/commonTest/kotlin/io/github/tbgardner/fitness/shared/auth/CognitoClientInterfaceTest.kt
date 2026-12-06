package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** PLAN-001/TASK-6: the in-memory token storage and the values of the public interface. */
class CognitoClientInterfaceTest {
    @Test
    fun inMemoryTokenStorageWritesReadsAndClears() = runTest {
        val storage = InMemoryTokenStorage()
        val tokens = StoredTokens(accessToken = "access", idToken = "id", refreshToken = "refresh")

        assertNull(storage.read())
        storage.write(tokens)
        assertEquals(tokens, storage.read())
        storage.clear()
        assertNull(storage.read())
    }

    @Test
    fun tokensNeverShowInToString() {
        val tokens = StoredTokens(accessToken = "access-secret", idToken = "id-secret", refreshToken = "refresh-secret")
        assertFalse("secret" in tokens.toString())
        assertFalse("secret" in AccessToken("access-secret").toString())
        assertFalse("secret" in AuthResult.Success(AccessToken("access-secret")).toString())
    }
}

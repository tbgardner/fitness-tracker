package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** NFR-2, D-11: on the web the access token stays in memory and only the refresh token is kept in session storage. */
class WebTokenStorageTest {
    private val entries = mutableMapOf<String, String>()
    private val session =
        object : WebStore {
            override fun get(key: String) = entries[key]

            override fun set(key: String, value: String) {
                entries[key] = value
            }

            override fun remove(key: String) {
                entries.remove(key)
            }
        }

    @Test
    fun onlyTheRefreshTokenOfTheTokensReachesSessionStorage() = runTest {
        val tokens = StoredTokens("access-1", "id-1", "refresh-1", "user-1", "test.user@example.com")
        val storage = SecureTokenStorage(session)
        assertNull(storage.read())

        storage.write(tokens)

        assertEquals(tokens, storage.read())
        assertEquals(setOf("refresh-1", "user-1", "test.user@example.com"), entries.values.toSet())
        // After a page reload the access and ID tokens are gone; the client refreshes them.
        assertEquals(StoredTokens("", "", "refresh-1", "user-1", "test.user@example.com"), SecureTokenStorage(session).read())

        storage.clear()
        assertNull(storage.read())
        assertEquals(emptyMap<String, String>(), entries)
    }
}

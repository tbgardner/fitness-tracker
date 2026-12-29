package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** NFR-2, D-3: on the web the access token stays in memory; the refresh token is kept in local storage with the end of the login. */
class WebTokenStorageTest {
    private val entries = mutableMapOf<String, String>()
    private var failWrites = false
    private val removed = mutableListOf<String>()
    private val local =
        object : WebStore {
            override fun get(key: String) = entries[key]

            override fun set(key: String, value: String) {
                check(!failWrites) { "storage is full" }
                entries[key] = value
            }

            override fun remove(key: String) {
                removed += key
                entries.remove(key)
            }
        }
    private var now = Instant.parse("2026-12-06T09:00:00Z")
    private val clock =
        object : Clock {
            override fun now() = now
        }
    private val tokens = StoredTokens("access-1", "id-1", "refresh-1", "user-1", "test.user@example.com")

    private fun storage() = SecureTokenStorage(local, clock)

    @Test
    fun onlyTheRefreshTokenOfTheTokensReachesLocalStorage() = runTest {
        val storage = storage()
        assertNull(storage.read())

        storage.write(tokens)

        assertEquals(tokens, storage.read())
        assertEquals(
            setOf("refresh-1", "user-1", "test.user@example.com", (now + LOGIN_LIFETIME).toEpochMilliseconds().toString()),
            entries.values.toSet(),
        )
        // After a page reload the access and ID tokens are gone; the client refreshes them.
        assertEquals(StoredTokens("", "", "refresh-1", "user-1", "test.user@example.com"), storage().read())

        storage.clear()
        assertNull(storage.read())
        assertEquals(emptyMap<String, String>(), entries)
    }

    @Test
    fun theTokensInMemoryAreDroppedWhenAnotherTabRemovedTheLogin() = runTest {
        val storage = storage()
        storage.write(tokens)

        entries.clear() // the other tab logged out: every key is gone, none is left for read() to clear
        assertNull(storage.read())

        // A login that appears later (another tab) comes without the tokens of this tab's earlier one.
        entries["fitness.auth.refreshToken"] = "refresh-2"
        entries["fitness.auth.userId"] = "user-2"
        entries["fitness.auth.email"] = "ben@example.com"
        entries["fitness.auth.endsAt"] = (now + LOGIN_LIFETIME).toEpochMilliseconds().toString()
        assertEquals(StoredTokens("", "", "refresh-2", "user-2", "ben@example.com"), storage.read())
    }

    @Test
    fun theLoginLastsThirtyDaysMinusOneSecond() = runTest {
        storage().write(tokens)
        now += LOGIN_LIFETIME - 1.seconds
        assertEquals("refresh-1", storage().read()?.refreshToken)
    }

    @Test
    fun theLoginHasEndedAtExactlyThirtyDaysAndIsCleared() = runTest {
        storage().write(tokens)
        now += LOGIN_LIFETIME
        assertNull(storage().read())
        assertEquals(emptyMap<String, String>(), entries)
    }

    @Test
    fun aRefreshNeverMovesTheEnd() = runTest {
        val storage = storage()
        storage.write(tokens)
        val end = entries[SecureTokenStorage.ENDS_AT_KEY]
        now += LOGIN_LIFETIME - 10.seconds

        assertTrue(storage.update(StoredTokens("access-2", "id-2", "refresh-1", "user-1", "test.user@example.com"), "refresh-1"))

        assertEquals(end, entries[SecureTokenStorage.ENDS_AT_KEY])
        assertEquals("access-2", storage.read()?.accessToken)
        now += 10.seconds
        assertNull(storage.read())
    }

    @Test
    fun aLoginWithoutAnEndIsClearedAtTheRead() = runTest {
        storage().write(tokens)
        entries.remove(SecureTokenStorage.ENDS_AT_KEY)
        assertNull(storage().read())
        assertEquals(emptyMap<String, String>(), entries)
    }

    @Test
    fun anEndThatIsNotANumberIsClearedAtTheRead() = runTest {
        storage().write(tokens)
        entries[SecureTokenStorage.ENDS_AT_KEY] = "tomorrow"
        assertNull(storage().read())
        assertEquals(emptyMap<String, String>(), entries)
    }

    @Test
    fun theEndIsWrittenLastAndRemovedFirst() = runTest {
        val order = mutableListOf<String>()
        val recording =
            object : WebStore by local {
                override fun set(key: String, value: String) {
                    order += key
                    local.set(key, value)
                }

                override fun remove(key: String) {
                    order += "-$key"
                    local.remove(key)
                }
            }
        val storage = SecureTokenStorage(recording, clock)
        storage.write(tokens)
        assertEquals(SecureTokenStorage.ENDS_AT_KEY, order.last())
        order.clear()
        storage.clear()
        assertEquals("-${SecureTokenStorage.ENDS_AT_KEY}", order.first())
    }

    @Test
    fun aStorageThatCannotBeWrittenLeavesNoLogin() = runTest {
        val storage = storage()
        storage.write(tokens)
        failWrites = true
        assertFailsWith<IllegalStateException> { storage.write(tokens) }
        failWrites = false
        assertNull(storage.read())
        assertEquals(emptyMap<String, String>(), entries)
    }

    @Test
    fun aRefreshAnsweringAfterALogOutKeepsNothing() = runTest {
        val storage = storage()
        storage.write(tokens)
        storage.clear()

        assertFalse(storage.update(StoredTokens("access-2", "id-2", "refresh-1", "user-1", "test.user@example.com"), "refresh-1"))

        assertEquals(emptyMap<String, String>(), entries)
        assertNull(storage.read())
    }

    @Test
    fun aRefreshOfAReplacedLoginKeepsNothing() = runTest {
        val storage = storage()
        storage.write(tokens)
        storage().write(StoredTokens("", "", "refresh-2", "user-1", "test.user@example.com"))

        assertFalse(storage.update(StoredTokens("access-2", "id-2", "refresh-1", "user-1", "test.user@example.com"), "refresh-1"))

        assertEquals("refresh-2", entries[SecureTokenStorage.REFRESH_TOKEN_KEY])
    }
}

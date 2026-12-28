package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ARCH-007 §3.1 *update*: the same rule on every storage that has no end of its own (in memory, Android, iOS). */
class TokenStorageUpdateTest {
    private class MemoryValue : SecureValue {
        var bytes: ByteArray? = null

        override fun read() = bytes

        override fun write(value: ByteArray) {
            bytes = value
        }

        override fun delete() {
            bytes = null
        }
    }

    private val login = StoredTokens("access-1", "id-1", "refresh-1", "user-1", EMAIL)
    private val refreshed = StoredTokens("access-2", "id-2", "refresh-1", "user-1", EMAIL)

    private fun storages(): List<TokenStorage> = listOf(InMemoryTokenStorage(), EncryptedTokenStorage(MemoryValue()))

    @Test
    fun aRefreshOfTheStoredLoginIsKept() = runTest {
        for (storage in storages()) {
            storage.write(login)
            assertTrue(storage.update(refreshed, usedRefreshToken = "refresh-1"))
            assertEquals(refreshed, storage.read())
        }
    }

    @Test
    fun aRefreshAfterALogOutKeepsNothing() = runTest {
        for (storage in storages()) {
            storage.write(login)
            storage.clear()
            assertFalse(storage.update(refreshed, usedRefreshToken = "refresh-1"))
            assertNull(storage.read())
        }
    }

    @Test
    fun aRefreshOfAnotherLoginKeepsNothing() = runTest {
        for (storage in storages()) {
            val other = StoredTokens("access-9", "id-9", "refresh-9", "user-9", EMAIL)
            storage.write(other)
            assertFalse(storage.update(refreshed, usedRefreshToken = "refresh-1"))
            assertEquals(other, storage.read())
        }
    }

    @Test
    fun aRefreshAnsweringAfterALogOutDoesNotSignTheClientIn() = runTest {
        val inner = InMemoryTokenStorage().apply { write(StoredTokens("", ID_TOKEN, "refresh-1", USER_ID, EMAIL)) }
        // The log-out (in another tab) happens while Cognito is answering: just before the refresh is stored.
        val storage =
            object : TokenStorage by inner {
                override suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean {
                    inner.clear()
                    return inner.update(tokens, usedRefreshToken)
                }
            }
        val cognito = FakeCognito { Answer.Ok(authenticationResult(accessTokenExpiring(3600), refreshToken = null)) }
        val client = cognito.client(storage)

        assertEquals(AuthResult.Failure(AuthError.SessionExpired), client.accessToken())
        assertNull(storage.read())
        assertEquals(SessionState.SignedOut, client.session.value)
    }

    @Test
    fun aLogOutForgetsTheLoginBeforeItAsksCognitoToRevokeIt() = runTest {
        val inner = InMemoryTokenStorage().apply { write(login) }
        var cleared = false
        val storage =
            object : TokenStorage by inner {
                override suspend fun clear() {
                    cleared = true
                    inner.clear()
                }
            }
        var clearedAtTheRevoke = false
        val cognito =
            FakeCognito {
                if (it.action == "RevokeToken") clearedAtTheRevoke = cleared
                Answer.Ok()
            }

        cognito.client(storage).signOut()

        assertEquals("refresh-1", cognito.requests.single().body.getValue("Token").toString().trim('"'))
        assertTrue(clearedAtTheRevoke)
        assertNull(inner.read())
    }
}

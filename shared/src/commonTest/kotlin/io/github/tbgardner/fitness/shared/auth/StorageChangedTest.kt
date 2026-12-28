package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** ARCH-007 D-4, CP-007/US-4.AC-4, BR-3: the client reads the storage again after another tab changed it. */
class StorageChangedTest {
    private val login = StoredTokens("", ID_TOKEN, "refresh-1", USER_ID, EMAIL)

    @Test
    fun aLoginThatIsGoneSignsTheClientOutWithoutARequest() = runTest {
        val storage = InMemoryTokenStorage().apply { write(login) }
        val cognito = FakeCognito { Answer.Ok() }
        val client = cognito.client(storage)
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), client.session.value)

        storage.clear() // the other tab logged out

        assertEquals(StorageChange.SignedOut, client.storageChanged())
        assertEquals(SessionState.SignedOut, client.session.value)
        assertEquals(0, cognito.requests.size)
    }

    @Test
    fun anotherUsersLoginIsReportedAndTheSessionStays() = runTest {
        val storage = InMemoryTokenStorage().apply { write(login) }
        val client = FakeCognito { Answer.Ok() }.client(storage)

        storage.write(StoredTokens("", ID_TOKEN, "refresh-9", "another-user", "ben@example.com"))

        assertEquals(StorageChange.OtherUser, client.storageChanged())
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), client.session.value)
    }

    @Test
    fun aNewerLoginOfTheSameUserChangesNothing() = runTest {
        val storage = InMemoryTokenStorage().apply { write(login) }
        val client = FakeCognito { Answer.Ok() }.client(storage)

        storage.write(StoredTokens("", ID_TOKEN, "refresh-2", USER_ID, EMAIL))

        assertEquals(StorageChange.Unchanged, client.storageChanged())
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), client.session.value)
    }

    @Test
    fun aSignedOutClientStaysSignedOutWhateverIsStored() = runTest {
        val storage = InMemoryTokenStorage()
        val client = FakeCognito { Answer.Ok() }.client(storage)

        storage.write(login) // another tab logged in

        assertEquals(StorageChange.Unchanged, client.storageChanged())
        assertEquals(SessionState.SignedOut, client.session.value)
    }
}

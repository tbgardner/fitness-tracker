package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.auth.StorageChange
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** ARCH-007 D-4: the app follows what another tab did to the remembered login. */
@OptIn(ExperimentalTestApi::class)
class StorageChangesTest {
    private class OtherTabClient(var change: StorageChange) : CognitoClient by FakeCognitoClient() {
        val state = MutableStateFlow<SessionState>(SessionState.SignedIn("user-1", "ana@example.com"))
        override val session = state

        override suspend fun storageChanged(): StorageChange {
            if (change == StorageChange.SignedOut) state.value = SessionState.SignedOut
            return change
        }
    }

    private fun api() = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine {
            respond(
                """{"userId":"user-1","email":"ana@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        },
    )

    @Test
    fun aLogOutInAnotherTabShowsTheLoginScreenWithTheExistingMessage() = runComposeUiTest {
        val client = OtherTabClient(StorageChange.SignedOut)
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        setContent { App(cognitoClient = client, apiClient = api(), draftStore = InMemoryDraftStore(), storageChanges = changes) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Profile")).fetchSemanticsNodes().isNotEmpty() }

        changes.tryEmit(Unit)

        val message = hasText("Your session has expired. Please log in again.")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(message).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun anotherUsersLoginLoadsThePageAgain() = runComposeUiTest {
        val client = OtherTabClient(StorageChange.OtherUser)
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var reloads = 0
        setContent {
            App(
                cognitoClient = client,
                apiClient = api(),
                draftStore = InMemoryDraftStore(),
                storageChanges = changes,
                onOtherUserLogin = { reloads++ },
            )
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Profile")).fetchSemanticsNodes().isNotEmpty() }

        changes.tryEmit(Unit)
        waitForIdle()

        assertEquals(1, reloads)
    }

    @Test
    fun aTabOnTheLoginScreenStaysAsItIs() = runComposeUiTest {
        val client = OtherTabClient(StorageChange.Unchanged).apply { state.value = SessionState.SignedOut }
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var reloads = 0
        setContent {
            App(
                cognitoClient = client,
                apiClient = api(),
                draftStore = InMemoryDraftStore(),
                storageChanges = changes,
                onOtherUserLogin = { reloads++ },
            )
        }

        changes.tryEmit(Unit)
        waitForIdle()

        assertEquals(0, reloads)
        assertEquals(true, onAllNodes(hasText("Log in")).fetchSemanticsNodes().isNotEmpty())
    }
}

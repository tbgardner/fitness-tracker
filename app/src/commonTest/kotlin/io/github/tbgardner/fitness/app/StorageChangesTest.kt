package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.auth.StorageChange
import io.github.tbgardner.fitness.shared.auth.StoredTokens
import io.github.tbgardner.fitness.shared.auth.TokenStorage
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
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

    /** The real client's rule for a signed-out tab, with another user's login stored by another tab. */
    @Test
    fun aTabOnTheSignUpScreenKeepsWhatWasTyped() = runComposeUiTest {
        val storage = OtherTabStorage()
        val client = CognitoClient(CognitoConfig("eu-central-1", "pool", "client"), storage)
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
        onNode(hasText("Sign up") and hasClickAction()).performClick()
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("new.user@example.com")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        waitForIdle()

        storage.stored = StoredTokens("", "", "refresh-9", "user-9", "ben@example.com") // another tab logged in
        changes.tryEmit(Unit)
        waitForIdle()

        assertEquals(0, reloads)
        assertEquals(SessionState.SignedOut, client.session.value)
        assertEquals(1, onAllNodes(hasText("new.user@example.com")).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(hasSetTextAction() and hasText("Password")).fetchSemanticsNodes().size)
    }

    /** F-1: a screen that is left writes its draft at once; after the other tab's log-out nothing may reach the store. */
    @Test
    fun aDraftOnTheLogWorkoutScreenIsNotWrittenAfterAnotherTabsLogOut() = runComposeUiTest {
        val client = OtherTabClient(StorageChange.SignedOut)
        val store = CountingDraftStore()
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        setContent { App(cognitoClient = client, apiClient = exercisesApi(), draftStore = store, storageChanges = changes) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Log workout")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Log workout") and hasClickAction()).performClick()
        waitForNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction())
        onNode((hasText("Add exercise") or hasContentDescription("Add exercise")) and hasClickAction()).performClick()
        waitForNode(hasText("Bench Press") and hasClickAction())
        onNode(hasText("Bench Press") and hasClickAction()).performClick()
        waitForNode((hasText("Add set to Bench Press") or hasContentDescription("Add set to Bench Press")) and hasClickAction())
        onNode((hasText("Add set to Bench Press") or hasContentDescription("Add set to Bench Press")) and hasClickAction()).performClick()
        waitForIdle()
        val before = store.writes

        changes.tryEmit(Unit) // the other tab logged out and cleared the drafts
        val message = hasText("Your session has expired. Please log in again.")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(message).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()

        assertEquals(before, store.writes)
    }

    /** As in the other ui tests: other coroutines run in between, since on the web the test and the mock API share a thread. */
    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }

    private class OtherTabStorage : TokenStorage {
        var stored: StoredTokens? = null

        override suspend fun read() = stored

        override suspend fun write(tokens: StoredTokens) {
            stored = tokens
        }

        override suspend fun update(tokens: StoredTokens, usedRefreshToken: String) = false

        override suspend fun clear() {
            stored = null
        }
    }

    private class CountingDraftStore(private val inner: InMemoryDraftStore = InMemoryDraftStore()) : DraftStore by inner {
        var writes = 0

        override suspend fun write(userId: String, draft: WorkoutDraft) {
            writes++
            inner.write(userId, draft)
        }
    }

    private fun exercisesApi() = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            when {
                request.url.encodedPath.endsWith("/exercises") ->
                    respond(
                        ApiJson.encodeToString(
                            ListSerializer(ExerciseDto.serializer()),
                            listOf(ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE)),
                        ),
                        headers = json,
                    )
                request.url.encodedPath.endsWith("/profile") ->
                    respond(
                        """{"userId":"user-1","email":"ana@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                        headers = json,
                    )
                else -> respond("[]", headers = json)
            }
        },
    )
}

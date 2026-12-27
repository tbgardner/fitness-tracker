package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.account_info_remove_apple_access
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.delete_account_warning
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.DraftContent
import io.github.tbgardner.fitness.shared.draft.DraftExercise
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The confirmation of account deletion (SPEC-001/US-3), beyond the acceptance cases. */
@OptIn(ExperimentalTestApi::class)
class DeleteAccountTest {
    @Test
    fun anAcceptedDeletionLogsOutWithoutSayingTheSessionExpired() = runComposeUiTest {
        val client = DeletionClient()
        val api = DeletionApi()
        openConfirmation(client, api)

        // Any capitalisation confirms, and the text is sent as typed (ARCH-004 D-5).
        typeConfirmation("Delete")
        press("Confirm deletion")

        waitForNode(hasText("Log in") and hasClickAction())
        assertEquals(listOf("""{"confirmation":"Delete"}"""), api.requests)
        assertEquals(1, client.signOuts)
        onNode(hasText("Confirm deletion")).assertDoesNotExist()
        onNode(hasText("Log out")).assertDoesNotExist()
    }

    @Test
    fun anAcceptedDeletionWithoutAppleAccessRemovedShowsTheAppleNoteOnLogIn() = runComposeUiTest {
        val api = DeletionApi(appleAccessRemoved = false)
        openConfirmation(DeletionClient(), api)

        typeConfirmation("DELETE")
        press("Confirm deletion")

        waitForNode(hasText("Log in") and hasClickAction())
        onNode(hasText(getString(Res.string.account_info_remove_apple_access))).assertExists()
        // Pressing the form's button clears it, as it clears the cancelled message (UXD-004 §5).
        press("Log in")
        onNode(hasText(getString(Res.string.account_info_remove_apple_access))).assertDoesNotExist()
    }

    @Test
    fun anAcceptedDeletionWithAppleAccessRemovedShowsNoAppleNote() = runComposeUiTest {
        openConfirmation(DeletionClient(), DeletionApi(appleAccessRemoved = true))

        typeConfirmation("DELETE")
        press("Confirm deletion")

        waitForNode(hasText("Log in") and hasClickAction())
        onNode(hasText(getString(Res.string.account_info_remove_apple_access))).assertDoesNotExist()
    }

    @Test
    fun deletionCanBeConfirmedOnlyWithTheWordDelete() = runComposeUiTest {
        val api = DeletionApi()
        openConfirmation(DeletionClient(), api)

        confirmButton().assertIsNotEnabled()
        // TC-6.2.1: other text does not confirm, not even the account's email or the word with a space around it.
        listOf("DELET", "user@example.com", "", " DELETE", "DELETE ", "DELETED").forEach {
            typeConfirmation(it)
            confirmButton().assertIsNotEnabled()
        }
        listOf("DELETE", "delete", "dElEtE").forEach {
            typeConfirmation(it)
            confirmButton().assertIsEnabled()
        }
        assertEquals(emptyList(), api.requests)
    }

    @Test
    fun theConfirmationWarnsWhatIsDeleted() = runComposeUiTest {
        openConfirmation(DeletionClient(), DeletionApi())

        // The message resources load asynchronously.
        waitForNode(hasText(getString(Res.string.delete_account_warning)))
    }

    @Test
    fun theConfirmationIsShownAlone() = runComposeUiTest {
        openConfirmation(DeletionClient(), DeletionApi())

        listOf("Calendar", "PRs", "Profile", "Log out", "Delete account").forEach { onNode(hasText(it)).assertDoesNotExist() }
    }

    @Test
    fun cancelClosesTheConfirmationAndForgetsWhatWasTyped() = runComposeUiTest {
        val client = DeletionClient()
        val api = DeletionApi()
        openConfirmation(client, api)
        typeConfirmation("DELETE")

        press("Cancel")

        onNode(hasText("Confirm deletion")).assertDoesNotExist()
        onNode(hasText("Log out") and hasClickAction()).assertExists()
        waitForNode(hasText("Delete account") and hasClickAction())
        press("Delete account")
        confirmButton().assertIsNotEnabled()
        assertEquals(emptyList(), api.requests)
        assertEquals(0, client.signOuts)
    }

    @Test
    fun whileTheRequestRunsItCanBeNeitherRepeatedNorCancelled() = runComposeUiTest {
        val answer = CompletableDeferred<HttpStatusCode>()
        val api = DeletionApi { answer.await() }
        openConfirmation(DeletionClient(), api)
        typeConfirmation("DELETE")

        press("Confirm deletion")

        confirmButton().assertIsNotEnabled()
        onNode(hasText("Cancel") and hasClickAction()).assertIsNotEnabled()
        answer.complete(HttpStatusCode.Accepted)
        waitForNode(hasText("Log in") and hasClickAction())
        assertEquals(1, api.requests.size)
    }

    @Test
    fun aRefusedDeletionIsShownKeepsTheUserSignedInAndCanBeRepeated() {
        var answers = 0
        failedDeletion(Res.string.auth_error_unexpected) {
            if (answers++ == 0) HttpStatusCode.InternalServerError else HttpStatusCode.Accepted
        }
    }

    @Test
    fun anUnreachableApiIsShownKeepsTheUserSignedInAndCanBeRepeated() {
        var answers = 0
        failedDeletion(Res.string.auth_error_network) {
            if (answers++ == 0) throw IllegalStateException("unreachable") else HttpStatusCode.Accepted
        }
    }

    /** CP-005/US-1.AC-8: the drafts go only once the deletion is accepted; a failed deletion keeps both. */
    @Test
    fun aFailedDeletionKeepsTheDraftsAndAnAcceptedOneRemovesThem() = runComposeUiTest {
        val store = InMemoryDraftStore()
        val squat = DraftExercise("back-squat", "Back Squat", listOf(MuscleGroup.LEGS), false, listOf(DraftSet("5", "100")))
        store.write("user-1", WorkoutDraft(DraftKind.NEW, "id-new", "2026-12-25", "18:05", 0L, listOf(squat)))
        val original = DraftContent("2026-12-08", "17:00", listOf(squat))
        store.write("user-1", WorkoutDraft(DraftKind.EDIT, "id-saved", "2026-12-08", "17:00", 0L, listOf(squat), original))
        var answers = 0
        val api = DeletionApi { if (answers++ == 0) HttpStatusCode.InternalServerError else HttpStatusCode.Accepted }
        val client = DeletionClient()
        openConfirmation(client, api, store)
        typeConfirmation("DELETE")

        press("Confirm deletion")

        waitForNode(hasText(getString(Res.string.auth_error_unexpected)))
        assertNotNull(store.read("user-1").new, "the unfinished workout is kept after a failed deletion")
        assertNotNull(store.read("user-1").edit, "the unsaved changes are kept after a failed deletion")

        press("Confirm deletion")

        waitForNode(hasText("Log in") and hasClickAction())
        assertNull(store.read("user-1").new, "the unfinished workout is removed once the deletion is accepted")
        assertNull(store.read("user-1").edit, "the unsaved changes are removed once the deletion is accepted")
    }

    private fun failedDeletion(message: StringResource, answer: suspend () -> HttpStatusCode) = runComposeUiTest {
        val client = DeletionClient()
        val api = DeletionApi(answer = answer)
        openConfirmation(client, api)
        typeConfirmation("DELETE")

        press("Confirm deletion")

        waitForNode(hasText(getString(message)))
        assertEquals(0, client.signOuts)

        press("Confirm deletion")

        waitForNode(hasText("Log in") and hasClickAction())
        assertEquals(1, client.signOuts)
    }

    private suspend fun ComposeUiTest.openConfirmation(
        client: CognitoClient,
        api: DeletionApi,
        store: InMemoryDraftStore = InMemoryDraftStore(),
    ) {
        setContent { App(cognitoClient = client, apiClient = api.client, draftStore = store) }
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("user@example.com")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        press("Log in")
        press("Profile")
        waitForNode(hasText("Delete account") and hasClickAction())
        press("Delete account")
    }

    private fun ComposeUiTest.confirmButton() = onNode(hasText("Confirm deletion") and hasClickAction())

    private fun ComposeUiTest.typeConfirmation(text: String) {
        onNode(hasSetTextAction() and hasText("Type DELETE to confirm")).performTextReplacement(text)
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    /** As in LoginAndProfileTest: lets the mock API answer, which on the web shares the test's thread. */
    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}

/** getProfile of user@example.com, and a requestAccountDeletion that records the bodies it gets. */
private class DeletionApi(
    private val appleAccessRemoved: Boolean = true,
    private val answer: suspend () -> HttpStatusCode = { HttpStatusCode.Accepted },
) {
    val requests = mutableListOf<String>()

    val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/profile/deletion") {
                requests += request.body.toByteArray().decodeToString()
                val status = answer()
                respond(
                    if (status.isSuccess()) """{"appleAccessRemoved":$appleAccessRemoved}""" else "",
                    status,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                respond(
                    """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1",""" +
                        """"privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        },
    )
}

private class DeletionClient : CognitoClient by FakeCognitoClient() {
    var signOuts = 0
    override val session = MutableStateFlow<SessionState>(SessionState.SignedOut)

    override suspend fun signIn(email: String, password: String): AuthResult.Success<AuthSuccess.SignedIn> {
        session.value = SessionState.SignedIn("user-1", email)
        return AuthResult.Success(AuthSuccess.SignedIn)
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> {
        signOuts++
        session.value = SessionState.SignedOut
        return AuthResult.Success(AuthSuccess.SignedOut)
    }
}

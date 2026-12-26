package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.calendar.DayCell
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_invalid_credentials
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where messages, the profile email and the day numbers sit in their column or cell (FLC-049). */
@OptIn(ExperimentalTestApi::class)
class CenteringTest {
    @Test
    fun theLoginMessageIsCenteredUnderTheButtons() = runComposeUiTest {
        val client = object : CognitoClient by FakeCognitoClient() {
            override suspend fun signIn(email: String, password: String): AuthResult<AuthSuccess.SignedIn> =
                AuthResult.Failure(AuthError.InvalidCredentials)
        }
        setContent { App(cognitoClient = client, apiClient = api(), draftStore = InMemoryDraftStore()) }
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("user@example.com")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        onNode(hasText("Log in") and hasClickAction()).performClick()
        val message = getString(Res.string.auth_error_invalid_credentials)
        waitFor { onAllNodes(hasText(message)).fetchSemanticsNodes().isNotEmpty() }

        assertCentre(onNode(hasText(message)).getBoundsInRoot(), onNode(hasText("Log in") and hasClickAction()).getBoundsInRoot())
    }

    @Test
    fun theProfileEmailIsCentered() = runComposeUiTest {
        val client = SignInClient()
        setContent { App(cognitoClient = client, apiClient = api(), draftStore = InMemoryDraftStore()) }
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("user@example.com")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        onNode(hasText("Log in") and hasClickAction()).performClick()
        waitFor { onAllNodes(hasText("Profile") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Profile") and hasClickAction()).performClick()
        waitFor { onAllNodes(hasText("user@example.com")).fetchSemanticsNodes().isNotEmpty() }

        assertCentre(onNode(hasText("user@example.com")).getBoundsInRoot(), onNode(hasText("Log out")).getBoundsInRoot())
    }

    @Test
    fun theDayNumberIsBelowTheTopOfItsCell() = runComposeUiTest {
        setContent { Box(Modifier.width(60.dp)) { DayCell(LocalDate(2026, 12, 9), emptySet(), selected = false, isToday = false) {} } }

        val cell = onNode(hasClickAction()).getBoundsInRoot()
        val number = onNode(hasText("9"), useUnmergedTree = true).getBoundsInRoot()
        assertTrue(number.top - cell.top >= (cell.bottom - cell.top) / 4, "number top ${number.top}, cell $cell")
    }

    @Test
    fun theNumbersOfADayWithAndWithoutDotsAreAtTheSameHeight() = runComposeUiTest {
        setContent {
            Column(Modifier.width(60.dp)) {
                DayCell(LocalDate(2026, 12, 9), setOf(MuscleGroup.entries.first()), selected = false, isToday = false) {}
                DayCell(LocalDate(2026, 12, 10), emptySet(), selected = false, isToday = false) {}
            }
        }

        val withDots = onNode(hasText("9"), useUnmergedTree = true).getBoundsInRoot()
        val without = onNode(hasText("10"), useUnmergedTree = true).getBoundsInRoot()
        assertEquals(withDots.top - cellTop("2026-12-09"), without.top - cellTop("2026-12-10"))
    }

    private fun ComposeUiTest.cellTop(isoDate: String) =
        onNode(hasClickAction() and hasContentDescription("Calendar day $isoDate")).getBoundsInRoot().top

    private fun assertCentre(a: androidx.compose.ui.unit.DpRect, b: androidx.compose.ui.unit.DpRect) {
        val ca = (a.left + a.right).value / 2
        val cb = (b.left + b.right).value / 2
        assertTrue(abs(ca - cb) <= 1f, "centre $ca against $cb")
    }

    private suspend fun ComposeUiTest.waitFor(condition: () -> Boolean) {
        repeat(500) {
            waitForIdle()
            if (condition()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
    }

    private fun api() = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine {
            respond(
                """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        },
    )
}

private class SignInClient(val state: MutableStateFlow<SessionState> = MutableStateFlow(SessionState.SignedOut)) :
    CognitoClient by FakeCognitoClient() {
    override val session = state

    override suspend fun signIn(email: String, password: String): AuthResult.Success<AuthSuccess.SignedIn> {
        state.value = SessionState.SignedIn("user-1", email)
        return AuthResult.Success(AuthSuccess.SignedIn)
    }
}

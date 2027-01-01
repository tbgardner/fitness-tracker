package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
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
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * PLAN-001/TASK-54, SPEC-001/NFR-7: the automated accessibility scan of the screens, on the accessibility tree that screen
 * readers read (DES-001 D-2: the web UI is canvas-rendered, so the page's DOM can't be scanned; the tree is what a browser
 * scan would see too). On a 360 dp wide phone, the narrowest common one, every control on every screen:
 * - is at least 48 dp wide and high (SPEC-001/NFR-7; the width 360 dp is the one chosen here, see Q-TASK-54-1),
 * - has a name a screen reader can read: a text or an accessibility label (WCAG 4.1.2),
 * - has a role or, for a text field, an editing action (WCAG 4.1.2).
 * The calendar's day view is checked for its muscle-group dots, which carry a label and are listed in the legend (WCAG 1.4.1).
 */
@OptIn(ExperimentalTestApi::class)
class AccessibilityTest {
    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private val api = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/exercises") ->
                    respond(
                        ApiJson.encodeToString(
                            ListSerializer(ExerciseDto.serializer()),
                            listOf(ExerciseDto("bench-press", "Bench Press", MuscleGroup.CHEST, source = ExerciseSource.CATALOGUE)),
                        ),
                        headers = json,
                    )
                path.endsWith("/workouts/w-1") ->
                    respond(
                        """{"id":"w-1","performedAt":"2026-12-03T18:30:00+00:00","localDate":"2026-12-03","exercises":[{"exerciseId":"bench-press","exerciseName":"Bench Press","mainMuscleGroup":"chest","sets":[{"reps":5,"weightKg":100.0}]}],"createdAt":"2026-12-03T19:00:00Z","updatedAt":"2026-12-03T19:00:00Z"}""",
                        headers = json,
                    )
                path.endsWith("/profile") ->
                    respond(
                        """{"userId":"user-1","email":"user@example.com","privacyNoticeVersion":"1","privacyAcceptedAt":"2026-03-01T10:00:00Z"}""",
                        headers = json,
                    )
                path.endsWith("/workouts") ->
                    respond(
                        """[{"id":"w-1","performedAt":"2026-12-03T18:30:00+00:00","localDate":"2026-12-03","mainMuscleGroups":["chest","arms"],"exerciseNames":["Bench Press"]}]""",
                        headers = json,
                    )
                else -> respond("[]", headers = json)
            }
        },
    )

    private val clock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-12-10T10:00:00Z")
    }

    private var screenDensity = Density(1f)

    private fun ComposeUiTest.show(client: CognitoClient = AccessibilityClient()) {
        setContent {
            screenDensity = LocalDensity.current
            Box(Modifier.requiredSize(360.dp, 800.dp)) {
                App(cognitoClient = client, apiClient = api, clock = clock, timeZone = TimeZone.UTC, draftStore = InMemoryDraftStore())
            }
        }
    }

    @Test
    fun theLoginAndPasswordResetScreensAreAccessible() = runComposeUiTest {
        show()
        scan("login")
        press("Forgot password")
        scan("forgot password")
    }

    @Test
    fun theSignUpScreenIsAccessible() = runComposeUiTest {
        show()
        press("Sign up")
        scan("sign up")
    }

    @Test
    fun theSignedInScreensAreAccessible() = runComposeUiTest {
        show()
        logIn()
        waitForNode(hasText("Calendar") and hasClickAction())
        scan("calendar")

        press("PRs")
        scan("PRs")

        press("Profile")
        waitForNode(hasText("user@example.com"))
        scan("profile")

        press("Delete account")
        scan("delete account confirmation")
    }

    @Test
    fun theCalendarDayViewHasLabelsAndALegend() = runComposeUiTest {
        show()
        logIn()
        waitForNode(hasText("Calendar") and hasClickAction())
        waitForNode(descriptionIs("Calendar day 2026-12-03"))
        onNode(descriptionIs("Calendar day 2026-12-03")).performClick()
        waitForNode(hasText("Bench Press"))
        scan("calendar day view")

        // The dots are told apart without colour: the legend names every muscle group, and a day's dots carry their names.
        // A day cell merges its dots' labels into its own, so they are read from the unmerged tree.
        val labels = onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        assertEquals(true, "Legend" in labels, "the legend is labelled")
        listOf("Chest dot", "Arms dot").forEach { assertEquals(true, it in labels, "$it is labelled") }

        // The workout of the day opens for editing; removing its last exercise offers the delete, and its confirmation is scanned.
        // The group "Workout <HH:mm>" opens it (ARCH-005 §3.2); the set is shown as a tile once getWorkout has loaded it.
        waitForNode(hasText("5 × 100"))
        onNode(descriptionIs("Workout 18:30"), useUnmergedTree = true).performClick()
        waitForIdle()
        waitForNode((hasText("Save workout") or hasContentDescription("Save workout")) and hasClickAction())
        scan("opened workout")
        // Its only exercise is open; it is removed from its menu (ARCH-010 §3.2).
        press("More for Bench Press")
        press("Remove exercise")
        scan("opened workout without exercises")
        // A save with no exercise left is blocked and offers the delete instead (US-10.AC-3).
        press("Save workout")
        waitForNode(hasText("Delete workout instead") and hasClickAction())
        scan("opened workout, save blocked")
        press("Delete workout instead")
        waitForNode(hasText("Confirm deletion") and hasClickAction())
        scan("delete workout confirmation")
    }

    @Test
    fun theLogWorkoutScreenIsAccessible() = runComposeUiTest {
        show()
        logIn()
        waitForNode(hasText("Log workout") and hasClickAction())
        press("Log workout")
        scan("log workout")
        press("Add exercise")
        waitForNode(hasText("Bench Press") and hasClickAction())
        scan("exercise picker")

        press("Bench Press")
        press("Add set to Bench Press")
        scan("log workout with a set")
    }

    @Test
    fun theExerciseDetailsAndCreateExerciseScreensAreAccessible() = runComposeUiTest {
        show()
        logIn()
        waitForNode(hasText("Log workout") and hasClickAction())
        press("Log workout")
        press("Add exercise")
        waitForNode(hasText("Bench Press") and hasClickAction())
        onNode(hasContentDescription("Details of Bench Press") and hasClickAction()).performClick()
        waitForIdle()
        scan("exercise details")
        press("Back")

        press("Create exercise")
        scan("create exercise")
    }

    @Test
    fun theResetCodeScreenIsAccessible() = runComposeUiTest {
        show()
        press("Forgot password")
        enter("Email", "user@example.com ")
        press("Send reset code")
        scan("reset code and new password")
    }

    @Test
    fun theVerifyYourEmailScreenIsAccessible() = runComposeUiTest {
        show()
        press("Verify your email")
        waitForNode(hasText("Send a new code") and hasClickAction())
        scan("verify your email")
    }

    @Test
    fun theCodeEntryScreenAfterSignUpIsAccessible() = runComposeUiTest {
        show()
        press("Sign up")
        enter("Email", "new.user@example.com ")
        enter("Password", "Lift2026")
        onNodeWithText("privacy notice", substring = true).performClick()
        press("Sign up")
        // The code step; its texts are string resources, which load a moment after the screen is shown.
        waitForNode(hasText("Send a new code") and hasClickAction())
        scan("code entry after sign-up")
    }

    private fun descriptionIs(text: String) = SemanticsMatcher("has description $text") {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
    }

    /** Checks every control of the screen shown now; [screen] names it in the failure message. */
    private fun ComposeUiTest.scan(screen: String) {
        waitForIdle()
        val minimum = 48.dp
        val findings = mutableListOf<String>()
        val controls = onAllNodes(hasClickAction() or hasSetTextAction() or toggleable()).fetchSemanticsNodes()
        controls.forEach { node ->
            val config = node.config
            val name = (
                config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    config.getOrNull(SemanticsProperties.EditableText)?.text.let { listOfNotNull(it) }
                ).joinToString(" ").trim()
            val where = "$screen: '${name.ifEmpty { "<no name>" }}'"
            // What the control is, so that a failure on another machine names it: its place, its size and what its semantics hold.
            val what = "at ${node.positionInRoot} size ${node.size}, children ${node.children.size}, " +
                "keys ${config.map { it.key.name }}, in the unmerged tree: " +
                node.children.map { child -> child.config.map { it.key.name } }
            if (name.isEmpty()) findings += "$where has no name for a screen reader ($what)"
            val isField = config.contains(SemanticsActions.SetText)
            if (!isField && config.getOrNull(SemanticsProperties.Role) == null) findings += "$where has no role"
            val width = with(screenDensity) { node.size.width.toDp() }
            val height = with(screenDensity) { node.size.height.toDp() }
            if (width < minimum || height < minimum) findings += "$where is $width × $height, under $minimum"
        }
        assertEquals(emptyList(), findings, "accessibility findings")
        assertEquals(true, controls.isNotEmpty(), "$screen has controls to scan")
    }

    private fun toggleable() = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    private fun ComposeUiTest.logIn() {
        onNode(hasSetTextAction() and hasText("Email")).performTextInput("user@example.com ")
        onNode(hasSetTextAction() and hasText("Password")).performTextInput("Lift2026")
        press("Log in")
    }

    private fun ComposeUiTest.enter(label: String, value: String) {
        onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
    }

    private fun ComposeUiTest.press(text: String) {
        onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).performClick()
        waitForIdle()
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
}

private class AccessibilityClient(private val state: MutableStateFlow<SessionState> = MutableStateFlow(SessionState.SignedOut)) :
    CognitoClient by FakeCognitoClient() {
    override val session = state

    override suspend fun signIn(email: String, password: String): AuthResult.Success<AuthSuccess.SignedIn> {
        state.value = SessionState.SignedIn("user-1", email)
        return AuthResult.Success(AuthSuccess.SignedIn)
    }
}

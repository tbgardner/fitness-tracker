@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Harness smoke test (PLAN-005/TASK-5; no case id): starts the app twice on one draft store, saves a workout against the API
 * that never answers and reads the store, the way the ui cases will run, against the app as it is. No screen writes drafts yet
 * (PLAN-005/TASK-4), so the drafts it reads are the ones the test writes through the store the app was given.
 */
class DraftHarnessSmokeTest {
    @Test
    fun `harness smoke test two starts on one store, a silent API, two users and the window size`() = runComposeUiTest {
        val store = InMemoryDraftStore()
        val app = RestartableApp(this, store, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        val first = WorkoutDraft(DraftKind.NEW, "11111111-1111-4111-8111-111111111111", "2026-12-25", "18:05", openedAt = 1L)
        val second = first.copy(workoutId = "22222222-2222-4222-8222-222222222222")

        // First start: user 1 logs a workout and saves it; the API never answers
        val silent = DraftApi().also { it.behaviour = ApiBehaviour.NeverAnswers }
        val cognito = DraftUsers.cognito()
        app.openAndLogIn(cognito, silent.client())
        assertEquals(SessionState.SignedIn(DraftUsers.FIRST_ID, DraftUsers.FIRST_EMAIL), cognito.session.value)
        assertEquals(1280.dp, windowWidth(), "the window width the app is given")
        silent.behaviour = ApiBehaviour.Succeeds
        silent.saveBehaviour = ApiBehaviour.NeverAnswers
        startNewWorkout()
        addExercise(FakeExercises.BENCH_PRESS)
        addSet(FakeExercises.BENCH_PRESS)
        enterSet(FakeExercises.BENCH_PRESS, 1, 5, "105")
        assertEquals(0, silent.saveCalls, "nothing is sent before \"Save workout\"")
        saveWorkout()
        assertEquals(1, silent.createCalls, "the save reached the API, which never answered")
        assertEquals(1, silent.saveCalls)
        assertTrue(silent.created.isEmpty(), "the silent API stored nothing")
        store.write(DraftUsers.FIRST_ID, first)
        store.write(DraftUsers.SECOND_ID, second)

        // Closing the app keeps the store; a new start is a new composition on the same store
        app.close()
        assertTrue(!app.isOpen)
        assertEquals(first, store.read(DraftUsers.FIRST_ID).new)

        // Second start: the second user is a second session on the same store; the first user's draft is untouched
        val answering = DraftApi()
        val cognito2 = DraftUsers.cognito()
        app.openAndLogIn(cognito2, answering.client(), email = DraftUsers.SECOND_EMAIL)
        assertEquals(SessionState.SignedIn(DraftUsers.SECOND_ID, DraftUsers.SECOND_EMAIL), cognito2.session.value)
        assertShownText("December 2026")
        dayCell(FixedTime.DRAFT_TODAY.toString()).assertExists("today of the fixed clock, 2026-12-25, is shown")
        assertEquals(second, store.read(DraftUsers.SECOND_ID).new)
        assertEquals(first, store.read(DraftUsers.FIRST_ID).new)
        assertNull(store.read(DraftUsers.SECOND_ID).edit)
        assertNotNull(store.read(DraftUsers.FIRST_ID).new)
        scanAccessibility()

        // The API that succeeds, fails and has no connection counts its requests
        answering.saveBehaviour = ApiBehaviour.Fails(io.ktor.http.HttpStatusCode.UnprocessableEntity, "FUTURE_DATE")
        startNewWorkout()
        addExercise(FakeExercises.BENCH_PRESS)
        addSet(FakeExercises.BENCH_PRESS)
        enterSet(FakeExercises.BENCH_PRESS, 1, 5, "105")
        saveWorkout()
        assertEquals(1, answering.saveCalls, "the failed save is counted")
        assertEquals(0, answering.created.size)
    }
}

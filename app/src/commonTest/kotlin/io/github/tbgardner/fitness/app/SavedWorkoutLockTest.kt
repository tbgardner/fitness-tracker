@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.workouts.LogWorkoutScreen
import io.github.tbgardner.fitness.app.workouts.WorkoutKeeper
import io.github.tbgardner.fitness.app.workouts.WorkoutServer
import io.github.tbgardner.fitness.app.workouts.content
import io.github.tbgardner.fitness.app.workouts.savedWorkoutDraft
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * An opened saved workout while the keeper runs a save (ARCH-005 D-6, Q-1): it can be read and not changed, and its fields are
 * enabled again when the save has ended. Not a case of the Test design.
 */
class SavedWorkoutLockTest {
    private val now = Instant.parse("2026-12-25T18:05:00Z")
    private val clock = object : Clock {
        override fun now() = now
    }
    private val zone = TimeZone.UTC

    private val workout = PerformedAt(LocalDateTime.parse("2026-12-08T17:00"), UtcOffset(hours = 0)).let {
        WorkoutDto(
            "00000000-0000-4000-8000-000000000108",
            it,
            it.localDate,
            listOf(WorkoutExerciseDto("back-squat", listOf(SetDto(5, 100.0)), "Back Squat", MuscleGroup.LEGS)),
            now,
            now,
        )
    }

    private val client = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        engine = MockEngine { respondError(HttpStatusCode.InternalServerError) },
    )

    @Test
    fun theFieldsOfAnOpenedSavedWorkoutAreDisabledWhileASaveRunsAndEnabledWhenItHasEnded() = runComposeUiTest {
        val answer = CompletableDeferred<WorkoutDto>()
        val keeper = WorkoutKeeper(
            "u1",
            InMemoryDraftStore(),
            object : WorkoutServer {
                override suspend fun create(input: CreateWorkoutInputDto): WorkoutDto = error("not expected")

                override suspend fun update(id: String, input: WorkoutInputDto): WorkoutDto = answer.await()

                override suspend fun get(id: String): WorkoutDto = error("not expected")
            },
        )
        setContent {
            ProvideAppTime(clock, zone) { Column { LogWorkoutScreen(client, onSaved = {}, existing = workout, keeper = keeper) } }
        }
        val reps = hasContentDescription("Back Squat set 1 reps") or hasText("Back Squat set 1 reps")
        val dateTime = hasContentDescription("Date and time") or hasText("Date and time")
        waitForIdle()
        onNode(reps).assertIsEnabled()
        onNode(dateTime).assertIsEnabled()

        // A save of changes to another saved workout runs: this one can be read, not changed.
        val other = workout.copy(id = "00000000-0000-4000-8000-000000000110")
        val changed = savedWorkoutDraft(other, now, zone).also { it.exercises.single().sets.single().weight = "105" }
        keeper.saveEdit(changed, savedWorkoutDraft(other, now, zone).content())
        waitForIdle()
        onNode(reps).assertIsNotEnabled()
        onNode(dateTime).assertIsNotEnabled()

        // The save ended: the fields can be changed again.
        answer.complete(other)
        waitForIdle()
        onNode(reps).assertIsEnabled()
        onNode(dateTime).assertIsEnabled()
    }
}

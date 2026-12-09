package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PATH = "/exercises/{exerciseId}/previous-performance"

// PLAN-001/TASK-40: the contract test of getPreviousPerformance. What the Lambda answers is checked against
// DES-001.openapi.yaml: the operation's route, its declared status codes and their schemas.
class PreviousPerformanceContractTest {
    private val document: JsonNode = openApiDocument()
    private val operation: JsonNode = document.path("paths").path(PATH).path("get")

    private fun ApiHandler.previous(
        exerciseId: String = "back-squat",
        before: String? = "2026-03-08T10:00:00+02:00",
        excludeWorkoutId: String? = null,
    ): Answer {
        val query = listOfNotNull(before?.let { "before" to it }, excludeWorkoutId?.let { "excludeWorkoutId" to it }).toMap()
        val path = mapOf("exerciseId" to exerciseId)
        return call(event(routeKey = "GET $PATH", pathParameters = path, queryParameters = query.ifEmpty { null }))
    }

    private fun ApiHandler.log(performedAt: String, reps: Int): String {
        val body =
            """{"performedAt":"$performedAt","exercises":[{"exerciseId":"back-squat","sets":[{"reps":$reps,"weightKg":100}]}]}"""
        val answer = call(event(routeKey = "POST /workouts", body = body))
        return ApiJson.decodeFromString(WorkoutDto.serializer(), answer.body).id
    }

    private fun resultOf(answer: Answer) = ApiJson.decodeFromString(PreviousPerformanceResultDto.serializer(), answer.body)

    @Test
    fun theRouterServesTheContractsOperationOnItsRoute() {
        assertEquals("getPreviousPerformance", operation.path("operationId").asText())

        assertTrue(""""operation":"getPreviousPerformance"""" in handler().previous().log)
    }

    @Test
    fun aPreviousPerformanceMatchesTheSchemaOfStatus200() {
        val handler = handler()
        val first = handler.log("2026-03-01T10:00:00+02:00", reps = 5)
        val edited = handler.log("2026-03-08T10:00:00+02:00", reps = 8)

        // The edited workout's new time is later than its stored one, so only `excludeWorkoutId` keeps it out.
        val answer = handler.previous(before = "2026-03-09T10:00:00+02:00", excludeWorkoutId = edited)

        assertEquals(200, answer.status)
        document.assertMatchesResponse(operation, "200", answer)
        val previous = checkNotNull(resultOf(answer).previous)
        assertEquals(first, previous.workoutId)
        assertEquals("2026-03-01T10:00:00+02:00", previous.performedAt.toString())
        assertEquals(listOf(SetDto(5, 100.0)), previous.sets)
    }

    @Test
    fun noPreviousPerformanceIsAnExplicitNullThatMatchesTheSchemaOfStatus200() {
        val answer = handler().previous()

        assertEquals(200, answer.status)
        assertEquals("""{"previous":null}""", answer.body)
        document.assertMatchesResponse(operation, "200", answer)
        assertNull(resultOf(answer).previous)
    }

    @Test
    fun anExerciseTheCallerCantSeeMatchesTheSchemaOfStatus404() {
        val profiles = InMemoryProfileStore()
        val exercises = InMemoryExerciseStore(profiles)
        val theirs = "00000000-0000-4000-8000-0000000000e1"
        exercises.items["another-user"] =
            mutableListOf(Exercise(theirs, "Landmine Press", MuscleGroup.SHOULDERS, null, ExerciseSource.CUSTOM))

        for (id in listOf(theirs, "no-such-exercise")) {
            val answer = handler(store = profiles, exercises = exercises).previous(exerciseId = id)

            assertEquals(404, answer.status, id)
            assertTrue(""""code":"NOT_FOUND"""" in answer.body, answer.body)
            document.assertMatchesResponse(operation, "404", answer)
        }
    }

    @Test
    fun theCallersOwnCustomExerciseIsFound() {
        val profiles = InMemoryProfileStore()
        val exercises = InMemoryExerciseStore(profiles)
        val own = "00000000-0000-4000-8000-0000000000e2"
        exercises.items[USER_ID] = mutableListOf(Exercise(own, "Landmine Press", MuscleGroup.SHOULDERS, null, ExerciseSource.CUSTOM))

        val answer = handler(store = profiles, exercises = exercises).previous(exerciseId = own)

        assertEquals(200, answer.status)
    }

    // Q-TASK-40-1: the contract declares no answer for these.
    @Test
    fun aMissingOrUnreadableBeforeIsAnUnexpectedFailure() {
        for (before in listOf(null, "8 March", "2026-03-08T10:00:00")) {
            assertEquals(500, handler().previous(before = before).status, "before $before")
        }
    }
}

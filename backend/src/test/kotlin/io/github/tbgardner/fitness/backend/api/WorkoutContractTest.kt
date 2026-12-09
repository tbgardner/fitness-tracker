package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-36: the contract tests of createWorkout and getWorkout. What the Lambda answers is checked against
// DES-001.openapi.yaml: the operations' routes, their declared status codes, their schemas and the error codes.
class WorkoutContractTest {
    private val document: JsonNode = openApiDocument()
    private val create: JsonNode = document.path("paths").path("/workouts").path("post")
    private val list: JsonNode = document.path("paths").path("/workouts").path("get")
    private val get: JsonNode = document.path("paths").path("/workouts/{workoutId}").path("get")
    private val update: JsonNode = document.path("paths").path("/workouts/{workoutId}").path("put")
    private val delete: JsonNode = document.path("paths").path("/workouts/{workoutId}").path("delete")

    private val workout =
        """{"performedAt":"2026-11-19T18:30:00+02:00","exercises":[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":100}]}]}"""

    private fun ApiHandler.create(body: String?) = call(event(routeKey = "POST /workouts", body = body))

    private fun ApiHandler.get(id: String) = call(event(routeKey = "GET /workouts/{workoutId}", pathParameters = mapOf("workoutId" to id)))

    private fun idOf(answer: Answer) = ApiJson.decodeFromString(WorkoutDto.serializer(), answer.body).id

    @Test
    fun theListMatchesTheSchemaOfStatus200AndTheRejectedRangeThatOfStatus422() {
        assertEquals("listWorkouts", list.path("operationId").asText())
        val handler = handler()
        handler.create(workout)
        fun query(from: String, to: String) =
            handler.call(event(routeKey = "GET /workouts", queryParameters = mapOf("from" to from, "to" to to)))

        val answer = query("2026-11-01", "2026-11-30")
        assertEquals(200, answer.status)
        assertTrue(""""localDate":"2026-11-19"""" in answer.body)
        document.assertMatchesResponse(list, "200", answer)

        val rejected = query("2026-11-30", "2026-11-01")
        assertEquals(422, rejected.status)
        document.assertMatchesResponse(list, "422", rejected)
    }

    @Test
    fun theRouterServesTheContractsOperationsOnTheirRoutes() {
        assertEquals("createWorkout", create.path("operationId").asText())
        assertEquals("getWorkout", get.path("operationId").asText())

        assertTrue(""""operation":"createWorkout"""" in handler().create(workout).log)
        assertTrue(""""operation":"getWorkout"""" in handler().get("unknown").log)
    }

    @Test
    fun theCreatedWorkoutMatchesTheSchemaOfStatus201() {
        document.assertMatchesSchema(create.at("/requestBody/content/application~1json/schema"), workout)

        val answer = handler().create(workout)

        assertEquals(201, answer.status)
        document.assertMatchesResponse(create, "201", answer)
    }

    @Test
    fun theWorkoutMatchesTheSchemaOfStatus200() {
        val handler = handler()
        val id = idOf(handler.create(workout))

        val answer = handler.get(id)

        assertEquals(200, answer.status)
        document.assertMatchesResponse(get, "200", answer)
    }

    @Test
    fun anUnknownWorkoutMatchesTheSchemaOfStatus404() {
        val answer = handler().get("00000000-0000-4000-8000-000000000099")

        assertEquals(404, answer.status)
        document.assertMatchesResponse(get, "404", answer)
    }

    @Test
    fun aDeletedAccountMatchesTheSchemaOfStatus404() {
        val answer = handler(accounts = FakeAccounts(mutableMapOf())).create(workout)

        assertEquals(404, answer.status)
        document.assertMatchesResponse(create, "404", answer)
    }

    @Test
    fun aRejectedInputMatchesTheSchemaOfStatus422() {
        fun body(exercises: String, performedAt: String = "2026-11-19T18:30:00+02:00") =
            """{"performedAt":"$performedAt","exercises":$exercises}"""
        val set = """{"reps":5,"weightKg":100}"""
        val squat = """{"exerciseId":"back-squat","sets":[$set]}"""
        val bodies =
            mapOf(
                null to "VALIDATION_ERROR",
                "not json" to "VALIDATION_ERROR",
                "{}" to "VALIDATION_ERROR",
                body("[$squat]", performedAt = "19 November") to "VALIDATION_ERROR",
                body("[$squat]", performedAt = "2026-11-19T18:30:00") to "VALIDATION_ERROR",
                body("[$squat]", performedAt = "2026-12-08T08:00:00Z") to "FUTURE_DATE",
                body("[]") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"back-squat","sets":[]}]""") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"back-squat","sets":[{"reps":7.5,"weightKg":100}]}]""") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"back-squat","sets":[{"reps":101,"weightKg":100}]}]""") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":0}]}]""") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":1e400}]}]""") to "VALIDATION_ERROR",
                body("""[{"exerciseId":"no-such-exercise","sets":[$set]}]""") to "VALIDATION_ERROR",
                body("[$squat,$squat]") to "DUPLICATE_EXERCISE",
            )

        for ((body, code) in bodies) {
            val answer = handler().create(body)

            assertEquals(422, answer.status, "body $body")
            assertTrue(""""code":"$code"""" in answer.body, "body $body: ${answer.body}")
            document.assertMatchesResponse(create, "422", answer)
        }
    }

    private val unknownId = "00000000-0000-4000-8000-000000000099"

    private fun ApiHandler.update(id: String, body: String?) =
        call(event(routeKey = "PUT /workouts/{workoutId}", body = body, pathParameters = mapOf("workoutId" to id)))

    private fun ApiHandler.delete(id: String) =
        call(event(routeKey = "DELETE /workouts/{workoutId}", pathParameters = mapOf("workoutId" to id)))

    // PLAN-001/TASK-44: updateWorkout and deleteWorkout.
    @Test
    fun theRouterServesUpdateAndDeleteOnTheirRoutes() {
        assertEquals("updateWorkout", update.path("operationId").asText())
        assertEquals("deleteWorkout", delete.path("operationId").asText())

        assertTrue(""""operation":"updateWorkout"""" in handler().update(unknownId, workout).log)
        assertTrue(""""operation":"deleteWorkout"""" in handler().delete(unknownId).log)
    }

    @Test
    fun theUpdatedWorkoutMatchesTheSchemaOfStatus200() {
        document.assertMatchesSchema(update.at("/requestBody/content/application~1json/schema"), workout)
        val handler = handler()
        val id = idOf(handler.create(workout))

        val answer = handler.update(id, workout.replace("100", "102.5"))

        assertEquals(200, answer.status)
        document.assertMatchesResponse(update, "200", answer)
    }

    @Test
    fun theDeletionAnswersStatus204WithoutABody() {
        val handler = handler()
        val id = idOf(handler.create(workout))

        val answer = handler.delete(id)

        assertTrue("204" in delete.path("responses").fieldNames().asSequence().toList())
        assertEquals(204, answer.status)
        assertEquals("", answer.body)
    }

    @Test
    fun anUnknownWorkoutMatchesTheSchemaOfStatus404ForUpdateAndDelete() {
        val updated = handler().update(unknownId, workout)
        val deleted = handler().delete(unknownId)

        assertEquals(404, updated.status)
        assertEquals(404, deleted.status)
        document.assertMatchesResponse(update, "404", updated)
        document.assertMatchesResponse(delete, "404", deleted)
    }

    @Test
    fun aRejectedUpdateMatchesTheSchemaOfStatus422() {
        val handler = handler()
        val id = idOf(handler.create(workout))
        val future = workout.replace("2026-11-19T18:30:00+02:00", "2026-12-08T08:00:00Z")

        for (body in listOf(null, "not json", "{}", future, workout.replace("back-squat", "no-such-exercise"))) {
            val answer = handler.update(id, body)

            assertEquals(422, answer.status, "body $body")
            document.assertMatchesResponse(update, "422", answer)
        }
    }
}

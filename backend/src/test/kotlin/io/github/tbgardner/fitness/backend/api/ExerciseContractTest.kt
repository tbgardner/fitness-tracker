package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-31: the contract tests of listExercises and createExercise. What the Lambda answers is checked against
// DES-001.openapi.yaml: the operations' routes, their declared status codes, their schemas and the error codes.
class ExerciseContractTest {
    private val document: JsonNode = openApiDocument()
    private val list: JsonNode = document.path("paths").path("/exercises").path("get")
    private val create: JsonNode = document.path("paths").path("/exercises").path("post")

    private val landminePress = """{"name":"Landmine Press","mainMuscleGroup":"shoulders","secondaryMuscleGroup":"arms"}"""

    private fun ApiHandler.list() = call(event(routeKey = "GET /exercises"))

    private fun ApiHandler.create(body: String?) = call(event(routeKey = "POST /exercises", body = body))

    @Test
    fun theRouterServesTheContractsOperationsOnTheirRoutes() {
        assertEquals("listExercises", list.path("operationId").asText())
        assertEquals("createExercise", create.path("operationId").asText())

        assertTrue(""""operation":"listExercises"""" in handler().list().log)
        assertTrue(""""operation":"createExercise"""" in handler().create(landminePress).log)
    }

    @Test
    fun theExercisesMatchTheSchemaOfStatus200() {
        val handler = handler()
        handler.create(landminePress)
        handler.create("""{"name":"Sled Push","mainMuscleGroup":"legs","secondaryMuscleGroup":null}""")

        val answer = handler.list()

        assertEquals(200, answer.status)
        document.assertMatchesResponse(list, "200", answer)
    }

    @Test
    fun listExercisesGivesNoRest() {
        assertTrue("rest" !in handler().list().body.orEmpty())
    }

    @Test
    fun theCreatedExerciseMatchesTheSchemaOfStatus201() {
        document.assertMatchesSchema(create.at("/requestBody/content/application~1json/schema"), landminePress)

        val answer = handler().create(landminePress)

        assertEquals(201, answer.status)
        document.assertMatchesResponse(create, "201", answer)
    }

    @Test
    fun aPropertyTheSchemaDoesNotNameIsIgnored() {
        val body = """{"name":"Sled Push","mainMuscleGroup":"legs","source":"catalogue","note":{"a":[1]}}"""
        document.assertMatchesSchema(create.at("/requestBody/content/application~1json/schema"), body)

        val answer = handler().create(body)

        assertEquals(201, answer.status)
        assertTrue(""""source":"custom"""" in answer.body)
        document.assertMatchesResponse(create, "201", answer)
    }

    @Test
    fun aDeletedAccountMatchesTheSchemaOfStatus404() {
        val answer = handler(accounts = FakeAccounts(mutableMapOf())).create(landminePress)

        assertEquals(404, answer.status)
        document.assertMatchesResponse(create, "404", answer)
    }

    @Test
    fun aTakenNameMatchesTheSchemaOfStatus409() {
        val answer = handler().create("""{"name":"Barbell Bench Press","mainMuscleGroup":"chest"}""")

        assertEquals(409, answer.status)
        assertTrue(""""code":"DUPLICATE_NAME"""" in answer.body)
        document.assertMatchesResponse(create, "409", answer)
    }

    @Test
    fun aRejectedInputMatchesTheSchemaOfStatus422() {
        val bodies =
            listOf(
                null,
                "not json",
                "{}",
                """{"name":"Sled Push"}""",
                """{"name":null,"mainMuscleGroup":"legs"}""",
                """{"name":5,"mainMuscleGroup":"legs"}""",
                """{"name":"Sled Push","mainMuscleGroup":"neck"}""",
                """{"name":"","mainMuscleGroup":"legs"}""",
                """{"name":"${"a".repeat(61)}","mainMuscleGroup":"legs"}""",
                """{"name":"Sled Push","mainMuscleGroup":"legs","secondaryMuscleGroup":"legs"}""",
            )

        for (body in bodies) {
            val answer = handler().create(body)

            assertEquals(422, answer.status, "body $body")
            assertTrue(""""code":"VALIDATION_ERROR"""" in answer.body, "body $body")
            document.assertMatchesResponse(create, "422", answer)
        }
    }
}

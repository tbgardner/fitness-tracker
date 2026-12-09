package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-43: the contract test of listPersonalRecords. What the Lambda answers is checked against
// DES-001.openapi.yaml: the operation's route and the schema of its status 200.
class PersonalRecordsContractTest {
    private val document: JsonNode = openApiDocument()
    private val operation: JsonNode = document.path("paths").path("/personal-records").path("get")

    private fun ApiHandler.records() = call(event(routeKey = "GET /personal-records"))

    @Test
    fun theRouterServesTheContractsOperationOnItsRoute() {
        assertEquals("listPersonalRecords", operation.path("operationId").asText())

        assertTrue(""""operation":"listPersonalRecords"""" in handler().records().log)
    }

    @Test
    fun theListMatchesTheSchemaOfStatus200() {
        val handler = handler()
        val body =
            """{"performedAt":"2026-03-01T10:00:00+02:00","exercises":[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":120}]}]}"""
        assertEquals(201, handler.call(event(routeKey = "POST /workouts", body = body)).status)

        val answer = handler.records()

        assertEquals(200, answer.status)
        assertTrue(""""exerciseName":"Back Squat"""" in answer.body, answer.body)
        document.assertMatchesResponse(operation, "200", answer)
    }

    @Test
    fun anEmptyListMatchesTheSchemaOfStatus200() {
        val answer = handler().records()

        assertEquals("[]", answer.body)
        document.assertMatchesResponse(operation, "200", answer)
    }
}

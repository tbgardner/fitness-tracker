package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.backend.profile.Account
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-28, moved to the merged contract by PLAN-004/TASK-18 (ARCH-004 D-4): the contract test of getProfile. What the
// Lambda answers is checked against the merged document (the product's contract with ARCH-004.openapi.yaml): the
// operation's route, its declared status codes, their schemas and the error code.
class GetProfileContractTest {
    private val document: JsonNode = mergedOpenApiDocument()
    private val operation: JsonNode = document.path("paths").path("/profile").path("get")

    @Test
    fun theRouterServesTheContractsOperationOnItsRoute() {
        assertEquals("getProfile", operation.path("operationId").asText())

        val answer = handler().call(event(routeKey = "GET /profile"))

        assertEquals(200, answer.status)
        assertTrue(""""operation":"getProfile"""" in answer.log)
    }

    @Test
    fun theProfileMatchesTheSchemaOfStatus200() {
        val answer = handler().call()

        assertEquals(200, answer.status)
        assertMatchesResponse("200", answer)
    }

    @Test
    fun anUnknownAccountMatchesTheSchemaOfStatus404() {
        val answer = handler(accounts = FakeAccounts(mutableMapOf())).call()

        assertEquals(404, answer.status)
        assertMatchesResponse("404", answer)
    }

    @Test
    fun anAccountThatHasNotAcceptedTheNoticeMatchesTheSchemaOfStatus403() {
        val accounts = FakeAccounts(mutableMapOf(USER_ID to Account(true, EMAIL, null, SIGNED_UP_AT)))

        val answer = handler(accounts = accounts).call()

        assertEquals(403, answer.status)
        assertMatchesResponse("403", answer)
        assertEquals("PRIVACY_NOTICE_REQUIRED", Json.parseToJsonElement(answer.body).jsonObject.getValue("code").jsonPrimitive.content)
    }

    @Test
    fun theFunctionNeverAnswers401AndRunsNothingWithoutAnAccessToken() {
        val notAccessTokens =
            listOf(
                null,
                emptyMap(),
                ACCESS_CLAIMS - "sub",
                ACCESS_CLAIMS - "username",
                ACCESS_CLAIMS + ("token_use" to "id"),
            )

        for (claims in notAccessTokens) {
            val store = InMemoryProfileStore()
            val accounts = FakeAccounts()

            val answer = handler(store, accounts).call(event(claims))

            // 401 is the gateway's alone (DES-001 §6).
            assertEquals(500, answer.status, "claims $claims")
            assertTrue(accounts.asked.isEmpty() && store.items.isEmpty(), "claims $claims")
        }
    }

    private fun assertMatchesResponse(status: String, answer: Answer) = document.assertMatchesResponse(operation, status, answer)
}

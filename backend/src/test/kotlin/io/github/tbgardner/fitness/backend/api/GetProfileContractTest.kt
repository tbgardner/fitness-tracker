package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SchemaValidatorsConfig
import com.networknt.schema.SpecVersion
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-28: the contract test of getProfile. What the Lambda answers is checked against DES-001.openapi.yaml: the
// operation's route, its declared status codes, their schemas and the error code.
class GetProfileContractTest {
    private val document: JsonNode = ObjectMapper(YAMLFactory()).readTree(File(checkNotNull(System.getProperty("fitness.openapi"))))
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

    private fun assertMatchesResponse(status: String, answer: Answer) {
        var response = operation.path("responses").path(status)
        val ref = response.path("\$ref").asText("")
        if (ref.isNotEmpty()) response = document.at(ref.removePrefix("#"))
        val declared = response.path("content").path("application/json").path("schema")
        assertTrue(!declared.isMissingNode, "the contract declares no JSON body for status $status")

        // The declared schema as it is (a `$ref` or an inline one), carrying the document's components so every `$ref` resolves.
        val schema = declared.deepCopy<ObjectNode>().apply { set<JsonNode>("components", document.path("components")) }
        val config = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build()
        val messages =
            JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(schema, config)
                .validate(ObjectMapper().readTree(answer.body))
        assertTrue(messages.isEmpty(), "${answer.body}: ${messages.joinToString { it.message }}")
        assertEquals("""{"content-type":"application/json"}""", answer.raw.getValue("headers").toString())
    }
}

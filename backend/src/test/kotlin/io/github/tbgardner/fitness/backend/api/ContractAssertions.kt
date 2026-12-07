package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SchemaValidatorsConfig
import com.networknt.schema.SpecVersion
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

fun openApiDocument(): JsonNode = ObjectMapper(YAMLFactory()).readTree(File(checkNotNull(System.getProperty("fitness.openapi"))))

/** Fails unless [operation] declares [status] and the [answer]'s body matches the schema it declares for it. */
fun JsonNode.assertMatchesResponse(operation: JsonNode, status: String, answer: Answer) {
    var response = operation.path("responses").path(status)
    val ref = response.path("\$ref").asText("")
    if (ref.isNotEmpty()) response = at(ref.removePrefix("#"))
    val declared = response.path("content").path("application/json").path("schema")
    assertTrue(!declared.isMissingNode, "the contract declares no JSON body for status $status")
    assertMatchesSchema(declared, answer.body)
    assertEquals("""{"content-type":"application/json"}""", answer.raw.getValue("headers").toString())
}

/** The declared schema as it is (a `$ref` or an inline one), carrying the document's components so every `$ref` resolves. */
fun JsonNode.assertMatchesSchema(declared: JsonNode, body: String) {
    val schema = declared.deepCopy<ObjectNode>().apply { set<JsonNode>("components", this@assertMatchesSchema.path("components")) }
    val config = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build()
    val messages =
        JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(schema, config).validate(ObjectMapper().readTree(body))
    assertTrue(messages.isEmpty(), "$body: ${messages.joinToString { it.message }}")
}

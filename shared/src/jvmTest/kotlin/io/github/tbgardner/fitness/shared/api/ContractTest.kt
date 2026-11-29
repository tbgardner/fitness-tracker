package io.github.tbgardner.fitness.shared.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SchemaValidatorsConfig
import com.networknt.schema.SpecVersion
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.elementNames
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Contract tests for SPEC-001/NFR-9 (PLAN-001/TASK-5): every schema in DES-001.openapi.yaml#/components/schemas has a model,
 * the model has exactly the schema's properties and required properties, and every sample serialised by the model
 * validates against the schema in the approved OpenAPI document (JSON Schema 2020-12, formats asserted).
 */
class ContractTest {
    private val document: JsonNode = ObjectMapper(YAMLFactory()).readTree(openApiDocument())
    private val schemas: JsonNode = document.path("components").path("schemas")
    private val jsonReader = ObjectMapper()
    private val schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
    private val validatorConfig = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build()

    @Test
    fun everySchemaHasAModelWithSamples() {
        val schemaNames = schemas.fieldNames().asSequence().toSortedSet()
        assertTrue(schemaNames.isNotEmpty(), "no schemas found in the OpenAPI document")
        assertEquals(schemaNames, ApiSamples.bySchema.keys.toSortedSet())
        ApiSamples.bySchema.forEach { (name, samples) -> assertTrue(samples.isNotEmpty(), "$name has no sample") }
    }

    @Test
    fun everySampleValidatesAgainstItsSchema() {
        val failures = mutableListOf<String>()
        for ((name, samples) in ApiSamples.bySchema) {
            val schema = schemaFactory.getSchema(schemaFor(name), validatorConfig)
            for (sample in samples) {
                val encoded = sample.encode()
                val messages = schema.validate(jsonReader.readTree(encoded))
                if (messages.isNotEmpty()) failures += "$name $encoded: ${messages.joinToString { it.message }}"
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun everyModelHasExactlyTheSchemaProperties() {
        val failures = mutableListOf<String>()
        for ((name, samples) in ApiSamples.bySchema) {
            val descriptor = samples.first().serializer.descriptor
            val schema = schemas.path(name)
            if (descriptor.kind == SerialKind.ENUM) {
                val expected = schema.path("enum").map { it.asText() }
                val actual = descriptor.elementNames.toList()
                if (actual != expected) failures += "$name: values $actual != $expected"
                continue
            }
            val properties = declaredProperties(schema)
            val required = requiredProperties(schema)
            val modelProperties = descriptor.elementNames.toSet()
            val modelRequired = descriptor.requiredElementNames()
            if (modelProperties != properties) failures += "$name: properties $modelProperties != $properties"
            if (modelRequired != required) failures += "$name: required $modelRequired != $required"
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun nestedEnumsMatchTheSchema() {
        assertEquals(
            schemas.path("Error").path("properties").path("code").path("enum").map { it.asText() },
            ErrorCode.serializer().descriptor.elementNames.toList(),
        )
        assertEquals(
            schemas.path("Exercise").path("properties").path("source").path("enum").map { it.asText() },
            ExerciseSource.serializer().descriptor.elementNames.toList(),
        )
    }

    /** A schema `{"$ref": "#/components/schemas/<name>"}` carrying the document's schemas, so every `$ref` in them resolves. */
    private fun schemaFor(name: String): JsonNode =
        JsonNodeFactory.instance.objectNode().apply {
            put("\$ref", "#/components/schemas/$name")
            putObject("components").set<JsonNode>("schemas", schemas)
        }

    private fun resolve(schema: JsonNode): JsonNode {
        val ref = schema.path("\$ref").asText("")
        return if (ref.startsWith(SCHEMA_REF)) schemas.path(ref.removePrefix(SCHEMA_REF)) else schema
    }

    /** Property names of an object schema, including those of its `allOf` parts. */
    private fun declaredProperties(schema: JsonNode): Set<String> {
        val resolved = resolve(schema)
        return resolved.path("properties").fieldNames().asSequence().toSet() + resolved.path("allOf").flatMap { declaredProperties(it) }
    }

    /** Required property names of an object schema, including those of its `allOf` parts. */
    private fun requiredProperties(schema: JsonNode): Set<String> {
        val resolved = resolve(schema)
        return resolved.path("required").map { it.asText() }.toSet() + resolved.path("allOf").flatMap { requiredProperties(it) }
    }

    /** Properties without a default value: kotlinx.serialization always writes and requires them. */
    private fun SerialDescriptor.requiredElementNames(): Set<String> =
        (0 until elementsCount).filterNot { isElementOptional(it) }.map { getElementName(it) }.toSet()

    private fun openApiDocument(): File {
        val path = System.getProperty("fitness.openapi") ?: error("system property fitness.openapi is not set (shared/build.gradle.kts)")
        return File(path).also { check(it.isFile) { "OpenAPI document not found: $path" } }
    }

    private companion object {
        const val SCHEMA_REF = "#/components/schemas/"
    }
}

package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import java.io.File

/**
 * PLAN-004/TASK-15: the product's contract with the delta of ARCH-004 §6 merged over it. An operation of the delta replaces the
 * product's operation with the same path and method; the other operations keep their definitions. Components of the delta
 * (schemas, responses, security schemes) replace those of the same name and add the new ones. The delta's info, servers and security win.
 * Read through the system properties fitness.openapi, fitness.openapi.arch004 and, for ARCH-005, fitness.openapi.arch005 (set in the module's build file).
 */
fun mergedOpenApiDocument(): JsonNode =
    mergeOpenApi(readYaml(requiredFile("fitness.openapi")), readYaml(requiredFile("fitness.openapi.arch004")))

/**
 * PLAN-005/TASK-2: [mergedOpenApiDocument] with the delta of ARCH-005 §6 merged last. No code reads it yet: each contract test
 * moves from [mergedOpenApiDocument] to this one in the task that changes its code (PLAN-005/TASK-9, TASK-12, TASK-13).
 */
fun mergedOpenApiDocumentWithArch005(): JsonNode = mergeOpenApi(mergedOpenApiDocument(), readYaml(requiredFile("fitness.openapi.arch005")))

/** PLAN-006/TASK-1: [mergedOpenApiDocumentWithArch005] with the delta of ARCH-006 §6 merged last. No code reads it yet (fitness.openapi.arch006). */
fun mergedOpenApiDocumentWithArch006(): JsonNode =
    mergeOpenApi(mergedOpenApiDocumentWithArch005(), readYaml(requiredFile("fitness.openapi.arch006")))

/** [base] with [delta] merged over it; neither argument is changed. */
fun mergeOpenApi(base: JsonNode, delta: JsonNode): JsonNode {
    val merged = base.deepCopy<ObjectNode>()
    for (key in listOf("info", "servers", "security")) delta.get(key)?.let { merged.set<JsonNode>(key, it.deepCopy()) }
    val paths = merged.withObjectProperty("paths")
    delta.path("paths").fields().forEach { (path, operations) ->
        val target = paths.withObjectProperty(path)
        operations.fields().forEach { (method, operation) -> target.set<JsonNode>(method, operation.deepCopy()) }
    }
    val components = merged.withObjectProperty("components")
    delta.path("components").fields().forEach { (kind, entries) ->
        val target = components.withObjectProperty(kind)
        entries.fields().forEach { (name, definition) -> target.set<JsonNode>(name, definition.deepCopy()) }
    }
    return merged
}

private fun ObjectNode.withObjectProperty(name: String): ObjectNode = (get(name) as? ObjectNode) ?: putObject(name)

private fun readYaml(file: File): JsonNode = ObjectMapper(YAMLFactory()).readTree(file)

private fun requiredFile(property: String): File {
    val path = System.getProperty(property) ?: error("system property $property is not set (the module's build.gradle.kts)")
    return File(path).also { check(it.isFile) { "OpenAPI document not found: $path" } }
}

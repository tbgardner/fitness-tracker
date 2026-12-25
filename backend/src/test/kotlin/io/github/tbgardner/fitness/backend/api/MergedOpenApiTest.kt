package io.github.tbgardner.fitness.backend.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** PLAN-004/TASK-15: the loader of the merged document (ARCH-004 §6). */
class MergedOpenApiTest {
    private val product = com.fasterxml.jackson.databind.ObjectMapper(com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
        .readTree(java.io.File(checkNotNull(System.getProperty("fitness.openapi"))))
    private val merged = mergedOpenApiDocument()

    @Test
    fun operationOfTheDeltaReplacesTheProductOne() {
        val operation = merged.path("paths").path("/profile/deletion").path("post")
        assertEquals("requestAccountDeletion", operation.path("operationId").asText())
        assertEquals(
            "AccountDeletionRequest",
            operation.path("requestBody").path("content").path("application/json").path("schema")
                .path("\$ref").asText().substringAfterLast('/'),
        )
        assertTrue(merged.path("components").path("schemas").path("AccountDeletionRequest").path("properties").has("confirmation"))
        assertTrue(merged.path("paths").path("/profile/privacy-notice").has("put"))
    }

    @Test
    fun untouchedOperationKeepsItsDefinition() {
        val untouched = product.path("paths").fields().asSequence()
            .first { it.key !in setOf("/profile", "/profile/deletion", "/profile/privacy-notice") }
        assertEquals(untouched.value, merged.path("paths").path(untouched.key))
    }
}

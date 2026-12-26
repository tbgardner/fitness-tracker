package io.github.tbgardner.fitness.backend.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** PLAN-004/TASK-15: the loader of the merged document (ARCH-004 §6). */
class MergedOpenApiTest {
    private val product = com.fasterxml.jackson.databind.ObjectMapper(com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
        .readTree(java.io.File(checkNotNull(System.getProperty("fitness.openapi"))))
    private val delta = com.fasterxml.jackson.databind.ObjectMapper(com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
        .readTree(java.io.File(checkNotNull(System.getProperty("fitness.openapi.arch004"))))
    private val merged = mergedOpenApiDocument()

    @Test
    fun operationOfTheDeltaReplacesTheProductOne() {
        val before = product.path("paths").path("/profile/deletion").path("post")
        val fromDelta = delta.path("paths").path("/profile/deletion").path("post")
        val after = merged.path("paths").path("/profile/deletion").path("post")
        // The two definitions differ, so the equality below shows a replacement and not two equal operations.
        assertTrue(before.path("x-sdlc-covers").any { it.asText() == "CP-001/US-3.AC-2" })
        assertTrue(before.path("responses").path("202").path("content").isMissingNode)
        assertNotEquals(before, fromDelta)
        assertEquals(fromDelta, after)
        assertTrue(after.path("x-sdlc-covers").any { it.asText() == "CP-004/US-6.AC-1" })
        assertTrue(after.path("x-sdlc-covers").none { it.asText().startsWith("CP-001/") })
        assertTrue(!after.path("responses").path("202").path("content").isMissingNode)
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

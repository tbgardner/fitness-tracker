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
    private val mergedAll = mergedOpenApiDocumentWithArch005()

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

    @Test
    fun arch005DeltaIsMergedLastAndKeepsArch004() {
        val schemas = mergedAll.path("components").path("schemas")
        assertTrue(!schemas.path("CreateWorkoutInput").isMissingNode)
        assertEquals(
            "CreateWorkoutInput",
            mergedAll.path("paths").path("/workouts").path("post").path("requestBody")
                .path("content").path("application/json").path("schema").path("\$ref").asText().substringAfterLast('/'),
        )
        assertTrue(schemas.path("Set").path("properties").has("drop"))
        assertTrue(schemas.path("Exercise").path("properties").has("bodyweight"))
        // requestAccountDeletion is still that of ARCH-004, which ARCH-005 doesn't touch.
        val arch004 = com.fasterxml.jackson.databind.ObjectMapper(com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
            .readTree(java.io.File(checkNotNull(System.getProperty("fitness.openapi.arch004"))))
        assertEquals(
            arch004.path("paths").path("/profile/deletion").path("post"),
            mergedAll.path("paths").path("/profile/deletion").path("post"),
        )
        assertEquals("requestAccountDeletion", mergedAll.path("paths").path("/profile/deletion").path("post").path("operationId").asText())
    }

    @Test
    fun arch006DeltaIsMergedLastAndKeepsArch004() {
        val all = mergedOpenApiDocumentWithArch006()
        assertEquals("getRestSettings", all.path("paths").path("/rest-settings").path("get").path("operationId").asText())
        assertTrue(all.path("components").path("schemas").path("Set").path("properties").has("finishedAt"))
        assertTrue(all.path("components").path("schemas").path("Set").path("properties").has("drop"))
        val arch004 = com.fasterxml.jackson.databind.ObjectMapper(com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
            .readTree(java.io.File(checkNotNull(System.getProperty("fitness.openapi.arch004"))))
        assertEquals(
            arch004.path("paths").path("/profile/deletion").path("post"),
            all.path("paths").path("/profile/deletion").path("post"),
        )
        assertEquals("requestAccountDeletion", all.path("paths").path("/profile/deletion").path("post").path("operationId").asText())
    }
}

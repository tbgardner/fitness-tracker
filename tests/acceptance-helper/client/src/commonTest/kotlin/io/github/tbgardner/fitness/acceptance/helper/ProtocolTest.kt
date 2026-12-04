package io.github.tbgardner.fitness.acceptance.helper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ProtocolTest {
    @Test
    fun requestIsOneLineOfJson() {
        val line =
            HelperProtocol.json.encodeToString(
                HelperRequest.serializer(),
                HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = "user+run@example.com", kind = "VERIFY"),
            )
        assertFalse(line.contains('\n'))
        assertEquals(
            HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = "user+run@example.com", kind = "VERIFY"),
            HelperProtocol.json.decodeFromString(HelperRequest.serializer(), line),
        )
    }

    @Test
    fun storedCodeNeverShowsTheCode() {
        assertFalse(StoredCode("123456", "2026-12-04T10:00:00Z").toString().contains("123456"))
    }
}

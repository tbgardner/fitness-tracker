package io.github.tbgardner.fitness.shared.auth.srp

import io.github.tbgardner.fitness.shared.auth.passwordClaimSignature
import io.github.tbgardner.fitness.shared.auth.srpTimestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

/** The SRP maths of D-11 against known values. */
class SrpTest {
    @Test
    fun publicValueKeyAndSignatureMatchTheKnownValues() {
        for (vector in SRP_VECTORS) {
            val exchange = SrpExchange(hexToBytes(vector.privateValue))
            assertEquals(vector.publicValue, exchange.publicValue.trimStart('0'), "${vector.name}: SRP_A")

            val key =
                assertNotNull(
                    exchange.passwordKey(VECTOR_POOL_NAME, VECTOR_USER_ID, vector.password, vector.salt, vector.serverValue),
                    vector.name,
                )
            assertEquals(vector.key, bytesToHex(key), "${vector.name}: the key")
            assertEquals(
                vector.signature,
                passwordClaimSignature(key, VECTOR_POOL_NAME, VECTOR_USER_ID, vector.secretBlock, vector.timestamp),
                "${vector.name}: the signature",
            )
        }
    }

    @Test
    fun aServerValueThatIsZeroModuloThePrimeIsRefused() {
        val exchange = SrpExchange(secureRandomBytes(SRP_PRIVATE_BYTES))
        assertNull(exchange.passwordKey(VECTOR_POOL_NAME, VECTOR_USER_ID, "Lift2026", "0a", "0"))
        assertNull(exchange.passwordKey(VECTOR_POOL_NAME, VECTOR_USER_ID, "Lift2026", "0a", "f".repeat(768)))
    }

    @Test
    fun timestampIsEnglishUtcWithAnUnpaddedDay() {
        assertEquals("Sun Dec 6 09:05:03 UTC 2026", srpTimestamp(Instant.parse("2026-12-06T09:05:03Z")))
        assertEquals("Fri Jan 15 23:00:00 UTC 2027", srpTimestamp(Instant.parse("2027-01-15T23:00:00Z")))
    }
}

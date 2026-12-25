package io.github.tbgardner.fitness.backend.testprovider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// PLAN-004/TASK-4: the signing key is made at first use and kept in the same secret as the access code (ARCH-004 D-8).
class ProviderSecretTest {
    private class MemorySecret(var text: String) : SecretStore {
        var writes = 0

        override fun read() = text

        override fun write(secretString: String) {
            writes++
            text = secretString
        }
    }

    @Test
    fun theFirstUseMakesAKeyKeepsTheAccessCodeAndWritesOnce() {
        val store = MemorySecret("""{"accessCode":"abc"}""")
        val first = ProviderSecret.load(store)
        assertEquals("abc", first.accessCode)
        assertEquals(1, store.writes)
        val fields = Json.parseToJsonElement(store.text).jsonObject
        assertEquals("abc", fields.string("accessCode"))
        assertNotNull(fields.string("signingKey"))

        val second = ProviderSecret.load(store)
        assertEquals(1, store.writes)
        assertEquals(first.signingKey.keyId, second.signingKey.keyId)
    }

    @Test
    fun aTokenSignedBeforeTheKeyWasStoredAndReadAgainStillVerifies() {
        val store = MemorySecret("""{"accessCode":"abc"}""")
        val token = ProviderSecret.load(store).signingKey.sign(kotlinx.serialization.json.buildJsonObject { })
        assertNotNull(ProviderSecret.load(store).signingKey.verify(token))
        assertNull(SigningKey.generate().verify(token))
    }

    @Test
    fun aSecretWithoutAnAccessCodeIsRefused() {
        val store = MemorySecret("{}")
        val failed = runCatching { ProviderSecret.load(store) }
        assertTrue(failed.isFailure)
    }

    @Test
    fun theSecretShowsNoFieldInItsTextForm() {
        val secret = ProviderSecret.load(MemorySecret("""{"accessCode":"abc-very-secret"}"""))
        assertFalse(secret.toString().contains("abc-very-secret"))
    }
}

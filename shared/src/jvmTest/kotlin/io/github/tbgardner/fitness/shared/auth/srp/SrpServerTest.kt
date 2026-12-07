package io.github.tbgardner.fitness.shared.auth.srp

import io.github.tbgardner.fitness.shared.auth.passwordClaimSignature
import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The client's claim against the server side of SRP, computed with the JDK, for random exchanges. */
class SrpServerTest {
    private val vector = SRP_VECTORS.first()
    private val g = BigInteger.TWO

    // The 3072-bit group of RFC 5054 (the prime of RFC 3526).
    private val prime = BigInteger(
        "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DD" +
            "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED" +
            "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF0598DA48361C55D39A69163FA8FD24CF5F" +
            "83655D23DCA3AD961C62F356208552BB9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B" +
            "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF6955817183995497CEA956AE515D2261898FA0510" +
            "15728E5A8AAAC42DAD33170D04507A33A85521ABDF1CBA64ECFB850458DBEF0A8AEA71575D060C7DB3970F85A6E1E4C7" +
            "ABF5AE8CDB0933D71E8C94E04A25619DCEE3D2261AD2EE6BF12FFA06D98A0864D87602733EC86A64521F2B18177B200C" +
            "BBE117577A615D6C770988C0BAD946E208E24FA074E5AB3143DB5BFCE0FD108E4B82D120A93AD2CAFFFFFFFFFFFFFFFF",
        16,
    )

    private fun sha256(vararg parts: ByteArray) = MessageDigest.getInstance("SHA-256").run {
        parts.forEach { update(it) }
        digest()
    }

    private fun hmac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(data)
    }

    // BigInteger's two's complement bytes are exactly Cognito's padding.
    private fun padded(number: BigInteger) = number.toByteArray()

    private fun number(bytes: ByteArray) = BigInteger(1, bytes)

    private fun serverKey(a: BigInteger, password: String, b: BigInteger): Pair<BigInteger, ByteArray> {
        val salt = BigInteger("f00dcafe12345678", 16)
        val x = number(sha256(padded(salt), sha256("$VECTOR_POOL_NAME$VECTOR_USER_ID:$password".encodeToByteArray())))
        val verifier = g.modPow(x, prime)
        val k = number(sha256(padded(prime), padded(g)))
        val publicB = (k * verifier + g.modPow(b, prime)).mod(prime)
        val u = number(sha256(padded(a), padded(publicB)))
        val shared = (a * verifier.modPow(u, prime)).modPow(b, prime)
        val key = hmac(hmac(padded(u), padded(shared)), "Caldera Derived Key".encodeToByteArray() + 1.toByte()).copyOf(16)
        return publicB to key
    }

    @Test
    fun theServerAcceptsTheRightPasswordAndRefusesAWrongOne() {
        repeat(5) {
            val exchange = SrpExchange(secureRandomBytes(SRP_PRIVATE_BYTES))
            val (publicB, expected) = serverKey(BigInteger(exchange.publicValue, 16), "Lift2026", number(secureRandomBytes(128)))

            fun claim(password: String): String {
                val key =
                    exchange.passwordKey(VECTOR_POOL_NAME, VECTOR_USER_ID, password, "f00dcafe12345678", publicB.toString(16))!!
                return passwordClaimSignature(key, VECTOR_POOL_NAME, VECTOR_USER_ID, vector.secretBlock, vector.timestamp)
            }
            val accepted =
                Base64.encode(
                    hmac(
                        expected,
                        (VECTOR_POOL_NAME + VECTOR_USER_ID).encodeToByteArray() + Base64.decode(vector.secretBlock) +
                            vector.timestamp.encodeToByteArray(),
                    ),
                )
            assertEquals(accepted, claim("Lift2026"))
            assertNotEquals(accepted, claim("Lift2027"))
        }
    }
}

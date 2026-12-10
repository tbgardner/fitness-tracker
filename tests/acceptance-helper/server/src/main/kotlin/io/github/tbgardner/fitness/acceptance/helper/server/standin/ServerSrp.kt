package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The server side of Cognito's SRP-6a sign-in as the COMP-1 client does its side (shared/.../auth/srp/Srp.kt): the 3072-bit group
 * of RFC 5054, g = 2, SHA-256, numbers hashed as their shortest big-endian bytes with a leading zero byte when the top bit is set.
 */
internal object ServerSrp {
    val prime = BigInteger(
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
    val generator: BigInteger = BigInteger.TWO
    private val k = BigInteger(1, sha256(padded(prime), padded(generator)))

    /** A number's bytes as the client hashes them: shortest big-endian, a leading zero byte when the top bit is set. */
    fun padded(number: BigInteger): ByteArray = number.toByteArray()

    fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").also { d ->
        parts.forEach { d.update(it) }
    }.digest()

    fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").also { m ->
        m.init(SecretKeySpec(key, "HmacSHA256"))
        parts.forEach { m.update(it) }
    }.doFinal()

    /** The verifier `g^x` of a password, with `x = H(salt | H(poolName userId : password))`. */
    fun verifier(poolName: String, userId: String, password: String, salt: ByteArray): BigInteger {
        val identity = sha256("$poolName$userId:$password".encodeToByteArray())
        val x = BigInteger(1, sha256(padded(BigInteger(1, salt)), identity))
        return generator.modPow(x, prime)
    }

    /** One sign-in's server values: `B = k v + g^b`. */
    class Exchange(val verifier: BigInteger, privateValue: BigInteger) {
        private val b = privateValue
        val publicB: BigInteger = (k.multiply(verifier).add(generator.modPow(b, prime))).mod(prime)

        /** The key the claim must be signed with, or null when the client's A breaks SRP's rules. */
        fun passwordKey(publicA: BigInteger): ByteArray? {
            if (publicA.mod(prime).signum() == 0) return null
            val u = BigInteger(1, sha256(padded(publicA), padded(publicB)))
            if (u.signum() == 0) return null
            val shared = publicA.multiply(verifier.modPow(u, prime)).mod(prime).modPow(b, prime)
            val pseudoRandomKey = hmac(padded(u), padded(shared))
            return hmac(pseudoRandomKey, "Caldera Derived Key".encodeToByteArray(), byteArrayOf(1)).copyOf(16)
        }
    }
}

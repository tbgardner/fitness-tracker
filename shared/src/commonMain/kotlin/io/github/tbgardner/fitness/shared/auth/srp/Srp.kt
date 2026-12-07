package io.github.tbgardner.fitness.shared.auth.srp

import org.kotlincrypto.hash.sha2.SHA256
import org.kotlincrypto.macs.hmac.sha2.HmacSHA256

/*
 * The client side of Cognito's SRP-6a sign-in (D-11, flow USER_SRP_AUTH): the 3072-bit group of RFC 5054 with g = 2 and
 * SHA-256, and Cognito's own encodings. Numbers are hashed as their shortest big-endian bytes, with a leading zero byte when
 * the top bit is set; the password never leaves this code.
 */

private const val PRIME_HEX =
    "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DD" +
        "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED" +
        "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF0598DA48361C55D39A69163FA8FD24CF5F" +
        "83655D23DCA3AD961C62F356208552BB9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B" +
        "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF6955817183995497CEA956AE515D2261898FA0510" +
        "15728E5A8AAAC42DAD33170D04507A33A85521ABDF1CBA64ECFB850458DBEF0A8AEA71575D060C7DB3970F85A6E1E4C7" +
        "ABF5AE8CDB0933D71E8C94E04A25619DCEE3D2261AD2EE6BF12FFA06D98A0864D87602733EC86A64521F2B18177B200C" +
        "BBE117577A615D6C770988C0BAD946E208E24FA074E5AB3143DB5BFCE0FD108E4B82D120A93AD2CAFFFFFFFFFFFFFFFF"

private const val KEY_INFO = "Caldera Derived Key"
private const val KEY_BYTES = 16

/** The size of the random private value `a`. */
internal const val SRP_PRIVATE_BYTES = 128

internal fun hexToBytes(hex: String): ByteArray {
    val even = if (hex.length % 2 == 0) hex else "0$hex"
    return ByteArray(even.length / 2) { even.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

internal fun bytesToHex(bytes: ByteArray): String = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

private val prime = numberOf(hexToBytes(PRIME_HEX))
private val group by lazy { Modulus(prime) }
private val generator = numberOf(byteArrayOf(2), prime.size)

private fun padded(number: IntArray): ByteArray {
    val bytes = bytesOf(number)
    return if (bytes.isEmpty() || bytes[0] < 0) byteArrayOf(0) + bytes else bytes
}

private fun sha256(vararg parts: ByteArray): ByteArray {
    val digest = SHA256()
    parts.forEach { digest.update(it) }
    return digest.digest()
}

internal fun hmacSha256(key: ByteArray, vararg parts: ByteArray): ByteArray {
    val mac = HmacSHA256(key)
    parts.forEach { mac.update(it) }
    return mac.doFinal()
}

/** One sign-in's SRP values, made from the random private value [privateBytes]. */
internal class SrpExchange(privateBytes: ByteArray) {
    private val a = numberOf(privateBytes)
    private val publicA = group.power(generator, a)

    /** SRP_A: the public value sent to Cognito, in hex. */
    val publicValue: String = bytesToHex(bytesOf(publicA))

    /**
     * The 16-byte key the password claim is signed with, from the PASSWORD_VERIFIER challenge: the user pool's name (the part
     * of its id after `_`), USER_ID_FOR_SRP, SALT and SRP_B (both hex). Null when the server's values break SRP's safety rules.
     */
    fun passwordKey(poolName: String, userIdForSrp: String, password: String, saltHex: String, serverValueHex: String): ByteArray? {
        val serverValue = numberOf(hexToBytes(serverValueHex))
        if (isZero(serverValue) || compare(serverValue, prime) >= 0) return null
        val publicB = serverValue.copyOf(prime.size)
        val u = numberOf(sha256(padded(publicA), padded(publicB)))
        if (isZero(u)) return null

        val k = numberOf(sha256(padded(prime), padded(generator)), prime.size)
        val identity = sha256("$poolName$userIdForSrp:$password".encodeToByteArray())
        val x = numberOf(sha256(padded(numberOf(hexToBytes(saltHex))), identity))
        // S = (B - k × g^x) ^ (a + u × x)
        val base = group.subtractMod(publicB, group.multiplyMod(k, group.power(generator, x)))
        val shared = group.power(base, add(a, multiply(u, x)))

        // HKDF-SHA256 (RFC 5869), one block: salt u, input S.
        val pseudoRandomKey = hmacSha256(padded(u), padded(shared))
        return hmacSha256(pseudoRandomKey, KEY_INFO.encodeToByteArray(), byteArrayOf(1)).copyOf(KEY_BYTES)
    }
}

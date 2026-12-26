package io.github.tbgardner.fitness.backend.testprovider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

private val urlEncoder = Base64.getUrlEncoder().withoutPadding()
private val urlDecoder = Base64.getUrlDecoder()

fun base64Url(bytes: ByteArray): String = urlEncoder.encodeToString(bytes)

/** The stand-in's RS256 signing key (ARCH-004 D-8): created at first use, kept in the secret `fiare/dev/test-provider`. */
class SigningKey private constructor(private val private: PrivateKey, val public: RSAPublicKey) {
    /** The key as the secret stores it: PKCS#8, base64 (standard alphabet). */
    fun encoded(): String = Base64.getEncoder().encodeToString(private.encoded)

    /** The key id of the JWKS: the first 8 bytes of the SHA-256 of the modulus, in hex. */
    val keyId: String =
        MessageDigest.getInstance("SHA-256").digest(public.modulus.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** The public key as one JWK. */
    fun jwk(): JsonObject = buildJsonObject {
        put("kty", JsonPrimitive("RSA"))
        put("use", JsonPrimitive("sig"))
        put("alg", JsonPrimitive("RS256"))
        put("kid", JsonPrimitive(keyId))
        put("n", JsonPrimitive(base64Url(unsigned(public.modulus))))
        put("e", JsonPrimitive(base64Url(unsigned(public.publicExponent))))
    }

    /** A compact JWS with the claims, signed RS256. */
    fun sign(claims: JsonObject): String {
        val header = buildJsonObject {
            put("alg", JsonPrimitive("RS256"))
            put("typ", JsonPrimitive("JWT"))
            put("kid", JsonPrimitive(keyId))
        }
        val input = base64Url(header.toString().toByteArray()) + "." + base64Url(claims.toString().toByteArray())
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(private)
            update(input.toByteArray())
            sign()
        }
        return input + "." + base64Url(signature)
    }

    /** The claims of a token this key signed, or null when it is malformed or the signature is not this key's. */
    fun verify(token: String): JsonObject? {
        val parts = token.split('.')
        if (parts.size != 3) return null
        return try {
            val valid = Signature.getInstance("SHA256withRSA").run {
                initVerify(public as PublicKey)
                update((parts[0] + "." + parts[1]).toByteArray())
                verify(urlDecoder.decode(parts[2]))
            }
            if (!valid) null else Json.parseToJsonElement(String(urlDecoder.decode(parts[1]))).jsonObject
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        fun generate(): SigningKey = from(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair())

        fun decode(encoded: String): SigningKey {
            val private = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded)))
            val crt = private as RSAPrivateCrtKey
            val public = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(crt.modulus, crt.publicExponent)) as RSAPublicKey
            return SigningKey(private, public)
        }

        private fun from(pair: KeyPair) = SigningKey(pair.private, pair.public as RSAPublicKey)

        private fun unsigned(n: BigInteger): ByteArray = n.toByteArray().let {
            if (it.size > 1 &&
                it[0] == 0.toByte()
            ) {
                it.copyOfRange(1, it.size)
            } else {
                it
            }
        }
    }
}

/** A number claim, or null. */
fun JsonObject.long(key: String): Long? = (get(key) as? JsonPrimitive)?.longOrNull

/** A string claim, or null. */
fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

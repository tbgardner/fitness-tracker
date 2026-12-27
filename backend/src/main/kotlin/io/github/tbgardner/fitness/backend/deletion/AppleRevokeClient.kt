package io.github.tbgardner.fitness.backend.deletion

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64

/** The secret of the Apple key, made by hand (ARCH-004 D-9, §10.1). JSON fields: `servicesId`, `teamId`, `keyId`, `privateKey`. */
const val APPLE_SECRET_NAME = "fiare/identity/apple"

private const val APPLE_AUDIENCE = "https://appleid.apple.com"
private const val APPLE_REVOKE_URL = "$APPLE_AUDIENCE/auth/revoke"

/** Apple takes a client secret that lives up to six months; this one lives five minutes, for one call. */
private val CLIENT_SECRET_LIFETIME: Duration = Duration.ofMinutes(5)

/** The fields of `fiare/identity/apple` that the revoker uses. [toString] never shows the key. */
class AppleKey(val servicesId: String, val teamId: String, val keyId: String, private val privateKey: String) {
    /** Signs Apple's client secret: an ES256 JWT of the Services ID, as Apple's "Creating a client secret" describes. */
    fun clientSecret(now: Instant): String {
        val header = buildJsonObject {
            put("alg", "ES256")
            put("kid", keyId)
        }
        val claims = buildJsonObject {
            put("iss", teamId)
            put("iat", now.epochSecond)
            put("exp", now.plus(CLIENT_SECRET_LIFETIME).epochSecond)
            put("aud", APPLE_AUDIENCE)
            put("sub", servicesId)
        }
        val signingInput = base64Url(header.toString().encodeToByteArray()) + "." + base64Url(claims.toString().encodeToByteArray())
        val signature = Signature.getInstance("SHA256withECDSAinP1363Format").apply {
            initSign(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(derOf(privateKey))))
            update(signingInput.encodeToByteArray())
        }.sign()
        return signingInput + "." + base64Url(signature)
    }

    override fun toString(): String = "AppleKey(servicesId=$servicesId)"

    companion object {
        /** Reads the secret's JSON text. */
        fun parse(secretString: String): AppleKey {
            val fields = Json.parseToJsonElement(secretString).jsonObject
            fun field(name: String) = fields.getValue(name).jsonPrimitive.content
            return AppleKey(field("servicesId"), field("teamId"), field("keyId"), field("privateKey"))
        }

        /** The key as the `.p8` file holds it (PEM) or as its bare base64. */
        private fun derOf(pem: String): ByteArray = Base64.getMimeDecoder().decode(
            pem.lineSequence().filterNot {
                it.startsWith("-----")
            }.joinToString("").filterNot(Char::isWhitespace),
        )

        private fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

/** Where the revoker reads the Apple key from. */
fun interface AppleKeySource {
    fun read(): AppleKey
}

/** Apple's `/auth/revoke`: posts the form and answers the status. The one place that talks to Apple. */
fun interface AppleRevokeEndpoint {
    fun post(form: Map<String, String>): Int
}

/** The key from Secrets Manager, read at each use: a deletion is rare, and the snapshot of SnapStart never holds it. */
class SecretsManagerAppleKey(private val client: SecretsManagerClient, private val secretName: String = APPLE_SECRET_NAME) :
    AppleKeySource {
    override fun read(): AppleKey = AppleKey.parse(client.getSecretValue { it.secretId(secretName) }.secretString())
}

/** The call over HTTPS with the JDK's client; both timeouts are short because the API function waits at most ten seconds. */
class HttpAppleRevokeEndpoint(private val url: String = APPLE_REVOKE_URL) : AppleRevokeEndpoint {
    private val client: HttpClient by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build() }

    override fun post(form: Map<String, String>): Int {
        val body = form.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(4))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
    }

    private fun encode(text: String) = URLEncoder.encode(text, Charsets.UTF_8)
}

/**
 * The AppleAccessRevoker of ARCH-004 D-6: signs a client secret with the key of `fiare/identity/apple` and calls Apple's revoke
 * endpoint for the refresh token. A 200 is *removed*; a missing token, a key that can't be read or signed with, a network error
 * or any other status is *not removed*. Nothing it logs holds the token, the secret or the key: the SDK's messages can quote them,
 * so only the class of an error is logged.
 */
class AppleApiRevoker(
    private val key: AppleKeySource,
    private val endpoint: AppleRevokeEndpoint = HttpAppleRevokeEndpoint(),
    private val now: () -> Instant = Instant::now,
    private val log: (String) -> Unit = ::println,
) : AppleAccessRevoker {
    override fun revoke(appleUserId: String, refreshToken: String?): Boolean {
        if (refreshToken.isNullOrBlank()) return false
        return try {
            val apple = key.read()
            val status = endpoint.post(
                mapOf(
                    "client_id" to apple.servicesId,
                    "client_secret" to apple.clientSecret(now()),
                    "token" to refreshToken,
                    "token_type_hint" to "refresh_token",
                ),
            )
            if (status != 200) log("apple-revoke: status $status")
            status == 200
        } catch (e: Exception) {
            log("apple-revoke: error ${e.javaClass.simpleName}")
            false
        }
    }
}

package io.github.tbgardner.fitness.acceptance.helper.server.standin

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

/** The JWT scope the API's routes require (DES-001 §6). */
const val API_SCOPE = "aws.cognito.signin.user.admin"

/** What the API gateway's JWT authorizer would accept: the verified claims of a token of the stand-in, or null. */
fun interface TokenVerifier {
    fun verify(token: String): JsonObject?
}

/**
 * Issues the stand-in's tokens: JWTs signed with a key made at start-up (HS256), not Cognito's. The access token carries the claims
 * COMP-6's router reads (`sub`, `username`, `token_use`, `scope`); the id token carries `sub` and `email` for the client's session.
 */
class TokenIssuer : TokenVerifier {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    fun authenticationResult(user: StandInUser, refreshToken: String?): JsonObject {
        val now = Instant.now().epochSecond
        val access = jwt(
            buildJsonObject {
                put("sub", user.userId)
                put("username", user.username)
                put("token_use", "access")
                put("scope", API_SCOPE)
                put("iat", now)
                put("exp", now + LIFETIME_SECONDS)
            },
        )
        val id = jwt(
            buildJsonObject {
                put("sub", user.userId)
                put("email", user.username)
                put("token_use", "id")
                put("iat", now)
                put("exp", now + LIFETIME_SECONDS)
            },
        )
        return buildJsonObject {
            put("AccessToken", access)
            put("IdToken", id)
            if (refreshToken != null) put("RefreshToken", refreshToken)
            put("ExpiresIn", LIFETIME_SECONDS)
            put("TokenType", "Bearer")
        }
    }

    /** A token of this stand-in, signed with its key, and its claims; null for anything else or an expired token. */
    override fun verify(token: String): JsonObject? {
        val parts = token.split('.')
        if (parts.size != 3) return null
        val expected = encoder.encodeToString(ServerSrp.hmac(key, "${parts[0]}.${parts[1]}".encodeToByteArray()))
        if (!java.security.MessageDigest.isEqual(expected.encodeToByteArray(), parts[2].encodeToByteArray())) return null
        val claims = try {
            FakeCognito.parse(Base64.getUrlDecoder().decode(parts[1]).decodeToString())
        } catch (e: IllegalArgumentException) {
            return null
        }
        val expiresAt = claims.string("exp")?.toLongOrNull() ?: return null
        return claims.takeIf { expiresAt > Instant.now().epochSecond }
    }

    private fun jwt(claims: JsonObject): String {
        val signed = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".encodeToByteArray()) + "." +
            encoder.encodeToString(claims.toString().encodeToByteArray())
        return signed + "." + encoder.encodeToString(ServerSrp.hmac(key, signed.encodeToByteArray()))
    }

    private companion object {
        const val LIFETIME_SECONDS = 3600L
    }
}

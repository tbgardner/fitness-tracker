package io.github.tbgardner.fitness.shared.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64

/**
 * The claims of a token, or null if it is not a JWT. Read only for the session's identity and the expiry time; the signature is
 * checked by the API (COMP-5), not by the client.
 */
internal fun jwtClaims(token: String): JsonObject? {
    val payload = token.split('.').takeIf { it.size == 3 }?.get(1) ?: return null
    return try {
        val bytes = Base64.UrlSafe.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(payload)
        Json.parseToJsonElement(bytes.decodeToString()).jsonObject
    } catch (e: IllegalArgumentException) {
        null
    }
}

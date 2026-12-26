package io.github.tbgardner.fitness.backend.federation

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.InputStream
import java.io.OutputStream

/** The provider type of Sign in with Apple in the trigger's event (ARCH-004 D-6). */
const val APPLE_PROVIDER_TYPE = "SignInWithApple"

private const val USER_NAME_PREFIX = "${APPLE_PROVIDER_TYPE}_"

/**
 * Cognito's inbound federation trigger (COMP-6, wired by COMP-4; ARCH-004 D-6, CP-004/BR-4): for `SignInWithApple` it keeps the
 * refresh token of `request.attributes.tokenResponse` under Apple's user id, replacing the older one, and answers an empty
 * `userAttributesToMap`, so no attribute of the account changes (D-2). For another provider it does nothing and answers the same.
 *
 * A store that fails never blocks the sign-in: the failure is logged as its class only, and the answer is the same. The token is
 * never logged, returned or put in an attribute (ARCH-004 §9). The log names the case only, never a user id (NFR-2).
 *
 * An event it can't read is answered with the empty mapping too: this trigger decides nothing about who may sign in.
 */
class InboundFederationHandler(private val tokens: AppleTokens) : RequestStreamHandler {
    constructor() : this(appleTokensFromEnvironment())

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val event = parse(input.readBytes().decodeToString())
        store(event, context)
        output.write(answer(event).toString().encodeToByteArray())
    }

    private fun store(event: JsonObject?, context: Context) {
        val request = event?.get("request") as? JsonObject
        if (request?.text("providerType") != APPLE_PROVIDER_TYPE) return
        val attributes = request["attributes"] as? JsonObject
        val token = ((attributes?.get("tokenResponse") as? JsonObject)?.text("refresh_token"))
        val appleUserId = appleUserId(event, request, attributes)
        if (token.isNullOrBlank() || appleUserId.isNullOrBlank()) {
            context.logger.log("inbound-federation: no-token\n")
            return
        }
        try {
            tokens.put(appleUserId, token)
            context.logger.log("inbound-federation: stored\n")
        } catch (e: Exception) {
            // The SDK's message can quote the request: log the class only.
            context.logger.log("inbound-federation: error: ${e.javaClass.simpleName}\n")
        }
    }

    /** Apple's user id: `idToken.sub`, else the part of the user name after the provider prefix (matched ignoring case, as the pool does). */
    private fun appleUserId(event: JsonObject, request: JsonObject, attributes: JsonObject?): String? =
        ((attributes?.get("idToken") ?: request["idToken"]) as? JsonObject)?.text("sub")?.takeIf { it.isNotBlank() }
            ?: event.text("userName")?.takeIf { it.startsWith(USER_NAME_PREFIX, ignoreCase = true) }?.substring(USER_NAME_PREFIX.length)

    /**
     * The event as Cognito takes it back, with `response.userAttributesToMap` empty and without `request.attributes.tokenResponse`:
     * the token is never returned (ARCH-004 §9).
     */
    private fun answer(event: JsonObject?): JsonObject {
        val response = buildJsonObject { put("userAttributesToMap", buildJsonObject {}) }
        val request = event?.get("request") as? JsonObject
        val attributes = request?.get("attributes") as? JsonObject
        val safeRequest = request?.let {
            if (attributes == null) it else JsonObject(it + ("attributes" to JsonObject(attributes - "tokenResponse")))
        }
        val base = event?.filterKeys { it != "response" && it != "request" } ?: emptyMap<String, JsonElement>()
        return JsonObject(base + listOfNotNull(safeRequest?.let { "request" to it }) + ("response" to response))
    }

    private fun parse(eventJson: String): JsonObject? = try {
        Json.parseToJsonElement(eventJson) as? JsonObject
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

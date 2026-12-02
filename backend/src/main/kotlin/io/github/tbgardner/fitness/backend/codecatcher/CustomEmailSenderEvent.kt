package io.github.tbgardner.fitness.backend.codecatcher

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The parts of a Cognito custom email-sender trigger event the code catcher uses: `triggerSource`, `request.code` (the code,
 * encrypted with the user pool's KMS key and base64-encoded) and `request.userAttributes.email`.
 */
class CustomEmailSenderEvent(val triggerSource: String?, val email: String?, val encryptedCode: String?) {
    override fun toString(): String = "CustomEmailSenderEvent(triggerSource=$triggerSource)"

    companion object {
        fun parse(json: String): CustomEmailSenderEvent {
            val root = Json.parseToJsonElement(json).jsonObject
            val request = root["request"] as? JsonObject
            val attributes = request?.get("userAttributes") as? JsonObject
            return CustomEmailSenderEvent(
                triggerSource = root.string("triggerSource"),
                email = attributes?.string("email"),
                encryptedCode = request?.string("code"),
            )
        }

        private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
    }
}

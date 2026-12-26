package io.github.tbgardner.fitness.backend.deletion

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * What the API function hands to the deletion function: the account to delete. [userId] is the `sub` of the caller's token,
 * [username] its name in the user pool; both come from the token's claims, never from the request.
 */
data class AccountDeletion(val userId: String, val username: String, val appleUserId: String? = null) {
    /** The payload of the asynchronous invocation. */
    fun toEvent(): String = buildJsonObject {
        put("userId", userId)
        put("username", username)
        // Apple's id, when the account has one: the deletion function deletes the token item too, which Lambda retries (ARCH-004 D-6).
        if (appleUserId != null) put("appleUserId", appleUserId)
    }.toString()

    companion object {
        fun fromEvent(event: String): AccountDeletion {
            val fields = Json.parseToJsonElement(event).jsonObject
            val deletion =
                AccountDeletion(
                    fields.getValue("userId").jsonPrimitive.content,
                    fields.getValue("username").jsonPrimitive.content,
                    (fields["appleUserId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() },
                )
            require(deletion.userId.isNotEmpty() && deletion.username.isNotEmpty()) { "the event names no user" }
            return deletion
        }
    }
}

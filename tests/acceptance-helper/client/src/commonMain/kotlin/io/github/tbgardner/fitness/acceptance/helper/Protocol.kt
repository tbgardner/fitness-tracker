package io.github.tbgardner.fitness.acceptance.helper

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The wire protocol between the acceptance helper and its client (PLAN-001/TASK-12, Q-TASK-12-3): one connection per request, the
 * request as one line of JSON, the response as one line of JSON, then the helper closes the connection.
 */
object HelperProtocol {
    /** The helper's TCP port on the runner's loopback address. */
    const val DEFAULT_PORT = 47613

    const val OP_PING = "ping"
    const val OP_NEWEST_CODE = "newestCode"
    const val OP_ACCOUNT_STATUS = "accountStatus"
    const val OP_DELETE_USER = "deleteUser"

    val json = Json { ignoreUnknownKeys = true }
}

@Serializable
data class HelperRequest(
    val op: String,
    val email: String? = null,
    /** `VERIFY` or `RESET` (newestCode only). */
    val kind: String? = null,
)

@Serializable
data class HelperResponse(
    val ok: Boolean,
    /** Why the request failed; never holds an email address or a code. */
    val error: String? = null,
    val code: String? = null,
    val storedAt: String? = null,
    val status: String? = null,
    val deleted: Boolean? = null,
)

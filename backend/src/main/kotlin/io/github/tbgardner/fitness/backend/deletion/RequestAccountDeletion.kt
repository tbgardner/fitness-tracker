package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** For a rejected input for which SPEC-001 and DES-001 give no message. */
private const val INVALID_INPUT_MESSAGE = "Invalid input"

/** Reads the request body. `AccountDeletionRequest` allows other properties (DES-001.openapi.yaml), so they are ignored. */
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

/** The metric of DES-001 §9 "Failed account deletions", in CloudWatch's embedded metric format; the alarm of COMP-10 watches it. */
const val START_FAILED_METRIC = "AccountDeletionStartFailed"
const val METRIC_NAMESPACE = "Fitness"

/** One log line that counts as one [START_FAILED_METRIC] and names the account for the manual rerun. */
fun startFailedLine(deletion: AccountDeletion): String = buildJsonObject {
    put("level", "ERROR")
    put("message", "account deletion could not be started")
    put("userId", deletion.userId)
    put("username", deletion.username)
    put(START_FAILED_METRIC, 1)
    putJsonObject("_aws") {
        put("Timestamp", System.currentTimeMillis())
        putJsonArray("CloudWatchMetrics") {
            addJsonObject {
                put("Namespace", METRIC_NAMESPACE)
                putJsonArray("Dimensions") { add(JsonArray(emptyList())) }
                putJsonArray("Metrics") {
                    addJsonObject {
                        put("Name", START_FAILED_METRIC)
                        put("Unit", "Count")
                    }
                }
            }
        }
    }
}.toString()

/** Keeps an account from logging in. */
fun interface AccountDisabler {
    fun disable(username: String)
}

/** Starts the asynchronous deletion of an account and its data; returns once the deletion is accepted for running. */
fun interface DeletionStarter {
    fun start(deletion: AccountDeletion)
}

/**
 * `requestAccountDeletion` — POST /profile/deletion (DES-001 AP-8, §9): when `confirmEmail` is the account's email
 * (SPEC-001/US-3.AC-2), the account is disabled and then the deletion function is started, both before the 202 answer. The email
 * is read from the user pool, because the access token carries none. A repeated request, with a token that is still valid, starts
 * the deletion again, which is harmless. An account that no longer exists has no email to match.
 */
class RequestAccountDeletion(
    private val accounts: AccountDirectory,
    private val disabler: AccountDisabler,
    private val starter: DeletionStarter,
    private val log: (String) -> Unit = ::println,
) {
    fun operation() = Operation("requestAccountDeletion", "POST /profile/deletion") { request ->
        request(request.caller, confirmEmailOf(request.body))
        ApiResponse(202, "")
    }

    private fun request(caller: Caller, confirmEmail: String) {
        val email = accounts.find(caller.username)?.email
        if (email != confirmEmail) throw ApiError(422, ErrorCode.EMAIL_MISMATCH, INVALID_INPUT_MESSAGE, "$.confirmEmail")
        disabler.disable(caller.username)
        val deletion = AccountDeletion(caller.userId, caller.username)
        try {
            starter.start(deletion)
        } catch (e: Exception) {
            // The account is already disabled; the answer is 500 and the alarm tells the tech lead (DES-001 §9 "Failed account
            // deletions"). The line holds the user id and username for the manual rerun, never the email.
            log(startFailedLine(deletion))
            throw e
        }
    }

    private fun confirmEmailOf(body: String?): String = try {
        RequestJson.decodeFromString(AccountDeletionRequestDto.serializer(), body.orEmpty()).confirmEmail
    } catch (e: SerializationException) {
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
    }
}

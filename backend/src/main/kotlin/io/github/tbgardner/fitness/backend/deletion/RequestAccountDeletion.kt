package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.shared.api.AccountDeletionAcceptedDto
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.validation.isDeletionConfirmed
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

/** Reads the request body. `AccountDeletionRequest` allows other properties (ARCH-004.openapi.yaml), so they are ignored. */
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
 * `requestAccountDeletion` — POST /profile/deletion (ARCH-004 D-5, CP-004/BR-6): when `confirmation` is the word DELETE in any
 * capitalisation, compared as typed (the validator of COMP-1), the account is disabled and then the deletion function is
 * started, both before the 202 answer. Anything else is 422 `CONFIRMATION_MISMATCH`; a body that is not an
 * `AccountDeletionRequest`, the old `confirmEmail` body included, is 422 `VALIDATION_ERROR`. The email is not read. A repeated
 * request, with a token that is still valid, starts the deletion again, which is harmless.
 *
 * Before it disables the account, it ends Fiare's access in the user's Apple account (ARCH-004 D-6, [AppleAccessEnding]), which never
 * stops the deletion. The answer is `{"appleAccessRemoved": <true or false>}`: false only for an Apple account whose access Apple did
 * not end. With no [apple] (the acceptance stand-in) no account is an Apple account.
 */
class RequestAccountDeletion(
    private val disabler: AccountDisabler,
    private val starter: DeletionStarter,
    private val log: (String) -> Unit = ::println,
    private val apple: AppleAccessEnding = AppleAccessEnding.NONE,
) {
    /**
     * The constructor from before ARCH-004 D-5, kept only so that the acceptance stand-in (tests/acceptance-helper, COMP-11) still
     * compiles: the account directory is not read any more. Remove it with the stand-in's change (Q-TASK-17-1).
     */
    @Suppress("UNUSED_PARAMETER")
    constructor(accounts: AccountDirectory, disabler: AccountDisabler, starter: DeletionStarter) : this(disabler, starter)

    fun operation() = Operation("requestAccountDeletion", "POST /profile/deletion") { request ->
        val confirmation = confirmationOf(request.body)
        if (!isDeletionConfirmed(confirmation)) {
            throw ApiError(422, ErrorCode.CONFIRMATION_MISMATCH, INVALID_INPUT_MESSAGE, "$.confirmation")
        }
        val ending = apple.end(request.caller.username)
        start(request.caller, ending.appleUserId)
        jsonResponse(202, AccountDeletionAcceptedDto.serializer(), AccountDeletionAcceptedDto(ending.removed))
    }

    private fun start(caller: Caller, appleUserId: String?) {
        disabler.disable(caller.username)
        val deletion = AccountDeletion(caller.userId, caller.username, appleUserId)
        try {
            starter.start(deletion)
        } catch (e: Exception) {
            // The account is already disabled; the answer is 500 and the alarm tells the tech lead (DES-001 §9 "Failed account
            // deletions"). The line holds the user id and username for the manual rerun, never the email.
            log(startFailedLine(deletion))
            throw e
        }
    }

    private fun confirmationOf(body: String?): String = try {
        RequestJson.decodeFromString(AccountDeletionRequestDto.serializer(), body.orEmpty()).confirmation
    } catch (e: SerializationException) {
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
    }
}

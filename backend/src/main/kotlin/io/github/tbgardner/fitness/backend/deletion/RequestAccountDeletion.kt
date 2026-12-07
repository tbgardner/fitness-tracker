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

/** For a rejected input for which SPEC-001 and DES-001 give no message. */
private const val INVALID_INPUT_MESSAGE = "Invalid input"

/** Reads the request body. `AccountDeletionRequest` allows other properties (DES-001.openapi.yaml), so they are ignored. */
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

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
) {
    fun operation() = Operation("requestAccountDeletion", "POST /profile/deletion") { request ->
        request(request.caller, confirmEmailOf(request.body))
        ApiResponse(202, "")
    }

    private fun request(caller: Caller, confirmEmail: String) {
        val email = accounts.find(caller.username)?.email
        if (email != confirmEmail) throw ApiError(422, ErrorCode.EMAIL_MISMATCH, INVALID_INPUT_MESSAGE, "$.confirmEmail")
        disabler.disable(caller.username)
        starter.start(AccountDeletion(caller.userId, caller.username))
    }

    private fun confirmEmailOf(body: String?): String = try {
        RequestJson.decodeFromString(AccountDeletionRequestDto.serializer(), body.orEmpty()).confirmEmail
    } catch (e: SerializationException) {
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
    }
}

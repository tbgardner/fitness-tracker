package io.github.tbgardner.fitness.backend.api

import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ErrorDto
import kotlinx.serialization.KSerializer

/**
 * The caller, taken only from the claims of the access token that the JWT authorizer validated, never from the request
 * (DES-001 §8 NFR-2). [userId] is the token's `sub`; [username] is the token's `username`, the account's name in the user pool.
 */
data class Caller(val userId: String, val username: String)

/**
 * What an operation gets: the [caller], the request's [body] as text, or null if the request has none, and the values of the
 * route's path parameters and of the query parameters.
 */
data class ApiRequest(
    val caller: Caller,
    val body: String? = null,
    val pathParameters: Map<String, String> = emptyMap(),
    val queryParameters: Map<String, String> = emptyMap(),
)

/** An answer of an operation: the HTTP [status] and the JSON [body]. */
data class ApiResponse(val status: Int, val body: String)

fun <T> jsonResponse(status: Int, serializer: KSerializer<T>, value: T): ApiResponse =
    ApiResponse(status, ApiJson.encodeToString(serializer, value))

/**
 * The error model of DES-001.openapi.yaml: an operation throws this to answer [status] with the schema `Error`.
 * [message] is sent to the caller, so it holds no personal data. [field] is the JSON path of the offending field.
 */
class ApiError(val status: Int, val code: ErrorCode, override val message: String, val field: String? = null) : Exception(message) {
    fun toResponse(): ApiResponse = jsonResponse(status, ErrorDto.serializer(), ErrorDto(code, message, field))

    companion object {
        fun notFound() = ApiError(404, ErrorCode.NOT_FOUND, "Not found")

        /** The notice gate's answer (ARCH-004 D-4): the account has not accepted the privacy notice. */
        fun privacyNoticeRequired() = ApiError(403, ErrorCode.PRIVACY_NOTICE_REQUIRED, "The privacy notice must be accepted")
    }
}

/** One operation of the contract: [id] is its `operationId`, [routeKey] the API Gateway route, e.g. `GET /profile`. */
class Operation(val id: String, val routeKey: String, val handle: (ApiRequest) -> ApiResponse)

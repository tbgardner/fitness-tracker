package io.github.tbgardner.fitness.backend.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Base64

/** The body of an unexpected failure, the same as API Gateway's own: the contract has no error code for it. */
private const val INTERNAL_ERROR_BODY = """{"message":"Internal Server Error"}"""

/** The operations that work before the privacy notice is accepted (ARCH-004 D-4). */
private val OPERATIONS_WITHOUT_NOTICE = setOf("acceptPrivacyNotice", "requestAccountDeletion")

/**
 * The router of the one API function (DES-001 D-4). It reads an API Gateway HTTP API event (payload format 2.0), takes the
 * [Caller] from the authorizer's claims, runs the operation of the event's route and logs one line per request. The [gate] runs
 * before every operation except [OPERATIONS_WITHOUT_NOTICE]; it throws the [ApiError] to answer instead.
 */
class Router(operations: List<Operation>, private val gate: (Caller) -> Unit = {}) {
    private val routes = operations.associateBy { it.routeKey }

    fun route(event: String, log: (String) -> Unit): ApiResponse {
        var requestId: String? = null
        var userId: String? = null
        var operation: Operation? = null
        var failure: Throwable? = null
        val response =
            try {
                val request = Json.parseToJsonElement(event) as JsonObject
                val context = request.obj("requestContext")
                requestId = context?.string("requestId")
                val caller = callerOf(context?.obj("authorizer")?.obj("jwt")?.obj("claims"))
                userId = caller.userId
                operation = routes[request.string("routeKey")] ?: throw ApiError.notFound()
                // The notice gate (ARCH-004 D-4): before any operation but the two that must work without an accepted notice.
                if (operation.id !in OPERATIONS_WITHOUT_NOTICE) gate(caller)
                val pathParameters = parametersOf(request, "pathParameters")
                val queryParameters = parametersOf(request, "queryStringParameters")
                operation.handle(ApiRequest(caller, bodyOf(request), pathParameters, queryParameters))
            } catch (e: ApiError) {
                e.toResponse()
            } catch (e: Exception) {
                failure = e
                ApiResponse(500, INTERNAL_ERROR_BODY)
            }
        log(requestLogLine(requestId, userId, operation?.id, response.status, failure))
        return response
    }

    /**
     * The API takes access tokens only (security scheme `cognitoJwt`). Other requests never get here: the gateway's authorizer
     * answers a missing or invalid token with 401 and an id token, which lacks the routes' scope, with 403 (DES-001 §6). The
     * function never answers either. Should one get through all the same, no operation runs: it is an unexpected failure.
     */
    private fun callerOf(claims: JsonObject?): Caller {
        check(claims?.string("token_use") == "access") { "not an access token" }
        val userId = claims.string("sub")
        val username = claims.string("username")
        check(!userId.isNullOrEmpty() && !username.isNullOrEmpty()) { "the access token names no user" }
        return Caller(userId, username)
    }

    /** The request body; API Gateway sends it in Base64 when it doesn't take it for text. */
    private fun bodyOf(request: JsonObject): String? {
        val body = request.string("body") ?: return null
        return if (request.string("isBase64Encoded") == "true") Base64.getDecoder().decode(body).decodeToString() else body
    }

    private fun parametersOf(request: JsonObject, field: String): Map<String, String> {
        val parameters = request.obj(field) ?: return emptyMap()
        return parameters.keys.mapNotNull { name -> parameters.string(name)?.let { name to it } }.toMap()
    }

    private fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
}

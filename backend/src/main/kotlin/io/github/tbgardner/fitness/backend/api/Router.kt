package io.github.tbgardner.fitness.backend.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The body of an unexpected failure, the same as API Gateway's own: the contract has no error code for it. */
private const val INTERNAL_ERROR_BODY = """{"message":"Internal Server Error"}"""

/**
 * The router of the one API function (DES-001 D-4). It reads an API Gateway HTTP API event (payload format 2.0), takes the
 * [Caller] from the authorizer's claims, runs the operation of the event's route and logs one line per request.
 */
class Router(operations: List<Operation>) {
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
                operation.handle(caller)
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
     * The API takes access tokens only (security scheme `cognitoJwt`). The gateway's authorizer also lets an id token of the
     * same app client through, so the token's use is checked here.
     */
    private fun callerOf(claims: JsonObject?): Caller {
        if (claims?.string("token_use") != "access") throw ApiError.unauthorized()
        val userId = claims.string("sub")
        val username = claims.string("username")
        if (userId.isNullOrEmpty() || username.isNullOrEmpty()) throw ApiError.unauthorized()
        return Caller(userId, username)
    }

    private fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
}

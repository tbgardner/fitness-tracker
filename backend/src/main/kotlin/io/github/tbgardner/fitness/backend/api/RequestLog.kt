package io.github.tbgardner.fitness.backend.api

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import software.amazon.awssdk.awscore.exception.AwsServiceException

private const val MAX_STACK_FRAMES = 20

/**
 * The structured log line of one request (DES-001 §8 NFR-8): JSON with the request id and the user id. It never holds headers,
 * bodies, claims, tokens or email addresses. An unexpected [failure] is described by its types, its AWS error code and its
 * stack frames only: exception messages can quote request data, so they are never logged.
 */
fun requestLogLine(requestId: String?, userId: String?, operation: String?, status: Int, failure: Throwable? = null): String =
    buildJsonObject {
        put("level", if (status >= 500) "ERROR" else "INFO")
        put("requestId", requestId)
        put("userId", userId)
        put("operation", operation)
        put("status", status)
        if (failure != null) {
            val causes = generateSequence(failure) { it.cause }.take(5).toList()
            putJsonArray("errors") { causes.forEach { add(it.javaClass.name) } }
            causes.filterIsInstance<AwsServiceException>().firstOrNull()?.awsErrorDetails()?.errorCode()?.let { put("awsErrorCode", it) }
            putJsonArray("stack") { causes.last().stackTrace.take(MAX_STACK_FRAMES).forEach { add(it.toString()) } }
        }
    }.toString()

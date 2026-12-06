package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.cancellation.CancellationException

private const val TARGET_PREFIX = "AWSCognitoIdentityProviderService."
private const val REQUEST_TIMEOUT_MILLIS = 30_000L

/** Cognito answered with an error. [code] is the exception name; the message is only compared, never shown or logged. */
internal class CognitoException(val code: String, val serviceMessage: String = "") : Exception(code)

/** Cognito could not be reached: no response, timeout or connection error. */
internal class CognitoUnreachableException : Exception("Cognito could not be reached")

/**
 * The Cognito Identity Provider HTTPS API (D-11): one POST per action, JSON in and out. The actions used need no AWS
 * credentials. Nothing of a request or an answer is logged (SPEC-001/NFR-8).
 */
internal class CognitoApi(private val region: String, engine: HttpClientEngine?) {
    private val http by lazy {
        val configure: HttpClientConfig<*>.() -> Unit = {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS }
        }
        if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
    }

    /** Calls [action] with [body]; returns the answer, or throws [CognitoException] or [CognitoUnreachableException]. */
    suspend fun call(action: String, body: JsonObject): JsonObject {
        val (success, status, text) =
            try {
                val response =
                    http.post("https://cognito-idp.$region.amazonaws.com/") {
                        header("X-Amz-Target", TARGET_PREFIX + action)
                        setBody(ByteArrayContent(body.toString().encodeToByteArray(), ContentType("application", "x-amz-json-1.1")))
                    }
                Triple(response.status.isSuccess(), response.status.value, response.bodyAsText())
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw CognitoUnreachableException()
            } catch (e: Throwable) {
                // The JS engine reports a failed fetch as an Error, not an Exception.
                throw CognitoUnreachableException()
            }
        val answer = parse(text)
        if (success) return answer ?: throw CognitoException("UnreadableAnswer")
        // `__type` can carry a namespace: `com.amazonaws.cognito...#NotAuthorizedException`.
        val code = answer?.string("__type")?.substringAfterLast('#') ?: "HTTP $status"
        throw CognitoException(code, answer?.string("message") ?: answer?.string("Message") ?: "")
    }

    private fun parse(text: String): JsonObject? = if (text.isBlank()) {
        JsonObject(emptyMap())
    } else {
        try {
            Json.parseToJsonElement(text).jsonObject
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

/** The string value of [name], or null. */
internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

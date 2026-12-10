package io.github.tbgardner.fitness.backend.presignup

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.InputStream
import java.io.OutputStream

/** The user attribute with the accepted privacy-notice version (DES-001 D-7). */
const val PRIVACY_VERSION_ATTRIBUTE = "custom:privacy_version"

/**
 * The message of the rejection. Cognito shows it to the caller of SignUp. It names no email address (DES-001 D-7, D-12: CI logs
 * are public).
 */
const val MISSING_PRIVACY_VERSION_MESSAGE = "A privacy-notice version is required to sign up."

/** Thrown to make Cognito reject the sign-up: Cognito then creates no user. */
class SignUpRejectedException(message: String = MISSING_PRIVACY_VERSION_MESSAGE) : RuntimeException(message)

/**
 * Cognito pre-sign-up trigger (COMP-4, DES-001 D-7): rejects every sign-up whose `custom:privacy_version` is missing or blank
 * and lets every other sign-up through unchanged. It checks only that a version is present, not which one.
 * An event it can't read is rejected too, with no part of the event in the message. Nothing from the event is logged except
 * the trigger source: no email address.
 */
class PreSignUpHandler : RequestStreamHandler {
    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val event = input.readBytes().decodeToString()
        try {
            check(event)
        } catch (e: SignUpRejectedException) {
            context.logger.log("pre-sign-up: rejected: no privacy-notice version\n")
            throw e
        }
        // Unchanged: Cognito takes the event back as the answer; the response fields keep their defaults.
        output.write(event.encodeToByteArray())
    }

    companion object {
        /** Throws [SignUpRejectedException] unless the event carries a non-blank privacy-notice version. */
        fun check(eventJson: String) {
            val version = try {
                val root = Json.parseToJsonElement(eventJson).jsonObject
                val attributes = (root["request"] as? JsonObject)?.get("userAttributes") as? JsonObject
                (attributes?.get(PRIVACY_VERSION_ATTRIBUTE) as? JsonPrimitive)?.takeIf { it.isString }?.content
            } catch (_: Exception) {
                // The parser's message can quote the input, which holds the email address.
                null
            }
            if (version.isNullOrBlank()) throw SignUpRejectedException()
        }
    }
}

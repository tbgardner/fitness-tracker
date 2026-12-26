package io.github.tbgardner.fitness.backend.presignup

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.InputStream
import java.io.OutputStream

/** The user attribute with the accepted privacy-notice version (DES-001 D-7). */
const val PRIVACY_VERSION_ATTRIBUTE = "custom:privacy_version"

/**
 * The message of the rejection. Cognito shows it to the caller of SignUp. It names no email address (DES-001 D-7, D-12: CI logs
 * are public).
 */
const val MISSING_PRIVACY_VERSION_MESSAGE = "A privacy-notice version is required to sign up."

/** The trigger source of an account's first sign-in through an identity provider (ARCH-004 D-3 case 2). */
private const val PROVIDER_SIGN_IN = "PreSignUp_ExternalProvider"

/**
 * The user name prefixes of the stand-in's identity providers (ARCH-004 D-8), which only the dev pool has. The pool ignores
 * case, so they are compared that way.
 */
private const val STAND_IN_APPLE_PREFIX = "TestApple_"
private const val STAND_IN_GOOGLE_PREFIX = "TestGoogle_"

/** The message of a refused provider sign-in. It names no email address and no provider id. */
const val PROVIDER_SIGN_IN_REFUSED_MESSAGE = "This provider sign-in is not accepted."

/** Thrown to make Cognito reject the sign-up: Cognito then creates no user. */
class SignUpRejectedException(message: String = MISSING_PRIVACY_VERSION_MESSAGE) : RuntimeException(message)

/**
 * Cognito pre-sign-up trigger (COMP-4, DES-001 D-7): rejects every sign-up whose `custom:privacy_version` is missing or blank
 * and lets every other sign-up through unchanged. It checks only that a version is present, not which one.
 *
 * A provider sign-in (`PreSignUp_ExternalProvider`) has no version yet: the user accepts the notice after it (ARCH-004 D-4). FLC-079
 * builds of ARCH-004 D-3 case 2 only what the stand-in's fixed accounts need: an email that is not verified is refused (a), and
 * otherwise Cognito makes the account (f). It looks up no other account, so the real providers stay refused: an account made for
 * them now could never be joined to its owner's password account (D-3, Consequences). PLAN-004/TASK-27 builds the rest and lets them in.
 *
 * An event it can't read is rejected too, with no part of the event in the message. Nothing from the event is logged except
 * the trigger source: no email address.
 */
class PreSignUpHandler : RequestStreamHandler {
    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val event = input.readBytes().decodeToString()
        val root = parse(event)
        if (root?.text("triggerSource") == PROVIDER_SIGN_IN) {
            if (!isAcceptedProviderSignIn(root)) {
                context.logger.log("pre-sign-up: rejected: $PROVIDER_SIGN_IN\n")
                throw SignUpRejectedException(PROVIDER_SIGN_IN_REFUSED_MESSAGE)
            }
            context.logger.log("pre-sign-up: new: $PROVIDER_SIGN_IN\n")
        } else if (attributesOf(root)?.text(PRIVACY_VERSION_ATTRIBUTE).isNullOrBlank()) {
            context.logger.log("pre-sign-up: rejected: no privacy-notice version\n")
            throw SignUpRejectedException()
        }
        // Unchanged: Cognito takes the event back as the answer; the response fields keep their defaults.
        output.write(event.encodeToByteArray())
    }

    /** A stand-in account whose provider reports the email as verified. Apple's emails always are, and its pool mapping has no flag. */
    private fun isAcceptedProviderSignIn(event: JsonObject): Boolean {
        val userName = event.text("userName").orEmpty()
        return when {
            userName.startsWith(STAND_IN_APPLE_PREFIX, ignoreCase = true) -> true
            userName.startsWith(STAND_IN_GOOGLE_PREFIX, ignoreCase = true) -> attributesOf(event)?.text("email_verified") == "true"
            else -> false
        }
    }

    private fun attributesOf(event: JsonObject?): JsonObject? = (event?.get("request") as? JsonObject)?.get("userAttributes") as? JsonObject

    private fun parse(eventJson: String): JsonObject? = try {
        Json.parseToJsonElement(eventJson) as? JsonObject
    } catch (_: Exception) {
        // The parser's message can quote the input, which holds the email address.
        null
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

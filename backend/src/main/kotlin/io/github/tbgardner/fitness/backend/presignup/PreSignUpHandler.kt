package io.github.tbgardner.fitness.backend.presignup

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import io.github.tbgardner.fitness.backend.federation.APPLE_PROVIDER_TYPE
import io.github.tbgardner.fitness.backend.federation.AppleTokens
import io.github.tbgardner.fitness.backend.federation.appleTokensFromEnvironment
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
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

/** Set to `true` on the stack that has the stand-in (ARCH-004 D-8): only then are its provider prefixes known. */
const val ENV_STAND_IN = "STAND_IN_PROVIDERS"

private const val CONFIRMED = "CONFIRMED"
private const val UNCONFIRMED = "UNCONFIRMED"

/** The message of a refused provider sign-in. It names no email address and no provider id. */
const val PROVIDER_SIGN_IN_REFUSED_MESSAGE = "This provider sign-in is not accepted."

/** The message of a password sign-up refused because the email has a provider account or a disabled one (ARCH-004 D-3 case 1). */
const val ACCOUNT_EXISTS_MESSAGE = "ACCOUNT_EXISTS"

/** The trigger source of a password sign-up. */
private const val PASSWORD_SIGN_UP = "PreSignUp_SignUp"

/** Thrown to make Cognito reject the sign-up: Cognito then creates no user. */
class SignUpRejectedException(message: String = MISSING_PRIVACY_VERSION_MESSAGE) : RuntimeException(message)

/**
 * Cognito pre-sign-up trigger (COMP-4, DES-001 D-7, ARCH-004 D-3): rejects every password sign-up whose `custom:privacy_version`
 * is missing or blank and lets every other one through unchanged. It checks only that a version is present, not which one.
 *
 * A provider sign-in (`PreSignUp_ExternalProvider`) has no version yet: the user accepts the notice after it (ARCH-004 D-4). It
 * follows D-3 case 2: (a) an email the provider does not report as verified is refused; (b) an account with that email that is
 * disabled refuses (a deletion has started); (c) a confirmed password account with a verified email, else a provider account, is
 * the destination the new identity is linked to; (d) an unconfirmed password account is deleted; (e) any other match is ignored;
 * (f) with no destination Cognito makes the account. The case taken is logged, never an email address or a provider id (NFR-2).
 * A call to the pool that fails refuses the sign-in: nothing is joined on a guess.
 *
 * An event it can't read is rejected too, with no part of the event in the message.
 *
 * The no-argument constructor, which Lambda calls at start-up, builds the Cognito client: start-up does not count towards the
 * function's 5-second limit. Built during the first provider sign-in, it took most of that limit (FLC-084).
 */
class PreSignUpHandler(
    private val providers: Providers,
    private val poolAccounts: (userPoolId: String) -> PoolAccounts,
    private val appleTokens: AppleTokens,
) : RequestStreamHandler {
    constructor() : this(
        Providers.forStack(System.getenv(ENV_STAND_IN) == "true"),
        poolAccountsWith { CognitoIdentityProviderClient.create() },
        appleTokensFromEnvironment(),
    )

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val event = input.readBytes().decodeToString()
        val root = parse(event)
        if (root?.text("triggerSource") == PROVIDER_SIGN_IN) {
            signInWithProvider(root, context)
        } else if (attributesOf(root)?.text(PRIVACY_VERSION_ATTRIBUTE).isNullOrBlank()) {
            context.logger.log("pre-sign-up: rejected: no privacy-notice version\n")
            throw SignUpRejectedException()
        } else {
            refuseWhenEmailBelongsToAProvider(root!!, context)
        }
        // Unchanged: Cognito takes the event back as the answer; the response fields keep their defaults.
        output.write(event.encodeToByteArray())
    }

    /**
     * D-3 case 1: a password sign-up is refused with [ACCOUNT_EXISTS_MESSAGE] when an account with the email belongs to a provider
     * or is disabled (BR-3, US-4.AC-6). Cognito itself refuses a second password account. A call to the pool that fails refuses the
     * sign-up: nothing is let through on a guess.
     */
    private fun refuseWhenEmailBelongsToAProvider(event: JsonObject, context: Context) {
        val email = attributesOf(event)?.text("email")
        // Without an address nothing can match.
        if (email.isNullOrBlank()) return
        val poolId = event.text("userPoolId")
        if (poolId.isNullOrBlank()) {
            context.logger.log("pre-sign-up: error: $PASSWORD_SIGN_UP\n")
            throw SignUpRejectedException(PROVIDER_SIGN_IN_REFUSED_MESSAGE)
        }
        val exists = try {
            poolAccounts(poolId).findByEmail(email).any { !it.enabled || providers.of(it.userName) != null }
        } catch (e: Exception) {
            // The SDK's message can quote the request, which holds the email address: log the class only.
            context.logger.log("pre-sign-up: error: $PASSWORD_SIGN_UP ${e.javaClass.simpleName}\n")
            throw SignUpRejectedException(PROVIDER_SIGN_IN_REFUSED_MESSAGE)
        }
        if (exists) {
            context.logger.log("pre-sign-up: refused-exists: $PASSWORD_SIGN_UP\n")
            throw SignUpRejectedException(ACCOUNT_EXISTS_MESSAGE)
        }
    }

    /**
     * A refused provider sign-in of an Apple user also deletes the refresh token that the inbound federation trigger just kept
     * (ARCH-004 D-6, AP-8, CP-004/BR-4): no account is made, so nothing would delete it later. A failed delete is logged by class
     * and never changes the refusal.
     */
    private fun signInWithProvider(event: JsonObject, context: Context) {
        try {
            decideProviderSignIn(event, context)
        } catch (e: SignUpRejectedException) {
            dropAppleToken(event.text("userName").orEmpty(), context)
            throw e
        }
    }

    private fun dropAppleToken(userName: String, context: Context) {
        val provider = providers.of(userName)?.takeIf { it.name == APPLE_PROVIDER_TYPE } ?: return
        try {
            appleTokens.delete(providers.idOf(userName, provider))
        } catch (e: Exception) {
            context.logger.log("pre-sign-up: error: apple-token-delete ${e.javaClass.simpleName}\n")
        }
    }

    private fun decideProviderSignIn(event: JsonObject, context: Context) {
        val userName = event.text("userName").orEmpty()
        val provider = providers.of(userName)
        val attributes = attributesOf(event)
        val verified = provider != null && (provider.alwaysVerified || attributes?.text("email_verified") == "true")
        if (provider == null || !verified) refuse(context, "refused-unverified")
        val email = attributes?.text("email")
        val poolId = event.text("userPoolId")
        // Without an address nothing can match: Cognito makes the account.
        if (email.isNullOrBlank()) return log(context, "new")
        if (poolId.isNullOrBlank()) refuse(context, "error")
        val case = try {
            decide(poolAccounts(poolId), email, provider, providers.idOf(userName, provider))
        } catch (e: Exception) {
            // The SDK's message can quote the request, which holds the email address: log the class only.
            context.logger.log("pre-sign-up: error: $PROVIDER_SIGN_IN ${e.javaClass.simpleName}\n")
            throw SignUpRejectedException(PROVIDER_SIGN_IN_REFUSED_MESSAGE)
        }
        if (case == "refused-disabled") refuse(context, case)
        log(context, case)
    }

    /** D-3 case 2 (b) to (f). Returns the case taken. */
    private fun decide(accounts: PoolAccounts, email: String, provider: Provider, id: String): String {
        val matches = accounts.findByEmail(email)
        if (matches.any { !it.enabled }) return "refused-disabled"
        val password = matches.filter { providers.of(it.userName) == null }
        val destination = password.firstOrNull { it.status == CONFIRMED && it.emailVerified == "true" }
            ?: matches.firstOrNull { providers.of(it.userName) != null && it.emailVerified != "false" }
        if (destination != null) {
            val destinationProvider = providers.of(destination.userName)
            val destinationId = destinationProvider?.let { providers.idOf(destination.userName, it) }
            accounts.link(destination, destinationProvider, destinationId, provider, id)
            return "joined"
        }
        val unconfirmed = password.filter { it.status == UNCONFIRMED }
        unconfirmed.forEach { accounts.delete(it.userName) }
        return if (unconfirmed.isEmpty()) "new" else "dropped-unverified"
    }

    private fun log(context: Context, case: String) = context.logger.log("pre-sign-up: $case: $PROVIDER_SIGN_IN\n")

    private fun refuse(context: Context, case: String): Nothing {
        log(context, case)
        throw SignUpRejectedException(PROVIDER_SIGN_IN_REFUSED_MESSAGE)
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

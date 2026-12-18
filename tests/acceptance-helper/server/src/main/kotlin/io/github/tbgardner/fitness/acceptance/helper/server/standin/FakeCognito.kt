package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/** Cognito's answer to an error: HTTP 400 with `__type` and `message`, as the COMP-1 client reads it (shared/.../auth/CognitoApi.kt). */
class CognitoError(val type: String, override val message: String = type) : Exception(type)

/**
 * A stand-in for the Cognito Identity Provider JSON API (PLAN-001/TASK-61): the actions the COMP-1 Cognito client makes, answered
 * from [StandInState] with the exception names DES-001 §3.1 maps. Codes go to the state instead of an email. There is no lockout
 * and no rate limit: the "too many attempts" cases need real Cognito and stay with the post-deployment run against dev.
 */
class FakeCognito(private val state: StandInState, private val tokens: TokenIssuer, private val poolName: String) {
    private val random = SecureRandom()
    private val challenges = HashMap<String, Challenge>()

    private class Challenge(val username: String, val publicA: BigInteger, val exchange: ServerSrp.Exchange, val secretBlock: String)

    /** Answers one request; [action] is the `X-Amz-Target` without its prefix. Throws [CognitoError]. */
    fun call(action: String, body: JsonObject): JsonObject = when (action) {
        "SignUp" -> signUp(body)
        "ConfirmSignUp" -> confirmSignUp(body)
        "ResendConfirmationCode" -> resend(body)
        "InitiateAuth" -> initiateAuth(body)
        "RespondToAuthChallenge" -> respondToChallenge(body)
        "RevokeToken" -> JsonObject(emptyMap()).also { state.revokeRefreshToken(body.string("Token").orEmpty()) }
        "ForgotPassword" -> forgotPassword(body)
        "ConfirmForgotPassword" -> confirmForgotPassword(body)
        else -> throw CognitoError("InvalidParameterException", "unsupported action")
    }

    private fun signUp(body: JsonObject): JsonObject {
        val email = body.string("Username") ?: throw CognitoError("InvalidParameterException")
        val attributes = (body["UserAttributes"] as? JsonArray).orEmpty().map { it.jsonObject }
            .associate { it.string("Name").orEmpty() to it.string("Value").orEmpty() }
        // The pre-sign-up trigger (DES-001 D-7): a sign-up without the privacy-notice attribute is refused.
        val version = attributes["custom:privacy_version"]?.takeIf { it.isNotBlank() }
            ?: throw CognitoError("UserLambdaValidationException", "PreSignUp failed")
        val password = body.string("Password").orEmpty()
        if (password.length < 8) throw CognitoError("InvalidPasswordException", "Password did not conform with policy")
        val user = StandInUser(username = email, password = password, privacyVersion = version)
        setPassword(user, password)
        if (!state.add(user)) throw CognitoError("UsernameExistsException", "User already exists")
        state.issueCode(email, CodeKind.VERIFY)
        return buildJsonObject {
            put("UserConfirmed", false)
            put("UserSub", user.userId)
            putJsonObject("CodeDeliveryDetails") { put("DeliveryMedium", "EMAIL") }
        }
    }

    private fun confirmSignUp(body: JsonObject): JsonObject {
        val user = state.user(body.string("Username").orEmpty()) ?: throw CognitoError("UserNotFoundException")
        if (user.confirmed) throw CognitoError("NotAuthorizedException", "User cannot be confirmed. Current status is CONFIRMED")
        if (state.newestCode(user.username.lowercase(), CodeKind.VERIFY)?.code != body.string("ConfirmationCode")) {
            throw CognitoError("CodeMismatchException", "Invalid verification code provided, please try again.")
        }
        user.confirmed = true
        return JsonObject(emptyMap())
    }

    private fun resend(body: JsonObject): JsonObject {
        val user = state.user(body.string("Username").orEmpty()) ?: throw CognitoError("UserNotFoundException")
        if (user.confirmed) throw CognitoError("InvalidParameterException", "User is already confirmed.")
        state.issueCode(user.username, CodeKind.VERIFY)
        return buildJsonObject { putJsonObject("CodeDeliveryDetails") { put("DeliveryMedium", "EMAIL") } }
    }

    private fun forgotPassword(body: JsonObject): JsonObject {
        // Cognito pretends to send a code to an unknown or unverified email ("prevent user existence errors").
        state.user(body.string("Username").orEmpty())?.takeIf { it.confirmed }?.let { state.issueCode(it.username, CodeKind.RESET) }
        return buildJsonObject { putJsonObject("CodeDeliveryDetails") { put("DeliveryMedium", "EMAIL") } }
    }

    private fun confirmForgotPassword(body: JsonObject): JsonObject {
        val user = state.user(body.string("Username").orEmpty())?.takeIf { it.confirmed } ?: throw CognitoError("UserNotFoundException")
        if (state.newestCode(user.username.lowercase(), CodeKind.RESET)?.code != body.string("ConfirmationCode")) {
            throw CognitoError("CodeMismatchException", "Invalid verification code provided, please try again.")
        }
        val password = body.string("Password").orEmpty()
        if (password.length < 8) throw CognitoError("InvalidPasswordException", "Password did not conform with policy")
        setPassword(user, password)
        return JsonObject(emptyMap())
    }

    /**
     * FLC-046: the stand-in's prepareFixedAccount. Keeps a verified account with this password; otherwise removes the account (if
     * any) and adds it again, verified, as a sign-up and confirmation would. True when it was added.
     */
    fun prepareFixedAccount(email: String, password: String, privacyVersion: String): Boolean {
        state.user(email)?.let { if (it.confirmed && it.enabled && it.password == password) return false }
        state.remove(email)
        val user = StandInUser(username = email, password = password, privacyVersion = privacyVersion)
        setPassword(user, password)
        user.confirmed = true
        check(state.add(user)) { "the account was added meanwhile" }
        return true
    }

    private fun setPassword(user: StandInUser, password: String) {
        user.password = password
        user.salt = ByteArray(16).also { random.nextBytes(it) }
        user.verifier = ServerSrp.verifier(poolName, user.username, password, user.salt)
    }

    private fun initiateAuth(body: JsonObject): JsonObject {
        val parameters = body["AuthParameters"] as? JsonObject ?: throw CognitoError("InvalidParameterException")
        return when (body.string("AuthFlow")) {
            "USER_SRP_AUTH" -> startSrp(parameters)
            "REFRESH_TOKEN_AUTH" -> {
                val user = state.refreshTokenUser(parameters.string("REFRESH_TOKEN").orEmpty())?.takeIf { it.enabled }
                    ?: throw CognitoError("NotAuthorizedException", "Invalid Refresh Token")
                buildJsonObject { put("AuthenticationResult", tokens.authenticationResult(user, refreshToken = null)) }
            }
            else -> throw CognitoError("InvalidParameterException", "unsupported flow")
        }
    }

    private fun startSrp(parameters: JsonObject): JsonObject {
        val user = state.user(parameters.string("USERNAME").orEmpty())?.takeIf { it.enabled }
            ?: throw CognitoError("NotAuthorizedException", "Incorrect username or password.")
        val publicA = BigInteger(parameters.string("SRP_A").orEmpty().ifEmpty { "0" }, 16)
        val exchange = ServerSrp.Exchange(user.verifier, BigInteger(1, ByteArray(64).also { random.nextBytes(it) }))
        val secretBlock = Base64.getEncoder().encodeToString(ByteArray(32).also { random.nextBytes(it) })
        synchronized(challenges) { challenges[user.username.lowercase()] = Challenge(user.username, publicA, exchange, secretBlock) }
        return buildJsonObject {
            put("ChallengeName", "PASSWORD_VERIFIER")
            putJsonObject("ChallengeParameters") {
                put("USER_ID_FOR_SRP", user.username)
                put("SECRET_BLOCK", secretBlock)
                put("SALT", user.salt.joinToString("") { "%02x".format(it) })
                put("SRP_B", exchange.publicB.toString(16))
                put("USERNAME", user.username)
            }
        }
    }

    private fun respondToChallenge(body: JsonObject): JsonObject {
        val responses = body["ChallengeResponses"] as? JsonObject ?: throw CognitoError("InvalidParameterException")
        val username = responses.string("USERNAME").orEmpty().lowercase()
        val challenge = synchronized(challenges) { challenges.remove(username) }
        val user = state.user(username)
        val wrong = CognitoError("NotAuthorizedException", "Incorrect username or password.")
        if (challenge == null || user == null || challenge.secretBlock != responses.string("PASSWORD_CLAIM_SECRET_BLOCK")) throw wrong
        val key = challenge.exchange.passwordKey(challenge.publicA) ?: throw wrong
        val expected = Base64.getEncoder().encodeToString(
            ServerSrp.hmac(
                key,
                poolName.encodeToByteArray(),
                user.username.encodeToByteArray(),
                Base64.getDecoder().decode(challenge.secretBlock),
                responses.string("TIMESTAMP").orEmpty().encodeToByteArray(),
            ),
        )
        if (expected != responses.string("PASSWORD_CLAIM_SIGNATURE")) throw wrong
        if (!user.confirmed) throw CognitoError("UserNotConfirmedException", "User is not confirmed.")
        return buildJsonObject {
            put("AuthenticationResult", tokens.authenticationResult(user, refreshToken = state.newRefreshToken(user.username)))
        }
    }

    companion object {
        fun parse(text: String): JsonObject = if (text.isBlank()) JsonObject(emptyMap()) else Json.parseToJsonElement(text).jsonObject

        fun errorBody(error: CognitoError): String = buildJsonObject {
            put("__type", error.type)
            put("message", error.message)
        }.toString()

        @Suppress("unused")
        fun newId(): String = UUID.randomUUID().toString()
    }
}

internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

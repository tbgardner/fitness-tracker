package io.github.tbgardner.fitness.shared.auth

import io.github.tbgardner.fitness.shared.auth.srp.SRP_PRIVATE_BYTES
import io.github.tbgardner.fitness.shared.auth.srp.SrpExchange
import io.github.tbgardner.fitness.shared.auth.srp.hmacSha256
import io.github.tbgardner.fitness.shared.auth.srp.secureRandomBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Instant

private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** The TIMESTAMP of a password claim: `Sun Dec 6 09:05:03 UTC 2026`, in English whatever the device's language. */
internal fun srpTimestamp(now: Instant): String {
    val utc = now.toLocalDateTime(TimeZone.UTC)
    val time = listOf(utc.hour, utc.minute, utc.second).joinToString(":") { it.toString().padStart(2, '0') }
    return "${WEEKDAYS[utc.dayOfWeek.ordinal]} ${MONTHS[utc.month.number - 1]} ${utc.day} $time UTC ${utc.year}"
}

/** PASSWORD_CLAIM_SIGNATURE: HMAC of the pool name, the user id, the secret block and the timestamp, in Base64. */
internal fun passwordClaimSignature(
    key: ByteArray,
    poolName: String,
    userIdForSrp: String,
    secretBlock: String,
    timestamp: String,
): String = Base64.encode(
    hmacSha256(
        key,
        poolName.encodeToByteArray(),
        userIdForSrp.encodeToByteArray(),
        Base64.decode(secretBlock),
        timestamp.encodeToByteArray(),
    ),
)

/**
 * SRP sign-in (D-11): InitiateAuth with the public value, then RespondToAuthChallenge with the signed claim. The password is
 * used only on the device. Returns Cognito's `AuthenticationResult`.
 */
internal suspend fun CognitoApi.srpSignIn(config: CognitoConfig, email: String, password: String, clock: Clock): JsonObject {
    // The modular exponentiations are kept off the caller's (main) thread where the platform has others.
    val exchange = withContext(Dispatchers.Default) { SrpExchange(secureRandomBytes(SRP_PRIVATE_BYTES)) }
    val challenge =
        call(
            "InitiateAuth",
            buildJsonObject {
                put("ClientId", config.appClientId)
                put("AuthFlow", "USER_SRP_AUTH")
                putJsonObject("AuthParameters") {
                    put("USERNAME", email)
                    put("SRP_A", exchange.publicValue)
                }
            },
        )
    val name = challenge.string("ChallengeName")
    if (name != "PASSWORD_VERIFIER") throw CognitoException("UnexpectedChallenge")
    val parameters = challenge["ChallengeParameters"] as? JsonObject ?: throw CognitoException("UnreadableAnswer")

    fun parameter(key: String) = parameters.string(key) ?: throw CognitoException("UnreadableAnswer")
    val userId = parameter("USER_ID_FOR_SRP")
    val secretBlock = parameter("SECRET_BLOCK")
    val salt = parameter("SALT")
    val serverValue = parameter("SRP_B")
    val poolName = config.userPoolId.substringAfter('_')
    val timestamp = srpTimestamp(clock.now())
    val signature =
        withContext(Dispatchers.Default) {
            val key = exchange.passwordKey(poolName, userId, password, salt, serverValue) ?: throw CognitoException("InvalidSrpValues")
            passwordClaimSignature(key, poolName, userId, secretBlock, timestamp)
        }

    val answer =
        call(
            "RespondToAuthChallenge",
            buildJsonObject {
                put("ClientId", config.appClientId)
                put("ChallengeName", "PASSWORD_VERIFIER")
                putJsonObject("ChallengeResponses") {
                    put("USERNAME", userId)
                    put("PASSWORD_CLAIM_SECRET_BLOCK", secretBlock)
                    put("PASSWORD_CLAIM_SIGNATURE", signature)
                    put("TIMESTAMP", timestamp)
                }
            },
        )
    return answer["AuthenticationResult"] as? JsonObject ?: throw CognitoException("UnexpectedChallenge")
}

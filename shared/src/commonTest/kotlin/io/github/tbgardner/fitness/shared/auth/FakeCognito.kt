package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Instant

internal val TEST_CONFIG = CognitoConfig(region = "eu-central-1", userPoolId = "eu-central-1_Example123", appClientId = "example-client")

internal const val EMAIL = "test.user@example.com"
internal const val PASSWORD = "Lift2026"
internal const val USER_ID = "00000000-0000-4000-8000-000000000001"

internal val NOW = Instant.parse("2026-12-06T09:00:00Z")

internal class FixedClock(var time: Instant = NOW) : Clock {
    override fun now(): Instant = time
}

/** An unsigned made-up token with these claims. */
internal fun token(claims: String): String {
    val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    return listOf("{}", claims, "signature").joinToString(".") { base64.encode(it.encodeToByteArray()) }
}

internal fun accessTokenExpiring(secondsFromNow: Long): String = token("""{"exp":${NOW.epochSeconds + secondsFromNow}}""")

internal val ID_TOKEN = token("""{"sub":"$USER_ID","email":"$EMAIL"}""")

/** A faked answer of Cognito. */
internal sealed interface Answer {
    data class Ok(val body: String = "{}") : Answer

    data class Error(val code: String, val message: String = "") : Answer

    data object Unreachable : Answer
}

internal class Request(val action: String, val body: JsonObject, val text: String)

/** Cognito faked behind the HTTP engine. [answers] gives the answer of an action; every request is recorded. */
internal class FakeCognito(var answers: (Request) -> Answer = ::signInAnswers) {
    val requests = mutableListOf<Request>()
    val logged = mutableListOf<String>()
    val clock = FixedClock()

    val actions: List<String> get() = requests.map { it.action }

    private val engine =
        MockEngine { data ->
            val text = (data.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            val action = data.headers["X-Amz-Target"]!!.removePrefix("AWSCognitoIdentityProviderService.")
            val request = Request(action, Json.parseToJsonElement(text).jsonObject, text)
            requests += request
            when (val answer = answers(request)) {
                is Answer.Ok -> respond(answer.body)
                is Answer.Error ->
                    respond("""{"__type":"${answer.code}","message":"${answer.message}"}""", HttpStatusCode.BadRequest)
                Answer.Unreachable -> throw IllegalStateException("connection refused")
            }
        }

    fun client(storage: TokenStorage = InMemoryTokenStorage()): CognitoClient =
        DefaultCognitoClient(TEST_CONFIG, storage, engine, clock) { logged += it }
}

internal const val CHALLENGE =
    """{"ChallengeName":"PASSWORD_VERIFIER","ChallengeParameters":{"USER_ID_FOR_SRP":"$USER_ID","SALT":"0a1b2c3d",""" +
        """"SECRET_BLOCK":"c2VjcmV0","SRP_B":"5f3a9c"}}"""

internal fun authenticationResult(accessToken: String, refreshToken: String?): String {
    val refresh = refreshToken?.let { ""","RefreshToken":"$it"""" }.orEmpty()
    return """{"AuthenticationResult":{"AccessToken":"$accessToken","IdToken":"$ID_TOKEN"$refresh}}"""
}

/** The answers of a successful sign-in; every other action succeeds with an empty body. */
internal fun signInAnswers(request: Request): Answer = when (request.action) {
    "InitiateAuth" -> Answer.Ok(CHALLENGE)
    "RespondToAuthChallenge" -> Answer.Ok(authenticationResult(accessTokenExpiring(3600), "refresh-1"))
    else -> Answer.Ok()
}

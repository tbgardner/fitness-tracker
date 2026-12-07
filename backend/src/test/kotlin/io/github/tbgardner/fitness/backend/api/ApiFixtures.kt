package io.github.tbgardner.fitness.backend.api

import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.profile.GetProfile
import io.github.tbgardner.fitness.backend.profile.ProfileStore
import io.github.tbgardner.fitness.shared.model.Profile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import kotlin.time.Clock
import kotlin.time.Instant

const val USER_ID = "00000000-0000-4000-8000-000000000001"
const val EMAIL = "lifter@example.com"
val SIGNED_UP_AT = Instant.parse("2026-11-19T16:45:00Z")
val NOW = Instant.parse("2026-12-07T08:00:00Z")

val ACCESS_CLAIMS = mapOf("token_use" to "access", "sub" to USER_ID, "username" to USER_ID)

class InMemoryProfileStore : ProfileStore {
    val items = mutableMapOf<String, Profile>()

    override fun find(userId: String) = items[userId]

    override fun create(profile: Profile): Boolean = items.putIfAbsent(profile.userId, profile) == null
}

class FakeAccounts(
    private val accounts: MutableMap<String, Account> = mutableMapOf(USER_ID to Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT)),
) : AccountDirectory {
    val asked = mutableListOf<String>()

    override fun find(username: String): Account? {
        asked += username
        return accounts[username]
    }
}

val fixedClock = object : Clock {
    override fun now() = NOW
}

fun handler(store: ProfileStore = InMemoryProfileStore(), accounts: AccountDirectory = FakeAccounts()) =
    ApiHandler(apiRouter(GetProfile(EnsureProfile(store, accounts, fixedClock))))

/** An API Gateway HTTP API event, payload format 2.0, as far as the router reads it. */
fun event(claims: Map<String, String>? = ACCESS_CLAIMS, routeKey: String = "GET /profile"): String = buildJsonObject {
    put("version", "2.0")
    put("routeKey", routeKey)
    putJsonObject("headers") { put("authorization", "Bearer header.payload.signature") }
    putJsonObject("requestContext") {
        put("requestId", "request-1")
        if (claims != null) {
            putJsonObject("authorizer") { putJsonObject("jwt") { putJsonObject("claims") { claims.forEach { put(it.key, it.value) } } } }
        }
    }
}.toString()

class Answer(val status: Int, val body: String, val raw: JsonObject, val log: String)

fun ApiHandler.call(event: String = event()): Answer {
    val output = ByteArrayOutputStream()
    val logged = StringBuilder()
    handleRequest(event.byteInputStream(), output, FakeContext(logged))
    val raw = Json.parseToJsonElement(output.toString(Charsets.UTF_8)).jsonObject
    return Answer(raw.getValue("statusCode").jsonPrimitive.int, raw.getValue("body").jsonPrimitive.content, raw, logged.toString())
}

private class FakeContext(private val sink: StringBuilder) : Context {
    override fun getLogger(): LambdaLogger = object : LambdaLogger {
        override fun log(message: String) {
            sink.append(message)
        }

        override fun log(message: ByteArray) {
            sink.append(message.decodeToString())
        }
    }

    override fun getAwsRequestId() = "invocation"

    override fun getLogGroupName() = "group"

    override fun getLogStreamName() = "stream"

    override fun getFunctionName() = "api"

    override fun getFunctionVersion() = "1"

    override fun getInvokedFunctionArn() = "arn:aws:lambda:eu-central-1:000000000000:function:api"

    override fun getIdentity(): CognitoIdentity? = null

    override fun getClientContext(): ClientContext? = null

    override fun getRemainingTimeInMillis() = 10_000

    override fun getMemoryLimitInMB() = 1024
}

package io.github.tbgardner.fitness.acceptance.support

import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.backend.federation.DynamoDbAppleTokens
import io.github.tbgardner.fitness.backend.federation.InboundFederationHandler
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Nobody is logged in" after a provider sign-in: no tokens stored, session signed out. */
suspend fun assertNobodyLoggedIn(app: ProviderApp) {
    assertNull(app.storage.read(), "no tokens are stored")
    assertEquals(SessionState.SignedOut, app.client.session.value, "the session state is signed out")
}

/**
 * The attributes a provider account may hold (ARCH-004 D-2: the email, its verified flag and the provider's id in `identities`, plus
 * `sub` and, after the notice step, `custom:privacy_version`). Anything else is data about the user from the provider (CP-004/NFR-4).
 */
val PROVIDER_ACCOUNT_ATTRIBUTES: Set<String> = setOf("sub", "email", "email_verified", "identities", "custom:privacy_version")

/** Every attribute value of every item in the partition `USER#<sub>`, as text: for "not stored anywhere in the account's records". */
fun ProviderAccounts.recordTexts(sub: String): List<String> {
    val texts = mutableListOf<String>()
    var start: Map<String, AttributeValue>? = null
    do {
        val page = DevPool.dynamoDb.query {
            it.tableName(DevStack.DATA_TABLE_NAME)
                .keyConditionExpression("PK = :pk")
                .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("USER#$sub")))
                .consistentRead(true)
                .exclusiveStartKey(start)
        }
        page.items().forEach { item -> item.values.forEach { texts += it.toString() } }
        start = page.lastEvaluatedKey().takeIf { page.hasLastEvaluatedKey() && it.isNotEmpty() }
    } while (start != null)
    return texts
}

/** Fails, naming only which attribute, when [user] holds an attribute a provider account may not (CP-004/US-1.AC-5). */
fun assertOnlyProviderAttributes(user: PoolUser) {
    val extra = user.attributeNames - PROVIDER_ACCOUNT_ATTRIBUTES
    assertTrue(extra.isEmpty(), "the account holds attributes besides the email and the provider's id: $extra")
}

/**
 * The inbound federation trigger of ARCH-004 D-6 (COMP-6, package `federation`), run in the test JVM against the dev table with a
 * synthetic event (TST-004 strategy: integration; TC-1.5.2, TC-6.3.2). The test role may PutItem on `APPLETOKEN#*` for it (ARCH-004 §9).
 * Returns the trigger's answer (Cognito's shape: the event with the answer in `response`), so a test can assert on
 * `userAttributesToMap`. The trigger's log goes to standard output, where [LogCapture] reads it.
 */
object FederationTrigger {
    @Suppress("RedundantSuspendModifier")
    suspend fun invoke(event: JsonObject): JsonObject {
        val handler = InboundFederationHandler(DynamoDbAppleTokens(DevPool.dynamoDb, DevStack.DATA_TABLE_NAME))
        val output = ByteArrayOutputStream()
        handler.handleRequest(event.toString().byteInputStream(), output, StdoutContext)
        return Json.parseToJsonElement(output.toString(Charsets.UTF_8)).jsonObject
    }

    /** A Lambda context for the handler: only its logger is used, and it writes to standard output as Lambda's log does. */
    private object StdoutContext : Context {
        override fun getAwsRequestId() = "synthetic"
        override fun getLogGroupName() = "synthetic"
        override fun getLogStreamName() = "synthetic"
        override fun getFunctionName() = "inbound-federation"
        override fun getFunctionVersion() = "1"
        override fun getInvokedFunctionArn() = "synthetic"
        override fun getIdentity(): CognitoIdentity? = null
        override fun getClientContext(): ClientContext? = null
        override fun getRemainingTimeInMillis() = 5_000
        override fun getMemoryLimitInMB() = 512
        override fun getLogger() = object : LambdaLogger {
            override fun log(message: String) = print(message)

            override fun log(message: ByteArray) = print(message.decodeToString())
        }
    }
}

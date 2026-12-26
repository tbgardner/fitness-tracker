package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlinx.serialization.json.JsonObject
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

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
 * synthetic event (TST-004 strategy: integration; TC-1.5.2). The acceptance classpath has no COMP-6 code and the trigger does not exist
 * yet, so this fails with "not implemented" until the task that builds the trigger connects it. Returns the event with the trigger's
 * answer in `response` (Cognito's shape), so a test can assert on `userAttributesToMap`.
 */
object FederationTrigger {
    @Suppress("UNUSED_PARAMETER")
    suspend fun invoke(event: JsonObject): JsonObject {
        fail("not implemented: the inbound federation trigger (ARCH-004 D-6) is not on the acceptance test classpath")
    }
}

package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import kotlin.test.assertIs

/*
 * Support for the cases of rest settings (PLAN-006/TASK-7; TST-006 strategy, integration level; ARCH-006 §5.2).
 *
 * Nothing here calls an operation of this change: the helpers work before getRestSettings, setRestTimer and setRestTime are deployed.
 * They put and read the items of ARCH-006 §5.2 directly, through the test role, for a fixed account's partition:
 *   rest timer setting   PK = USER#<sub>, SK = REST#TIMER                    `on` (BOOL), `changedAt` (S)
 *   own rest time        PK = USER#<sub>, SK = REST#EXERCISE#<exerciseId>     `seconds` (N), `changedAt` (S)
 * The fixed account's fixture removes them with every other item but the profile (FixedAccounts.clearData).
 */

/** The sort key of the rest timer setting item. */
const val REST_TIMER_SORT_KEY = "REST#TIMER"

/** The prefix of the sort keys of the own rest times; the exercise id follows. */
const val REST_EXERCISE_PREFIX = "REST#EXERCISE#"

/**
 * A second session of the same account: a second login, with its own tokens and its own client, as a second device has
 * (TST-006 integration: "two sessions"). Closed when [block] ends. The calling user's own session is untouched.
 */
suspend fun <T> ApiUser.inSecondSession(block: suspend ApiUser.() -> T): T {
    val second = App()
    assertIs<AuthResult.Success<*>>(second.client.signIn(email, CASE_PASSWORD), "given: the second session logs in")
    val client = FitnessApiClient(
        DevStack.API_URL,
        AccessTokenProvider { (second.client.accessToken() as? AuthResult.Success)?.value?.value },
    )
    try {
        return ApiUser(email, second, client).block()
    } finally {
        client.close()
    }
}

/** Puts the rest timer setting item of [sub] (ARCH-006 §5.2). [changedAt] is sortable UTC text, such as `2026-12-28T10:00:00Z`. */
fun putRestTimerItem(sub: String, on: Boolean, changedAt: String) {
    batchPut(
        listOf(
            mapOf(
                "PK" to AttributeValue.fromS("USER#$sub"),
                "SK" to AttributeValue.fromS(REST_TIMER_SORT_KEY),
                "on" to AttributeValue.fromBool(on),
                "changedAt" to AttributeValue.fromS(changedAt),
            ),
        ),
    )
}

/** Puts the own rest time item of [sub] for [exerciseId] (ARCH-006 §5.2). */
fun putRestTimeItem(sub: String, exerciseId: String, seconds: Int, changedAt: String) {
    batchPut(
        listOf(
            mapOf(
                "PK" to AttributeValue.fromS("USER#$sub"),
                "SK" to AttributeValue.fromS(REST_EXERCISE_PREFIX + exerciseId),
                "seconds" to AttributeValue.fromN(seconds.toString()),
                "changedAt" to AttributeValue.fromS(changedAt),
            ),
        ),
    )
}

/** Puts the rest timer setting and one own rest time per entry of [times] for this account (see [putRestTimerItem]). */
fun ApiUser.putRestItems(on: Boolean, times: Map<String, Int>, changedAt: String) {
    val sub = sub()
    putRestTimerItem(sub, on, changedAt)
    times.forEach { (exerciseId, seconds) -> putRestTimeItem(sub, exerciseId, seconds, changedAt) }
}

/** The sort keys of the items of [sub]'s partition that belong to rest settings, sorted, read consistently. */
fun restSortKeys(sub: String): List<String> = sortKeysOf(sub).filter { it == REST_TIMER_SORT_KEY || it.startsWith(REST_EXERCISE_PREFIX) }

/** Every sort key of [sub]'s partition, sorted, read consistently. */
fun sortKeysOf(sub: String): List<String> {
    val keys = mutableListOf<String>()
    var start: Map<String, AttributeValue>? = null
    do {
        val page =
            DevPool.dynamoDb.query {
                it.tableName(DevStack.DATA_TABLE_NAME)
                    .keyConditionExpression("PK = :pk")
                    .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("USER#$sub")))
                    .projectionExpression("SK")
                    .consistentRead(true)
                    .exclusiveStartKey(start)
            }
        page.items().forEach { keys += it.getValue("SK").s() }
        start = page.lastEvaluatedKey().takeIf { page.hasLastEvaluatedKey() && it.isNotEmpty() }
    } while (start != null)
    return keys.sorted()
}

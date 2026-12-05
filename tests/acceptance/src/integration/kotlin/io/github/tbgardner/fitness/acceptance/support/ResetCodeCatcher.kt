package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import kotlinx.coroutines.delay
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** The password-reset codes (`RESET#`) of the dev code catcher's table (DES-001 §10, TST-001 test_data: Codes). */
object ResetCodeCatcher {
    private const val RESET = "RESET#"

    /** The newest reset code of [email], or null: one descending, strongly consistent query. */
    fun newestResetCode(email: String): StoredCode? {
        val item =
            DevPool.dynamoDb.query {
                it.tableName(DevStack.CODE_TABLE_NAME)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :kind)")
                    .expressionAttributeValues(
                        mapOf(":pk" to AttributeValue.fromS(email.lowercase()), ":kind" to AttributeValue.fromS(RESET)),
                    )
                    .scanIndexForward(false)
                    .consistentRead(true)
                    .limit(1)
            }.items().firstOrNull() ?: return null
        val code = item["code"]?.s() ?: return null
        return StoredCode(code, item.getValue("SK").s().removePrefix(RESET))
    }

    /** Waits until a reset code newer than [previous] is stored for [email] and returns it. Fails after the arrival timeout. */
    suspend fun awaitNewResetCode(email: String, previous: StoredCode?, what: String): StoredCode {
        val start = TimeSource.Monotonic.markNow()
        while (start.elapsedNow() < CodeCatcher.ARRIVAL_TIMEOUT) {
            val newest = newestResetCode(email)
            if (newest != null && newest.storedAt != previous?.storedAt) return newest
            delay(1.seconds)
        }
        fail("$what: no new reset code was stored within ${CodeCatcher.ARRIVAL_TIMEOUT}")
    }
}

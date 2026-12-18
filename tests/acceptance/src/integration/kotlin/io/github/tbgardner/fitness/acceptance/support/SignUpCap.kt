package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import org.junit.AssumptionViolatedException
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * The monthly cap on new test users (TST-001 test_data: Monthly cap, FLC-047). Before a test signs up a brand-new user it reads the
 * month's sign-ups in the dev pool, the code catcher's counter (DES-001 §10, through the test role); at the cap (acceptance.signUpCap,
 * default 9000) the test is skipped, so no new user is made. A skipped required case leaves the acceptance gate failed.
 */
object SignUpCap {
    /** Skips the calling test when the month's sign-ups have reached the cap. */
    fun requireRoom() {
        val count = thisMonth()
        if (count >= DevStack.SIGN_UP_CAP) {
            val next = YearMonth.now(ZoneOffset.UTC).plusMonths(1).atDay(1)
            throw AssumptionViolatedException(
                "monthly test sign-up cap reached ($count/${DevStack.SIGN_UP_CAP}): no new test users until $next",
            )
        }
    }

    /** The count item `SIGNUPS` / `yyyy-MM` (UTC) in `fitness-test-codes-dev`; 0 when there is none yet. */
    private fun thisMonth(): Int {
        val month = YearMonth.now(ZoneOffset.UTC).toString()
        val item =
            DevPool.dynamoDb.query {
                it.tableName(DevStack.CODE_TABLE_NAME)
                    .keyConditionExpression("PK = :pk AND SK = :month")
                    .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("SIGNUPS"), ":month" to AttributeValue.fromS(month)))
                    .consistentRead(true)
            }.items().firstOrNull() ?: return 0
        return item["count"]?.n()?.toInt() ?: 0
    }
}

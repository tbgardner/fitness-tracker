package io.github.tbgardner.fitness.backend.rest

import io.github.tbgardner.fitness.backend.profile.profileKey
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException
import kotlin.time.Instant

private const val CONDITION_FAILED = "ConditionalCheckFailed"
private const val REST_PREFIX = "REST#"
private const val TIMER_SORT_KEY = "REST#TIMER"
private const val EXERCISE_PREFIX = "REST#EXERCISE#"

/** The positions of the profile check and of the put in the transaction, as its cancellation reasons are listed. */
private const val PROFILE_CHECK = 0
private const val PUT = 1

/** The text a moment is stored as: UTC and whole seconds, which sorts like the moment (ARCH-006 §5.2). */
internal fun sortable(moment: Instant): String = Instant.fromEpochSeconds(moment.epochSeconds).toString()

/** The rest timer and own rest time items of ARCH-006 §5.2, under `PK` = `USER#<userId>`. */
class DynamoDbRestStore(private val client: DynamoDbClient, private val tableName: String) : RestStore {
    override fun read(userId: String): KeptRest {
        var timerOn = false
        val own = mutableMapOf<String, Int>()
        var startKey: Map<String, AttributeValue>? = null
        do {
            // Consistent, so that a change is read as soon as its write has been answered (ARCH-006 AP-1).
            val page =
                client.query(
                    QueryRequest.builder()
                        .tableName(tableName)
                        .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                        .expressionAttributeValues(
                            mapOf(":pk" to AttributeValue.fromS(partitionKey(userId)), ":prefix" to AttributeValue.fromS(REST_PREFIX)),
                        ).consistentRead(true)
                        .exclusiveStartKey(startKey)
                        .build(),
                )
            for (item in page.items()) {
                val sortKey = item.getValue("SK").s()
                when {
                    sortKey == TIMER_SORT_KEY -> timerOn = item.getValue("on").bool()
                    sortKey.startsWith(EXERCISE_PREFIX) -> own[sortKey.removePrefix(EXERCISE_PREFIX)] = item.getValue("seconds").n().toInt()
                }
            }
            startKey = if (page.hasLastEvaluatedKey()) page.lastEvaluatedKey() else null
        } while (startKey != null)
        return KeptRest(timerOn, own)
    }

    override fun keepTimer(userId: String, on: Boolean, changedAt: Instant): KeepResult =
        keep(userId, TIMER_SORT_KEY, changedAt, "on" to AttributeValue.fromBool(on))

    override fun keepTime(userId: String, exerciseId: String, seconds: Int, changedAt: Instant): KeepResult =
        keep(userId, EXERCISE_PREFIX + exerciseId, changedAt, "seconds" to AttributeValue.fromN(seconds.toString()))

    /** ARCH-006 AP-2: the put holds unless there is a newer item; a put that does not hold is no error. */
    private fun keep(userId: String, sortKey: String, changedAt: Instant, value: Pair<String, AttributeValue>): KeepResult {
        val profileExists =
            TransactWriteItem.builder()
                .conditionCheck { it.tableName(tableName).key(profileKey(userId)).conditionExpression("attribute_exists(PK)") }
                .build()
        val item =
            mapOf(
                "PK" to AttributeValue.fromS(partitionKey(userId)),
                "SK" to AttributeValue.fromS(sortKey),
                value.first to value.second,
                "changedAt" to AttributeValue.fromS(sortable(changedAt)),
            )
        val put =
            TransactWriteItem.builder()
                .put {
                    it.tableName(tableName).item(item)
                        .conditionExpression("attribute_not_exists(PK) OR changedAt <= :changedAt")
                        .expressionAttributeValues(mapOf(":changedAt" to AttributeValue.fromS(sortable(changedAt))))
                }.build()
        return try {
            client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(profileExists, put).build())
            KeepResult.KEPT
        } catch (e: TransactionCanceledException) {
            val reasons = e.cancellationReasons().map { it.code() }
            // The profile comes first: for a user without one, a newer item that is not swept yet says nothing.
            when (CONDITION_FAILED) {
                reasons.getOrNull(PROFILE_CHECK) -> KeepResult.NO_PROFILE
                reasons.getOrNull(PUT) -> KeepResult.NEWER_KEPT
                else -> throw e
            }
        }
    }

    private fun partitionKey(userId: String) = "USER#$userId"
}

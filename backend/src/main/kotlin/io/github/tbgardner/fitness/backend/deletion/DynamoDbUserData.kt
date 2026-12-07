package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.profile.profileKey
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.WriteRequest

/** The most requests one `BatchWriteItem` takes. */
private const val BATCH_SIZE = 25

/** How often a batch is sent before the run fails, and the first wait before sending it again; the wait doubles each time. */
private const val BATCH_ATTEMPTS = 8
private const val FIRST_BACKOFF_MILLIS = 50L

/** The items under `PK` = `USER#<userId>` of the table (DES-001 §5.2). */
class DynamoDbUserData(
    private val client: DynamoDbClient,
    private val tableName: String,
    private val pause: (Long) -> Unit = Thread::sleep,
) : UserData {
    override fun deleteProfile(userId: String) {
        client.deleteItem(DeleteItemRequest.builder().tableName(tableName).key(profileKey(userId)).build())
    }

    override fun deleteAll(userId: String) {
        var startKey: Map<String, AttributeValue>? = null
        do {
            // Consistent, so that a write committed just before the profile was deleted is found too.
            val page =
                client.query(
                    QueryRequest.builder()
                        .tableName(tableName)
                        .keyConditionExpression("PK = :pk")
                        .expressionAttributeValues(mapOf(":pk" to profileKey(userId).getValue("PK")))
                        .projectionExpression("PK, SK")
                        .consistentRead(true)
                        .exclusiveStartKey(startKey)
                        .build(),
                )
            page.items().chunked(BATCH_SIZE).forEach(::delete)
            startKey = if (page.hasLastEvaluatedKey()) page.lastEvaluatedKey() else null
        } while (startKey != null)
    }

    /** Deletes the items with [keys], sending again what DynamoDB left unprocessed. */
    private fun delete(keys: List<Map<String, AttributeValue>>) {
        var pending = keys.map { key -> WriteRequest.builder().deleteRequest { it.key(key) }.build() }
        repeat(BATCH_ATTEMPTS) { attempt ->
            if (attempt > 0) pause(FIRST_BACKOFF_MILLIS shl (attempt - 1))
            val response = client.batchWriteItem(BatchWriteItemRequest.builder().requestItems(mapOf(tableName to pending)).build())
            pending = response.unprocessedItems()[tableName].orEmpty()
            if (pending.isEmpty()) return
        }
        error("items were left unprocessed after $BATCH_ATTEMPTS attempts")
    }
}

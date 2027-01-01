package io.github.tbgardner.fitness.backend.api

import io.github.tbgardner.fitness.backend.rest.DynamoDbRestStore
import io.github.tbgardner.fitness.backend.rest.KeepResult
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.CancellationReason
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.QueryResponse
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

// PLAN-006/TASK-12: the requests of the rest operations to DynamoDB (ARCH-006 §5.2, AP-1, AP-2).
class DynamoDbRestStoreTest {
    private class FakeTable(
        private val cancelled: List<String>? = null,
        private val items: List<Map<String, AttributeValue>> = emptyList(),
    ) : DynamoDbClient {
        val writes = mutableListOf<TransactWriteItemsRequest>()
        val queries = mutableListOf<QueryRequest>()

        override fun transactWriteItems(request: TransactWriteItemsRequest): TransactWriteItemsResponse {
            writes += request
            cancelled?.let { codes ->
                throw TransactionCanceledException.builder()
                    .cancellationReasons(codes.map { CancellationReason.builder().code(it).build() })
                    .build()
            }
            return TransactWriteItemsResponse.builder().build()
        }

        override fun query(request: QueryRequest): QueryResponse {
            queries += request
            return QueryResponse.builder().items(items).build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    private val at = Instant.parse("2026-12-28T10:00:00.750Z")

    @Test
    fun aTimeIsPutAfterAProfileCheckOnConditionThatNoNewerOneIsKept() {
        val table = FakeTable()

        assertEquals(KeepResult.KEPT, DynamoDbRestStore(table, "fitness-dev").keepTime("u1", "back-squat", 120, at))

        val (check, put) = table.writes.single().transactItems()
        assertEquals("attribute_exists(PK)", check.conditionCheck().conditionExpression())
        assertEquals("USER#u1", check.conditionCheck().key().getValue("PK").s())
        assertEquals("PROFILE", check.conditionCheck().key().getValue("SK").s())
        assertEquals("attribute_not_exists(PK) OR changedAt <= :changedAt", put.put().conditionExpression())
        assertEquals("2026-12-28T10:00:00Z", put.put().expressionAttributeValues().getValue(":changedAt").s())
        assertEquals("USER#u1", put.put().item().getValue("PK").s())
        assertEquals("REST#EXERCISE#back-squat", put.put().item().getValue("SK").s())
        assertEquals("120", put.put().item().getValue("seconds").n())
        assertEquals("2026-12-28T10:00:00Z", put.put().item().getValue("changedAt").s())
    }

    @Test
    fun theTimerIsPutUnderItsOwnSortKey() {
        val table = FakeTable()

        DynamoDbRestStore(table, "fitness-dev").keepTimer("u1", true, at)

        val put = table.writes.single().transactItems()[1].put()
        assertEquals("REST#TIMER", put.item().getValue("SK").s())
        assertEquals(true, put.item().getValue("on").bool())
    }

    @Test
    fun aFailedPutConditionIsNoErrorAndAFailedProfileCheckIsNoProfile() {
        assertEquals(
            KeepResult.NEWER_KEPT,
            DynamoDbRestStore(FakeTable(listOf("None", "ConditionalCheckFailed")), "t").keepTimer("u1", true, at),
        )
        assertEquals(
            KeepResult.NO_PROFILE,
            DynamoDbRestStore(FakeTable(listOf("ConditionalCheckFailed", "ConditionalCheckFailed")), "t").keepTimer("u1", true, at),
        )
        assertFailsWith<TransactionCanceledException> {
            DynamoDbRestStore(FakeTable(listOf("None", "TransactionConflict")), "t").keepTimer("u1", true, at)
        }
    }

    @Test
    fun theReadIsConsistentAndOnTheRestPrefixOfTheUsersPartition() {
        val table =
            FakeTable(
                items = listOf(
                    mapOf("SK" to AttributeValue.fromS("REST#EXERCISE#back-squat"), "seconds" to AttributeValue.fromN("120")),
                    mapOf("SK" to AttributeValue.fromS("REST#TIMER"), "on" to AttributeValue.fromBool(true)),
                ),
            )

        val kept = DynamoDbRestStore(table, "fitness-dev").read("u1")

        assertEquals(true, kept.timerOn)
        assertEquals(mapOf("back-squat" to 120), kept.own)
        val query = table.queries.single()
        assertEquals(true, query.consistentRead())
        assertEquals("PK = :pk AND begins_with(SK, :prefix)", query.keyConditionExpression())
        assertEquals("USER#u1", query.expressionAttributeValues().getValue(":pk").s())
        assertEquals("REST#", query.expressionAttributeValues().getValue(":prefix").s())
    }
}

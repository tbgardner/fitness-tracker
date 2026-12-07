package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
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

// PLAN-001/TASK-31: the requests of the exercise operations to DynamoDB (DES-001 AP-6, AP-7, §5.2).
class DynamoDbExerciseStoreTest {
    private val landminePress = Exercise("id-1", "Landmine Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS, ExerciseSource.CUSTOM)
    private val sledPush = Exercise("id-2", "Sled Push", MuscleGroup.LEGS, null, ExerciseSource.CUSTOM)

    /** Records the requests; cancels a transaction with [cancelled] reasons, and answers a query one item per page. */
    private class FakeTable(private val cancelled: List<String>? = null) : DynamoDbClient {
        val writes = mutableListOf<TransactWriteItemsRequest>()
        val queries = mutableListOf<QueryRequest>()
        val stored = mutableListOf<Map<String, AttributeValue>>()

        override fun transactWriteItems(request: TransactWriteItemsRequest): TransactWriteItemsResponse {
            writes += request
            cancelled?.let { codes ->
                throw TransactionCanceledException.builder()
                    .cancellationReasons(codes.map { CancellationReason.builder().code(it).build() })
                    .build()
            }
            stored += request.transactItems()[1].put().item()
            return TransactWriteItemsResponse.builder().build()
        }

        override fun query(request: QueryRequest): QueryResponse {
            queries += request
            val from = request.exclusiveStartKey()["SK"]?.let { start -> stored.indexOfFirst { it["SK"] == start } + 1 } ?: 0
            val page = stored.drop(from).take(1)
            val response = QueryResponse.builder().items(page)
            if (from + 1 < stored.size) response.lastEvaluatedKey(page.single().filterKeys { it == "PK" || it == "SK" })
            return response.build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    private fun Map<String, AttributeValue>.strings() = mapValues { it.value.s() }

    @Test
    fun aCreateChecksTheProfileAndPutsTheExerciseAndItsNameLockInOneTransaction() {
        val table = FakeTable()

        val result = DynamoDbExerciseStore(table, "fitness-dev").create(USER_ID, landminePress, "landmine press")

        assertEquals(CreateResult.CREATED, result)
        val (check, item, lock) = table.writes.single().transactItems()
        assertEquals(mapOf("PK" to "USER#$USER_ID", "SK" to "PROFILE"), check.conditionCheck().key().strings())
        assertEquals("attribute_exists(PK)", check.conditionCheck().conditionExpression())
        assertEquals(
            mapOf(
                "PK" to "USER#$USER_ID",
                "SK" to "EX#id-1",
                "id" to "id-1",
                "name" to "Landmine Press",
                "mainMuscleGroup" to "shoulders",
                "secondaryMuscleGroup" to "arms",
            ),
            item.put().item().strings(),
        )
        assertEquals(mapOf("PK" to "USER#$USER_ID", "SK" to "EXNAME#landmine press"), lock.put().item().strings())
        assertEquals("attribute_not_exists(PK)", lock.put().conditionExpression())
        assertEquals(
            listOf("fitness-dev"),
            listOf(check.conditionCheck().tableName(), item.put().tableName(), lock.put().tableName()).distinct(),
        )
    }

    @Test
    fun aCancelledTransactionSaysWhichConditionFailed() {
        fun resultOf(vararg codes: String) =
            DynamoDbExerciseStore(FakeTable(codes.toList()), "fitness-dev").create(USER_ID, landminePress, "key")

        assertEquals(CreateResult.NAME_TAKEN, resultOf("None", "None", "ConditionalCheckFailed"))
        assertEquals(CreateResult.NO_PROFILE, resultOf("ConditionalCheckFailed", "None", "None"))
        assertEquals(CreateResult.NO_PROFILE, resultOf("ConditionalCheckFailed", "None", "ConditionalCheckFailed"))
        assertFailsWith<TransactionCanceledException> { resultOf("TransactionConflict", "None", "None") }
    }

    @Test
    fun theListIsEveryPageOfTheUsersExerciseItems() {
        val table = FakeTable()
        val store = DynamoDbExerciseStore(table, "fitness-dev")
        store.create(USER_ID, landminePress, "landmine press")
        store.create(USER_ID, sledPush, "sled push")

        assertEquals(listOf(landminePress, sledPush), store.list(USER_ID))

        assertEquals(2, table.queries.size)
        val query = table.queries.first()
        assertEquals("fitness-dev", query.tableName())
        assertEquals("PK = :pk AND begins_with(SK, :prefix)", query.keyConditionExpression())
        assertEquals(mapOf(":pk" to "USER#$USER_ID", ":prefix" to "EX#"), query.expressionAttributeValues().strings())
        assertEquals(true, query.consistentRead())
    }
}

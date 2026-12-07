package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.api.USER_ID
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemResponse
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.QueryResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val TABLE = "fitness-dev"
private const val POOL = "eu-central-1_example"
private const val USERNAME = "00000000-0000-4000-8000-0000000000aa"

private fun key(sortKey: String, userId: String = USER_ID) =
    mapOf("PK" to AttributeValue.fromS("USER#$userId"), "SK" to AttributeValue.fromS(sortKey))

// PLAN-001/TASK-32: the deletion function (DES-001 AP-8, §9 "Deleted accounts") against a table and a user pool in memory that
// record the calls in one list, so their order shows.
class DeleteAccountTest {
    private val calls = mutableListOf<String>()

    /** One table, with queries in pages of [pageSize]; [unprocessed] batch writes leave their last request undone. */
    private inner class FakeTable(sortKeys: List<String>, private val pageSize: Int = 100, var unprocessed: Int = 0) : DynamoDbClient {
        val items = sortKeys.map { key(it) }.toMutableList().apply { add(key("PROFILE", "someone-else")) }
        val queries = mutableListOf<QueryRequest>()
        val batches = mutableListOf<Int>()

        override fun deleteItem(request: DeleteItemRequest): DeleteItemResponse {
            assertEquals(TABLE, request.tableName())
            calls += "DeleteItem ${request.key().getValue("SK").s()}"
            items.remove(request.key())
            return DeleteItemResponse.builder().build()
        }

        override fun query(request: QueryRequest): QueryResponse {
            calls += "Query"
            queries += request
            val partition = request.expressionAttributeValues().getValue(":pk")
            val after = if (request.hasExclusiveStartKey()) request.exclusiveStartKey().getValue("SK").s() else ""
            val rest = items.filter { it["PK"] == partition && it.getValue("SK").s() > after }.sortedBy { it.getValue("SK").s() }
            val page = rest.take(pageSize)
            return QueryResponse.builder().items(page).apply { if (rest.size > page.size) lastEvaluatedKey(page.last()) }.build()
        }

        override fun batchWriteItem(request: BatchWriteItemRequest): BatchWriteItemResponse {
            calls += "BatchWriteItem"
            val writes = request.requestItems().getValue(TABLE)
            batches += writes.size
            val left = if (unprocessed > 0) writes.takeLast(1).also { unprocessed-- } else emptyList()
            (writes - left.toSet()).forEach { items.remove(it.deleteRequest().key()) }
            return BatchWriteItemResponse.builder().apply { if (left.isNotEmpty()) unprocessedItems(mapOf(TABLE to left)) }.build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    private inner class FakeUserPool(private val exists: Boolean = true) : CognitoIdentityProviderClient {
        override fun adminDisableUser(request: AdminDisableUserRequest): AdminDisableUserResponse {
            calls += "AdminDisableUser ${request.userPoolId()} ${request.username()}"
            return AdminDisableUserResponse.builder().build()
        }

        override fun adminDeleteUser(request: AdminDeleteUserRequest): AdminDeleteUserResponse {
            calls += "AdminDeleteUser ${request.userPoolId()} ${request.username()}"
            if (!exists) throw UserNotFoundException.builder().build()
            return AdminDeleteUserResponse.builder().build()
        }

        override fun serviceName() = "cognito-idp"

        override fun close() = Unit
    }

    private val pauses = mutableListOf<Long>()

    private fun deleteAccount(table: FakeTable, pool: FakeUserPool = FakeUserPool()) =
        DeleteAccount(DynamoDbUserData(table, TABLE) { pauses += it }, CognitoAccountAdmin(pool, POOL))(AccountDeletion(USER_ID, USERNAME))

    private val everyKind = listOf("PROFILE", "EX#a", "EXNAME#landmine press", "WORKOUT#w", "PERF#back-squat#2025-03-10T10:00:00Z#w")

    @Test
    fun theProfileItemIsDeletedBeforeThePartitionIsQueriedAndTheAccountIsDeletedLast() {
        val table = FakeTable(everyKind)

        deleteAccount(table)

        assertEquals(listOf("DeleteItem PROFILE", "Query", "BatchWriteItem", "AdminDeleteUser $POOL $USERNAME"), calls)
        assertEquals(listOf(key("PROFILE", "someone-else")), table.items)
    }

    @Test
    fun thePartitionQueryIsAConsistentReadOfTheUsersItems() {
        val table = FakeTable(everyKind)

        deleteAccount(table)

        val query = table.queries.single()
        assertEquals(true, query.consistentRead())
        assertEquals(TABLE, query.tableName())
        assertEquals("PK = :pk", query.keyConditionExpression())
        assertEquals("USER#$USER_ID", query.expressionAttributeValues().getValue(":pk").s())
        assertEquals(null, query.indexName())
    }

    @Test
    fun everyPageIsSweptInBatchesOfAtMost25() {
        val table = FakeTable((1..60).map { "WORKOUT#%03d".format(it) }, pageSize = 40)

        deleteAccount(table)

        assertEquals(listOf(25, 15, 20), table.batches)
        assertTrue(table.queries.all { it.consistentRead() })
        assertEquals(1, table.items.size)
        assertEquals("AdminDeleteUser $POOL $USERNAME", calls.last())
    }

    @Test
    fun unprocessedItemsAreSentAgainAfterAGrowingPause() {
        val table = FakeTable(listOf("EX#a", "EX#b"), unprocessed = 2)

        deleteAccount(table)

        assertEquals(listOf(2, 1, 1), table.batches)
        assertEquals(listOf(50L, 100L), pauses)
        assertEquals(1, table.items.size)
    }

    @Test
    fun theAccountIsKeptWhileItemsAreLeft() {
        val table = FakeTable(listOf("EX#a"), unprocessed = Int.MAX_VALUE)

        assertFailsWith<IllegalStateException> { deleteAccount(table) }

        assertTrue(calls.none { it.startsWith("AdminDeleteUser") })
    }

    @Test
    fun aRepeatedRunForADeletedAccountSucceeds() {
        deleteAccount(FakeTable(emptyList()), FakeUserPool(exists = false))

        assertEquals(listOf("DeleteItem PROFILE", "Query", "AdminDeleteUser $POOL $USERNAME"), calls)
    }

    @Test
    fun disablingNamesTheStacksUserPool() {
        CognitoAccountAdmin(FakeUserPool(), POOL).disable(USERNAME)

        assertEquals(listOf("AdminDisableUser $POOL $USERNAME"), calls)
    }
}

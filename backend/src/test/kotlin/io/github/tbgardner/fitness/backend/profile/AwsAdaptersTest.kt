package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.EMAIL
import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.SIGNED_UP_AT
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.shared.model.Profile
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.toJavaInstant

// PLAN-001/TASK-28: the requests getProfile sends to DynamoDB (DES-001 AP-9, §5.2) and to the user pool.
class AwsAdaptersTest {
    private val profile = Profile(USER_ID, EMAIL, "2026-11-01", SIGNED_UP_AT, NOW)

    /** A table of one item, with the condition of a create. */
    private class FakeTable : DynamoDbClient {
        var item: Map<String, AttributeValue>? = null
        val gets = mutableListOf<GetItemRequest>()
        val puts = mutableListOf<PutItemRequest>()

        override fun getItem(request: GetItemRequest): GetItemResponse {
            gets += request
            return GetItemResponse.builder().apply { item?.let { item(it) } }.build()
        }

        override fun putItem(request: PutItemRequest): PutItemResponse {
            puts += request
            if (item != null) throw ConditionalCheckFailedException.builder().build()
            item = request.item()
            return PutItemResponse.builder().build()
        }

        val deletes = mutableListOf<DeleteItemRequest>()

        override fun deleteItem(request: DeleteItemRequest): DeleteItemResponse {
            deletes += request
            item = null
            return DeleteItemResponse.builder().build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    @Test
    fun theProfileIsOneItemUnderTheUsersPartitionKey() {
        val table = FakeTable()
        val store = DynamoDbProfileStore(table, "fitness-dev")
        assertNull(store.find(USER_ID))

        assertTrue(store.create(profile))

        assertEquals("fitness-dev", table.gets.single().tableName())
        assertEquals(mapOf("PK" to "USER#$USER_ID", "SK" to "PROFILE"), table.gets.single().key().mapValues { it.value.s() })
        assertEquals("attribute_not_exists(PK)", table.puts.single().conditionExpression())
        assertEquals(
            setOf("PK", "SK", "userId", "email", "privacyNoticeVersion", "privacyAcceptedAt", "createdAt"),
            table.item!!.keys,
        )
        assertEquals(profile, store.find(USER_ID))
    }

    @Test
    fun aSecondCreateChangesNothing() {
        val table = FakeTable()
        val store = DynamoDbProfileStore(table, "fitness-dev")
        store.create(profile)

        assertFalse(store.create(profile.copy(privacyNoticeVersion = "2027-01-01")))

        assertEquals(profile, store.find(USER_ID))
    }

    @Test
    fun deleteRemovesTheProfileItemByItsKey() {
        val table = FakeTable()
        val store = DynamoDbProfileStore(table, "fitness-dev")
        store.create(profile)

        store.delete(USER_ID)

        assertEquals(mapOf("PK" to "USER#$USER_ID", "SK" to "PROFILE"), table.deletes.single().key().mapValues { it.value.s() })
        assertNull(store.find(USER_ID))
    }

    private class FakeUserPool(private val response: AdminGetUserResponse?) : CognitoIdentityProviderClient {
        val requests = mutableListOf<AdminGetUserRequest>()

        override fun adminGetUser(request: AdminGetUserRequest): AdminGetUserResponse {
            requests += request
            return response ?: throw UserNotFoundException.builder().build()
        }

        override fun serviceName() = "cognito-idp"

        override fun close() = Unit
    }

    @Test
    fun theAccountIsReadFromItsAttributesAndCreationDate() {
        val pool =
            FakeUserPool(
                AdminGetUserResponse.builder()
                    .enabled(true)
                    .userCreateDate(SIGNED_UP_AT.toJavaInstant())
                    .userAttributes(
                        AttributeType.builder().name("email").value(EMAIL).build(),
                        AttributeType.builder().name("custom:privacy_version").value("2026-11-01").build(),
                    ).build(),
            )

        val account = CognitoAccountDirectory(pool, "eu-central-1_example").find(USER_ID)

        assertEquals(Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT), account)
        assertEquals("eu-central-1_example", pool.requests.single().userPoolId())
        assertEquals(USER_ID, pool.requests.single().username())
    }

    @Test
    fun aDisabledAccountIsReadAsDisabled() {
        val pool = FakeUserPool(AdminGetUserResponse.builder().enabled(false).userCreateDate(SIGNED_UP_AT.toJavaInstant()).build())

        assertEquals(false, CognitoAccountDirectory(pool, "eu-central-1_example").find(USER_ID)?.enabled)
    }

    @Test
    fun anUnknownAccountIsNull() {
        assertNull(CognitoAccountDirectory(FakeUserPool(null), "eu-central-1_example").find(USER_ID))
    }
}

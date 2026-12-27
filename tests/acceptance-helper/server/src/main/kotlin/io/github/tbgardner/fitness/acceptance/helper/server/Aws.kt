package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserStatusType
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.DeleteRequest
import software.amazon.awssdk.services.dynamodb.model.ReturnValue
import software.amazon.awssdk.services.dynamodb.model.WriteRequest

/**
 * The newest code of an email and kind with one descending query (DES-001 §10): PK = the lower-cased email, SK begins with
 * `VERIFY#` or `RESET#` followed by the UTC instant the code was stored. A strongly consistent read, so a code stored just before
 * is found.
 */
class DynamoDbCodeStore(private val dynamoDb: DynamoDbClient, private val tableName: String) : CodeStore {
    override fun newestCode(lowerCasedEmail: String, kind: CodeKind): StoredCode? {
        val prefix = "${kind.name}#"
        val item =
            dynamoDb.query {
                it.tableName(tableName)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :kind)")
                    .expressionAttributeValues(
                        mapOf(":pk" to AttributeValue.fromS(lowerCasedEmail), ":kind" to AttributeValue.fromS(prefix)),
                    )
                    .scanIndexForward(false)
                    .consistentRead(true)
                    .limit(1)
            }.items().firstOrNull() ?: return null
        val code = item["code"]?.s() ?: return null
        return StoredCode(code, item.getValue("SK").s().removePrefix(prefix))
    }
}

/** AdminGetUser and AdminDeleteUser on the dev user pool; the email is the username (D-7: email as username), except in [exists]. */
class CognitoUserPoolAdmin(private val cognito: CognitoIdentityProviderClient, private val userPoolId: String) : UserPoolAdmin {
    override fun status(email: String): AccountStatus = try {
        when (cognito.adminGetUser { it.userPoolId(userPoolId).username(email) }.userStatus()) {
            UserStatusType.UNCONFIRMED -> AccountStatus.PENDING
            UserStatusType.CONFIRMED -> AccountStatus.VERIFIED
            else -> AccountStatus.OTHER
        }
    } catch (_: UserNotFoundException) {
        AccountStatus.NONE
    }

    override fun delete(email: String): Boolean = try {
        cognito.adminDeleteUser { it.userPoolId(userPoolId).username(email) }
        true
    } catch (_: UserNotFoundException) {
        false
    }

    override fun exists(username: String): Boolean = try {
        cognito.adminGetUser { it.userPoolId(userPoolId).username(username) }
        true
    } catch (_: UserNotFoundException) {
        false
    }
}

/**
 * FLC-046: removes a fixed test account's data from the dev data table, `fitness-dev` (DES-001 §5.2): AdminGetUser for the user's
 * sub, a strongly consistent query of the partition `USER#<sub>`, then batch deletes of every item but the profile (`SK` =
 * `PROFILE`), 25 at a time, retrying unprocessed items. The profile stays, as for a user who has never stored data.
 */
class DynamoDbUserDataReset(
    private val cognito: CognitoIdentityProviderClient,
    private val userPoolId: String,
    private val dynamoDb: DynamoDbClient,
    private val tableName: String,
) : UserDataReset {
    override fun reset(email: String): Int {
        val sub =
            try {
                cognito.adminGetUser { it.userPoolId(userPoolId).username(email) }
                    .userAttributes().firstOrNull { it.name() == "sub" }?.value()
            } catch (_: UserNotFoundException) {
                null
            } ?: return 0
        val keys = mutableListOf<Map<String, AttributeValue>>()
        var start: Map<String, AttributeValue>? = null
        do {
            val page =
                dynamoDb.query {
                    it.tableName(tableName)
                        .keyConditionExpression("PK = :pk")
                        .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("$USER_PREFIX$sub")))
                        .projectionExpression("PK, SK")
                        .consistentRead(true)
                        .exclusiveStartKey(start)
                }
            page.items().filter { it["SK"]?.s() != PROFILE_SK }.forEach {
                keys +=
                    mapOf("PK" to it.getValue("PK"), "SK" to it.getValue("SK"))
            }
            start = page.lastEvaluatedKey().takeIf { page.hasLastEvaluatedKey() && it.isNotEmpty() }
        } while (start != null)
        keys.chunked(BATCH_SIZE).forEach { batch -> deleteAll(batch) }
        return keys.size
    }

    private fun deleteAll(batch: List<Map<String, AttributeValue>>) {
        var pending: List<WriteRequest> = batch.map {
            WriteRequest.builder().deleteRequest(DeleteRequest.builder().key(it).build()).build()
        }
        var attempt = 0
        while (pending.isNotEmpty()) {
            check(attempt++ < MAX_ATTEMPTS) { "unprocessed items remained after $MAX_ATTEMPTS attempts" }
            if (attempt > 1) Thread.sleep(100L shl minOf(attempt, 6))
            pending = dynamoDb.batchWriteItem { it.requestItems(mapOf(tableName to pending)) }.unprocessedItems()[tableName].orEmpty()
        }
    }

    private companion object {
        const val USER_PREFIX = "USER#"
        const val PROFILE_SK = "PROFILE"
        const val BATCH_SIZE = 25
        const val MAX_ATTEMPTS = 8
    }
}

/**
 * FLC-077: resets a provider user to "not accepted" in dev (ARCH-004 D-8), with the steps of the integration level's
 * `ProviderAccounts.resetToNotAccepted`: AdminGetUser for the user's sub, AdminDeleteUserAttributes for `custom:privacy_version`,
 * then DeleteItem of the profile (`USER#<sub>` / `PROFILE`). The user itself is never deleted.
 */
class CognitoProviderNoticeReset(
    private val cognito: CognitoIdentityProviderClient,
    private val userPoolId: String,
    private val dynamoDb: DynamoDbClient,
    private val tableName: String,
) : ProviderNoticeReset {
    override fun reset(username: String): Int {
        val attributes =
            try {
                cognito.adminGetUser { it.userPoolId(userPoolId).username(username) }.userAttributes().associate { it.name() to it.value() }
            } catch (_: UserNotFoundException) {
                return 0
            }
        val sub = checkNotNull(attributes["sub"]) { "the user has no sub" }
        cognito.adminDeleteUserAttributes { it.userPoolId(userPoolId).username(username).userAttributeNames(PRIVACY_VERSION) }
        val profile =
            dynamoDb.deleteItem {
                it.tableName(tableName)
                    .key(mapOf("PK" to AttributeValue.fromS("USER#$sub"), "SK" to AttributeValue.fromS("PROFILE")))
                    .returnValues(ReturnValue.ALL_OLD)
            }.attributes()
        return listOf(PRIVACY_VERSION in attributes, profile.isNotEmpty()).count { it }
    }

    private companion object {
        const val PRIVACY_VERSION = "custom:privacy_version"
    }
}

/**
 * FLC-047: the month's count of sign-ups in the dev pool, from the code catcher's counter in `fitness-test-codes-dev`: the item
 * `PK` = `SIGNUPS`, `SK` = `yyyy-MM` (UTC), read with the test role's Query. 0 when nobody signed up this month yet.
 */
class DynamoDbSignUpCount(private val dynamoDb: DynamoDbClient, private val tableName: String) : SignUpCount {
    override fun thisMonth(): Int {
        val month = java.time.YearMonth.now(java.time.ZoneOffset.UTC).toString()
        val item =
            dynamoDb.query {
                it.tableName(tableName)
                    .keyConditionExpression("PK = :pk AND SK = :month")
                    .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("SIGNUPS"), ":month" to AttributeValue.fromS(month)))
                    .consistentRead(true)
            }.items().firstOrNull() ?: return 0
        return item["count"]?.n()?.toInt() ?: 0
    }
}

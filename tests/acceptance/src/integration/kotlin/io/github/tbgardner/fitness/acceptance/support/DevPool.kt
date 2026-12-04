package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import kotlinx.coroutines.delay
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserStatusType
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The dev stack the integration level runs against (TST-001 levels: integration; DES-001 §3.1, §10). The AWS calls use the test
 * role's credentials, which the post-deployment test job provides through the default credentials chain (DES-001 §9, Q-10).
 */
object DevPool {
    /** The dev pool's configuration for the COMP-1 Cognito client (DES-001 §3.1 "Construction"); the apps' mobile client. */
    val cognitoConfig: CognitoConfig
        get() {
            if (DevStack.USER_POOL_ID.isEmpty() || DevStack.MOBILE_APP_CLIENT_ID.isEmpty()) {
                fail("the dev stack is not configured (acceptance.* properties); the integration level runs only against dev")
            }
            return CognitoConfig(DevStack.REGION, DevStack.USER_POOL_ID, DevStack.MOBILE_APP_CLIENT_ID)
        }

    internal val cognito: CognitoIdentityProviderClient by lazy {
        CognitoIdentityProviderClient.builder().region(Region.of(DevStack.REGION)).build()
    }

    internal val dynamoDb: DynamoDbClient by lazy { DynamoDbClient.builder().region(Region.of(DevStack.REGION)).build() }
}

/** An account's status as the Cognito admin get-user call reads it (TST-001 test_data). */
enum class AccountStatus { PENDING, VERIFIED, NONE, OTHER }

/** AdminGetUser and AdminDeleteUser on the dev user pool, through the test role, dev only (TST-001 test_data, Q-TASK-39-3). */
object UserPoolAdmin {
    /** The account's status; the email is the username (D-7). */
    fun status(email: String): AccountStatus = try {
        when (DevPool.cognito.adminGetUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(email) }.userStatus()) {
            UserStatusType.UNCONFIRMED -> AccountStatus.PENDING
            UserStatusType.CONFIRMED -> AccountStatus.VERIFIED
            else -> AccountStatus.OTHER
        }
    } catch (_: UserNotFoundException) {
        AccountStatus.NONE
    }

    /** Removes the test user; nothing happens when it has no account. */
    fun delete(email: String) {
        try {
            DevPool.cognito.adminDeleteUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(email) }
        } catch (_: UserNotFoundException) {
            // No account: nothing to remove.
        }
    }
}

/**
 * A code the dev code catcher stored (DES-001 §10). [storedAt] is the sort key's instant; a newer code has another one. Its
 * [toString] never shows the code: CI logs are public (TST-001 test_data).
 */
class StoredCode(val code: String, val storedAt: String) {
    override fun toString(): String = "StoredCode(storedAt=$storedAt)"
}

/** The dev code catcher's table `fitness-test-codes-dev`, read through the test role (DES-001 §10, TST-001 test_data). */
object CodeCatcher {
    private const val VERIFY = "VERIFY#"

    /** How long a code may take to reach the table after Cognito's call: the trigger runs asynchronously. */
    val ARRIVAL_TIMEOUT: Duration = 60.seconds

    /** The newest verification code of [email], or null: one descending, strongly consistent query. */
    fun newestVerifyCode(email: String): StoredCode? {
        val item =
            DevPool.dynamoDb.query {
                it.tableName(DevStack.CODE_TABLE_NAME)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :kind)")
                    .expressionAttributeValues(
                        mapOf(":pk" to AttributeValue.fromS(email.lowercase()), ":kind" to AttributeValue.fromS(VERIFY)),
                    )
                    .scanIndexForward(false)
                    .consistentRead(true)
                    .limit(1)
            }.items().firstOrNull() ?: return null
        val code = item["code"]?.s() ?: return null
        return StoredCode(code, item.getValue("SK").s().removePrefix(VERIFY))
    }

    /**
     * Waits until a verification code newer than [previous] is stored for [email] ("a code is emailed", TST-001 test_data), and
     * returns it. Fails after [ARRIVAL_TIMEOUT].
     */
    suspend fun awaitNewVerifyCode(email: String, previous: StoredCode?, what: String): StoredCode {
        val start = TimeSource.Monotonic.markNow()
        while (start.elapsedNow() < ARRIVAL_TIMEOUT) {
            val newest = newestVerifyCode(email)
            if (newest != null && newest.storedAt != previous?.storedAt) return newest
            delay(1.seconds)
        }
        fail("$what: no new verification code was stored within $ARRIVAL_TIMEOUT")
    }

    /** True when a verification code newer than [previous] is stored for [email]. */
    fun hasNewVerifyCode(email: String, previous: StoredCode?): Boolean {
        val newest = newestVerifyCode(email) ?: return false
        return newest.storedAt != previous?.storedAt
    }
}

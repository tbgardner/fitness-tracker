package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.fail

/** One entry of a user's `identities` attribute. */
data class LinkedIdentity(val providerName: String, val userId: String, val providerType: String)

/** An account as AdminGetUser reads it (ARCH-004 TST-004 strategy: `sub`, `identities`, `custom:privacy_version`, the attribute list). */
class PoolUser(val username: String, val attributes: Map<String, String>) {
    val sub: String get() = attributes["sub"] ?: fail("the account has no sub")
    val privacyVersion: String? get() = attributes["custom:privacy_version"]

    /** The names of every attribute the account has: for the attribute-list assertions. */
    val attributeNames: Set<String> get() = attributes.keys

    val identities: List<LinkedIdentity>
        get() =
            attributes["identities"]?.let { text ->
                (Json.parseToJsonElement(text) as JsonArray).map {
                    val o = it.jsonObject
                    LinkedIdentity(
                        o.getValue("providerName").jsonPrimitive.content,
                        o.getValue("userId").jsonPrimitive.content,
                        o.getValue("providerType").jsonPrimitive.content,
                    )
                }
            }.orEmpty()

    /** Never shows an attribute value: CI logs are public. */
    override fun toString(): String = "PoolUser(username=$username, attributes=$attributeNames)"
}

/** AdminGetUser, AdminDeleteUserAttributes and the profile item on the dev pool and table, through the test role (ARCH-004 D-8). */
object ProviderAccounts {
    private const val PRIVACY_VERSION = "custom:privacy_version"

    /** The account named [username] (the email for a password account, `TestGoogle_<id>` or `TestApple_<id>` for a provider one), or null. */
    fun read(username: String): PoolUser? =
        try {
            val user = DevPool.cognito.adminGetUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(username) }
            PoolUser(user.username(), user.userAttributes().associate { it.name() to it.value() })
        } catch (_: UserNotFoundException) {
            null
        }

    /** The provider user a stand-in sign-in of [account] makes. */
    fun providerUser(provider: io.github.tbgardner.fitness.shared.auth.SignInProvider, account: StandInAccount): PoolUser? =
        read(STAND_IN_USER_NAME_PREFIX.getValue(provider) + account.accountId)

    /**
     * Resets a fixed account to "not accepted" (ARCH-004 D-8): removes `custom:privacy_version` and the profile item, through the
     * test role (AdminDeleteUserAttributes and DeleteItem, dev pool and table only). The account itself stays.
     */
    fun resetToNotAccepted(username: String) {
        val user = read(username) ?: fail("reset: the account $username has no user in the dev pool")
        DevPool.cognito.adminDeleteUserAttributes {
            it.userPoolId(DevPool.cognitoConfig.userPoolId).username(username).userAttributeNames(PRIVACY_VERSION)
        }
        DevPool.dynamoDb.deleteItem {
            it.tableName(DevStack.DATA_TABLE_NAME)
                .key(mapOf("PK" to AttributeValue.fromS("USER#${user.sub}"), "SK" to AttributeValue.fromS("PROFILE")))
        }
    }

    /** The profile item of [sub], or null. */
    fun profileItem(sub: String): Map<String, AttributeValue>? =
        DevPool.dynamoDb.getItem {
            it.tableName(DevStack.DATA_TABLE_NAME)
                .key(mapOf("PK" to AttributeValue.fromS("USER#$sub"), "SK" to AttributeValue.fromS("PROFILE")))
                .consistentRead(true)
        }.item().takeIf { it.isNotEmpty() }

    /** The items of Apple's refresh token for [appleUserId] (`APPLETOKEN#<id>`, ARCH-004 AP-8): empty when none is left. */
    fun appleTokenItems(appleUserId: String): List<Map<String, AttributeValue>> =
        DevPool.dynamoDb.query {
            it.tableName(DevStack.DATA_TABLE_NAME)
                .keyConditionExpression("PK = :pk")
                .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("APPLETOKEN#$appleUserId")))
                .consistentRead(true)
        }.items()
}

/**
 * The stand-in's count of billed users this month (ARCH-004 D-8, AP-7): the items under `TESTPROVIDER#<yyyy-MM>` in the dev data table
 * (a `SEEN#` unit for the first sign-in of an account id, a `DELETED#` unit for each deletion), read through the test role. The
 * dev-destructive job reads it before it starts and does not start when fewer than 6 units are left of the cap of 45.
 */
object StandInUsage {
    const val CAP = 45

    fun thisMonth(): Int {
        val month = YearMonth.now(ZoneOffset.UTC).toString()
        var count = 0
        var start: Map<String, AttributeValue>? = null
        do {
            val page =
                DevPool.dynamoDb.query {
                    it.tableName(DevStack.DATA_TABLE_NAME)
                        .keyConditionExpression("PK = :pk")
                        .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("TESTPROVIDER#$month")))
                        .select("COUNT")
                        .consistentRead(true)
                        .exclusiveStartKey(start)
                }
            count += page.count()
            start = page.lastEvaluatedKey().takeIf { page.hasLastEvaluatedKey() && it.isNotEmpty() }
        } while (start != null)
        return count
    }

    /** Units left under the cap. */
    fun unitsLeft(): Int = CAP - thisMonth()
}

/**
 * The stand-in account of a fixed account (ARCH-004 D-8): the email is the case's email with the stable tag of [FixedAccounts.email],
 * and the account id carries the same tag (TST-004 test_data), in the letters the page takes: `user+fixed-<slot>-<key>` becomes
 * `user.fixed-<slot>-<key>`.
 */
fun fixedStandInAccount(caseEmail: String, testKey: String, hideEmail: Boolean = false, emailVerified: Boolean = true): StandInAccount {
    val email = FixedAccounts.email(caseEmail, testKey)
    return StandInAccount(email.substringBefore('@').replace('+', '.'), email, emailVerified, hideEmail)
}

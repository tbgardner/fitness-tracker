package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
    val emailVerified: Boolean get() = attributes["email_verified"] == "true"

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
    fun read(username: String): PoolUser? = try {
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

    /** The profile item of [sub], or null. A Query on its full key: the test role may not GetItem (infra/lib/test-role.ts). */
    fun profileItem(sub: String): Map<String, AttributeValue>? = DevPool.dynamoDb.query {
        it.tableName(DevStack.DATA_TABLE_NAME)
            .keyConditionExpression("PK = :pk AND SK = :sk")
            .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("USER#$sub"), ":sk" to AttributeValue.fromS("PROFILE")))
            .consistentRead(true)
    }.items().firstOrNull()

    /** The items of Apple's refresh token for [appleUserId] (`APPLETOKEN#<id>`, ARCH-004 AP-8): empty when none is left. */
    fun appleTokenItems(appleUserId: String): List<Map<String, AttributeValue>> = DevPool.dynamoDb.query {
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
 * The fixed provider accounts of ARCH-004 D-8, never deleted, each one billed user a month and shared by the cases that D-8 and
 * TST-004 test_data name for it. The account id and the email depend only on the account, never on the run slot (`user+fixed-<key>`, one set for every level and slot, Q-TASK-9-3;
 * in the id `+` is a dot, the letters the page takes), never on the calling test, so a test that uses one adds no user. Tests that
 * share an account run one after the other in one group.
 */
enum class FixedProviderAccount(
    val number: Int,
    val provider: io.github.tbgardner.fitness.shared.auth.SignInProvider,
    caseEmailLocal: String,
    val key: String,
    private val hideEmail: Boolean = false,
    private val emailVerified: Boolean = true,
) {
    /** (1) TestGoogle returning account, with workouts: TC-2.1.1, TC-2.3.1, TC-2.4.1, TC-2.4.2. */
    RETURNING_GOOGLE(1, io.github.tbgardner.fitness.shared.auth.SignInProvider.Google, "returning.google", "returning-google"),

    /** (2) TestApple returning account: TC-2.2.1, TC-2.4.2. */
    RETURNING_APPLE(2, io.github.tbgardner.fitness.shared.auth.SignInProvider.Apple, "returning.apple", "returning-apple"),

    /** (3) TestApple account with a hidden email: TC-7.1.1, TC-7.3.1. */
    HIDDEN_EMAIL_APPLE(3, io.github.tbgardner.fitness.shared.auth.SignInProvider.Apple, "hidden.apple", "hidden-apple", hideEmail = true),

    /** (4) a password account joined to a TestGoogle identity: TC-3.1.1, TC-3.3.1, TC-4.6.1, TC-6.2.1. */
    JOINED_GOOGLE(4, io.github.tbgardner.fitness.shared.auth.SignInProvider.Google, "joined", "joined-google"),

    /** (5) a password account joined to a TestApple identity: TC-3.2.1. */
    JOINED_APPLE(5, io.github.tbgardner.fitness.shared.auth.SignInProvider.Apple, "joined.apple", "joined-apple"),

    /** (6) a TestGoogle account joined to a TestApple identity: TC-3.5.1. */
    BOTH(6, io.github.tbgardner.fitness.shared.auth.SignInProvider.Google, "both", "both"),

    /** (7) a TestGoogle account for the notice step: new.provider1 (TC-1.1.1, TC-1.3.1, TC-1.4.1, TC-1.5.1, TC-4.6.2, TST-004 TC-4.7.1, TC-5.x). */
    NEW_PROVIDER1(7, io.github.tbgardner.fitness.shared.auth.SignInProvider.Google, "new.provider1", "new-provider1"),

    /** (8) a TestApple account for the notice step: new.apple (TC-1.2.1, TC-1.5.2). */
    NEW_APPLE(8, io.github.tbgardner.fitness.shared.auth.SignInProvider.Apple, "new.apple", "new-apple"),

    /** (9) a TestGoogle id whose email is unverified, which Cognito never makes a user of: TC-4.5.1. */
    UNVERIFIED(9, io.github.tbgardner.fitness.shared.auth.SignInProvider.Google, "unverified", "unverified", emailVerified = false),
    ;

    /** The tagged email: the case's email with the stable tag, on example.com. */
    val email: String = "$caseEmailLocal+fixed-$key@example.com"

    /** What a tester types on the stand-in's page for this account. */
    val standIn: StandInAccount =
        StandInAccount(email.substringBefore('@').replace('+', '.'), email, emailVerified, hideEmail)

    /** The user name Cognito makes for it (`TestGoogle_<id>` or `TestApple_<id>`), for AdminGetUser. */
    val userName: String get() = STAND_IN_USER_NAME_PREFIX.getValue(provider) + standIn.accountId
}

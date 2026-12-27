package io.github.tbgardner.fitness.backend.federation

import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue

/** The partition prefix of Apple's refresh token item (ARCH-004 AP-8): `APPLETOKEN#<Apple user id>`. */
const val APPLE_TOKEN_PARTITION_PREFIX = "APPLETOKEN#"

/** The sort key of the token item (ARCH-004 AP-8). */
const val APPLE_TOKEN_SORT_KEY = "TOKEN"

/** The attribute that holds the token (ARCH-004 §5.1). */
const val APPLE_TOKEN_ATTRIBUTE = "refreshToken"

/** The environment variable with the name of the environment's table. */
const val ENV_TABLE_NAME = "TABLE_NAME"

/**
 * Where Apple's refresh token is kept (ARCH-004 D-6, AP-8, CP-004/BR-4). The inbound federation trigger only puts, the pre-sign-up
 * trigger only deletes: each role has only that grant, on the leading key `APPLETOKEN#*`.
 */
interface AppleTokens {
    /** AP-8: keeps [refreshToken] for [appleUserId] and replaces the older one. */
    fun put(appleUserId: String, refreshToken: String)

    /** AP-8: deletes the token of [appleUserId]. One that is gone is not an error. */
    fun delete(appleUserId: String)
}

/**
 * What the deletion path does with the token (ARCH-004 D-6, §9): reads it for the revoker and deletes it with the account. Its roles
 * have GetItem and DeleteItem on the leading key `APPLETOKEN#*`.
 */
interface StoredAppleTokens {
    /** AP-8: the token of [appleUserId], or null when none is stored. */
    fun get(appleUserId: String): String?

    /** AP-8: deletes the token of [appleUserId]. One that is gone is not an error. */
    fun delete(appleUserId: String)
}

/** The item of [appleUserId] in the environment's table, in the table's default encryption. */
class DynamoDbAppleTokens(private val client: DynamoDbClient, private val tableName: String) :
    AppleTokens,
    StoredAppleTokens {
    override fun get(appleUserId: String): String? = client.getItem {
        it.tableName(tableName).consistentRead(true).key(
            mapOf(
                "PK" to AttributeValue.fromS(APPLE_TOKEN_PARTITION_PREFIX + appleUserId),
                "SK" to AttributeValue.fromS(APPLE_TOKEN_SORT_KEY),
            ),
        )
    }.item()[APPLE_TOKEN_ATTRIBUTE]?.s()

    override fun put(appleUserId: String, refreshToken: String) {
        client.putItem {
            it.tableName(tableName).item(
                mapOf(
                    "PK" to AttributeValue.fromS(APPLE_TOKEN_PARTITION_PREFIX + appleUserId),
                    "SK" to AttributeValue.fromS(APPLE_TOKEN_SORT_KEY),
                    APPLE_TOKEN_ATTRIBUTE to AttributeValue.fromS(refreshToken),
                ),
            )
        }
    }

    override fun delete(appleUserId: String) {
        client.deleteItem {
            it.tableName(tableName).key(
                mapOf(
                    "PK" to AttributeValue.fromS(APPLE_TOKEN_PARTITION_PREFIX + appleUserId),
                    "SK" to AttributeValue.fromS(APPLE_TOKEN_SORT_KEY),
                ),
            )
        }
    }
}

/** The store of the Lambda: the client is built when the function starts, which does not count towards the 5-second limit. */
internal fun appleTokensFromEnvironment(): AppleTokens {
    val tableName = checkNotNull(System.getenv(ENV_TABLE_NAME)) { "environment variable $ENV_TABLE_NAME is not set" }
    return DynamoDbAppleTokens(DynamoDbClient.create(), tableName)
}

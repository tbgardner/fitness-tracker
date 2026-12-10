package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.shared.model.Profile
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException
import kotlin.time.Instant

/** The key of the profile item, which every write also checks in its transaction (DES-001 §9 "Deleted accounts"). */
fun profileKey(userId: String): Map<String, AttributeValue> =
    mapOf("PK" to AttributeValue.fromS("USER#$userId"), "SK" to AttributeValue.fromS("PROFILE"))

/** The profile item of DES-001 §5.2: `PK` = `USER#<userId>`, `SK` = `PROFILE`, with the fields of §5.1. */
class DynamoDbProfileStore(private val client: DynamoDbClient, private val tableName: String) : ProfileStore {
    override fun find(userId: String): Profile? {
        // Consistent, so that a call that lost the race to create the profile reads the winner's.
        val response = client.getItem { it.tableName(tableName).key(profileKey(userId)).consistentRead(true) }
        return if (response.hasItem()) profileOf(response.item()) else null
    }

    override fun create(profile: Profile): Boolean = try {
        client.putItem { it.tableName(tableName).item(itemOf(profile)).conditionExpression("attribute_not_exists(PK)") }
        true
    } catch (e: ConditionalCheckFailedException) {
        false
    }

    override fun delete(userId: String) {
        client.deleteItem { it.tableName(tableName).key(profileKey(userId)) }
    }

    private fun itemOf(profile: Profile): Map<String, AttributeValue> = profileKey(profile.userId) +
        mapOf(
            "userId" to AttributeValue.fromS(profile.userId),
            "email" to AttributeValue.fromS(profile.email),
            "privacyNoticeVersion" to AttributeValue.fromS(profile.privacyNoticeVersion),
            "privacyAcceptedAt" to AttributeValue.fromS(profile.privacyAcceptedAt.toString()),
            "createdAt" to AttributeValue.fromS(profile.createdAt.toString()),
        )

    private fun profileOf(item: Map<String, AttributeValue>) = Profile(
        userId = item.getValue("userId").s(),
        email = item.getValue("email").s(),
        privacyNoticeVersion = item.getValue("privacyNoticeVersion").s(),
        privacyAcceptedAt = Instant.parse(item.getValue("privacyAcceptedAt").s()),
        createdAt = Instant.parse(item.getValue("createdAt").s()),
    )
}

package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.backend.deletion.DynamoDbUserData
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.util.UUID

/*
 * A made-up user id, for the cases that run the backend's deletion of a user's data from the test JVM (PLAN-006/TASK-7; TST-006
 * integration: TC-8.3.1; ARCH-006 §11.2). It needs no account and no sign-up: the items sit under the partition `USER#<id>` of
 * the dev table, and `DynamoDbUserData` (the code the deletion Lambda runs) is called with the same client and table.
 *
 * The id carries a fixed prefix, [MadeUpUser.PREFIX]. A real user's id is the `sub` of a Cognito user (a UUID) and never has it.
 * Every helper that deletes refuses an id without the prefix, so this harness can't remove a real account's data.
 */
object MadeUpUser {
    /** What every made-up user id starts with. */
    const val PREFIX = "test-made-up-"

    /** A new made-up user id: the prefix and a random UUID. */
    fun newId(): String = PREFIX + UUID.randomUUID()

    /** Fails unless [userId] is a made-up one: the prefix, then a non-empty tail of letters, digits and hyphens. */
    fun requireMadeUp(userId: String) {
        require(userId.startsWith(PREFIX) && Regex("[A-Za-z0-9-]+").matches(userId.removePrefix(PREFIX))) {
            "refusing: \"$userId\" is not a made-up user id (it must start with \"$PREFIX\")"
        }
    }

    /** Puts the profile item and the rest items of ARCH-006 §5.2 under the made-up [userId]; returns the keys put, as sort keys. */
    fun putItems(
        userId: String,
        times: Map<String, Int> = mapOf("barbell-bench-press" to 150),
        changedAt: String = "2026-12-28T10:00:00Z",
    ): List<String> {
        requireMadeUp(userId)
        putProfile(userId)
        putRestTimerItem(userId, on = true, changedAt = changedAt)
        times.forEach { (exerciseId, seconds) -> putRestTimeItem(userId, exerciseId, seconds, changedAt) }
        return sortKeysOf(userId)
    }

    /** Puts a profile item (`SK` = PROFILE) for the made-up [userId]: only its keys, as the deletion looks at keys. */
    fun putProfile(userId: String) {
        requireMadeUp(userId)
        batchPut(listOf(mapOf("PK" to AttributeValue.fromS("USER#$userId"), "SK" to AttributeValue.fromS("PROFILE"))))
    }

    /** The items left under the made-up [userId]: their sort keys, sorted. */
    fun remaining(userId: String): List<String> {
        requireMadeUp(userId)
        return sortKeysOf(userId)
    }

    /** The backend's deletion of a user's data (`DynamoDbUserData.deleteAll`) run on the dev table for the made-up [userId]. */
    fun deleteAll(userId: String) {
        requireMadeUp(userId)
        DynamoDbUserData(DevPool.dynamoDb, DevStack.DATA_TABLE_NAME).deleteAll(userId)
    }

    /** The backend's profile deletion (`DynamoDbUserData.deleteProfile`) run on the dev table for the made-up [userId]. */
    fun deleteProfile(userId: String) {
        requireMadeUp(userId)
        DynamoDbUserData(DevPool.dynamoDb, DevStack.DATA_TABLE_NAME).deleteProfile(userId)
    }

    /** Runs [block] with a new made-up user id and removes whatever it left under it, also when [block] fails. */
    fun <T> use(block: (String) -> T): T {
        val id = newId()
        try {
            return block(id)
        } finally {
            deleteAll(id)
        }
    }
}

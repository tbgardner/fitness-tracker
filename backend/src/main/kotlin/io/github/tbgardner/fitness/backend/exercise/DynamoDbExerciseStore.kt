package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.backend.profile.profileKey
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException

private const val CONDITION_FAILED = "ConditionalCheckFailed"
private const val EXERCISE_PREFIX = "EX#"
private const val NAME_LOCK_PREFIX = "EXNAME#"

/** The positions of the profile check and of the name lock in the transaction, as its cancellation reasons are listed. */
private const val PROFILE_CHECK = 0
private const val NAME_LOCK = 2

/** The custom exercise and name lock items of DES-001 §5.2, both under `PK` = `USER#<userId>`. */
class DynamoDbExerciseStore(private val client: DynamoDbClient, private val tableName: String) : ExerciseStore {
    override fun list(userId: String): List<Exercise> {
        val exercises = mutableListOf<Exercise>()
        var startKey: Map<String, AttributeValue>? = null
        do {
            // Consistent, so that an exercise is listed as soon as its create has been answered.
            val request =
                QueryRequest.builder()
                    .tableName(tableName)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                    .expressionAttributeValues(
                        mapOf(":pk" to AttributeValue.fromS(partitionKey(userId)), ":prefix" to AttributeValue.fromS(EXERCISE_PREFIX)),
                    ).consistentRead(true)
                    .exclusiveStartKey(startKey)
                    .build()
            val page = client.query(request)
            page.items().forEach { exercises += exerciseOf(it) }
            startKey = if (page.hasLastEvaluatedKey()) page.lastEvaluatedKey() else null
        } while (startKey != null)
        return exercises
    }

    override fun create(userId: String, exercise: Exercise, nameKey: String): CreateResult {
        val profileExists =
            TransactWriteItem.builder()
                .conditionCheck { it.tableName(tableName).key(profileKey(userId)).conditionExpression("attribute_exists(PK)") }
                .build()
        val item = TransactWriteItem.builder().put { it.tableName(tableName).item(itemOf(userId, exercise)) }.build()
        val nameLock =
            TransactWriteItem.builder()
                .put {
                    it.tableName(tableName).item(keyOf(userId, NAME_LOCK_PREFIX + nameKey)).conditionExpression("attribute_not_exists(PK)")
                }.build()
        return try {
            client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(profileExists, item, nameLock).build())
            CreateResult.CREATED
        } catch (e: TransactionCanceledException) {
            val reasons = e.cancellationReasons().map { it.code() }
            // The profile comes first: for a user without one, a name lock that is not swept yet says nothing.
            when (CONDITION_FAILED) {
                reasons.getOrNull(PROFILE_CHECK) -> CreateResult.NO_PROFILE
                reasons.getOrNull(NAME_LOCK) -> CreateResult.NAME_TAKEN
                else -> throw e
            }
        }
    }

    private fun partitionKey(userId: String) = "USER#$userId"

    private fun keyOf(userId: String, sortKey: String) =
        mapOf("PK" to AttributeValue.fromS(partitionKey(userId)), "SK" to AttributeValue.fromS(sortKey))

    private fun itemOf(userId: String, exercise: Exercise): Map<String, AttributeValue> = buildMap {
        putAll(keyOf(userId, EXERCISE_PREFIX + exercise.id))
        put("id", AttributeValue.fromS(exercise.id))
        put("name", AttributeValue.fromS(exercise.name))
        put("mainMuscleGroup", AttributeValue.fromS(exercise.mainMuscleGroup.storedName))
        exercise.secondaryMuscleGroup?.let { put("secondaryMuscleGroup", AttributeValue.fromS(it.storedName)) }
    }

    private fun exerciseOf(item: Map<String, AttributeValue>) = Exercise(
        id = item.getValue("id").s(),
        name = item.getValue("name").s(),
        mainMuscleGroup = muscleGroupOf(item.getValue("mainMuscleGroup").s()),
        secondaryMuscleGroup = item["secondaryMuscleGroup"]?.let { muscleGroupOf(it.s()) },
        source = ExerciseSource.CUSTOM,
    )
}

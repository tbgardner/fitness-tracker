package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.exercise.muscleGroupOf
import io.github.tbgardner.fitness.backend.exercise.storedName
import io.github.tbgardner.fitness.backend.profile.profileKey
import io.github.tbgardner.fitness.shared.calculation.previousPerformance
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlinx.datetime.LocalDate
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.time.Instant
import kotlin.time.toJavaInstant

private const val CONDITION_FAILED = "ConditionalCheckFailed"
private const val WORKOUT_PREFIX = "WORKOUT#"
private const val PERFORMANCE_PREFIX = "PERF#"

/** One performance item per workout and exercise, so of the two latest at most one is the excluded workout's. */
private const val PREVIOUS_CANDIDATES = 2

/** The position of the profile check in the transaction, as its cancellation reasons are listed. */
private const val PROFILE_CHECK = 0

private val SORTABLE_INSTANT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC)

/**
 * The `<utcInstant>` of the sort keys of DES-001 §5.2. Always with nine decimals of a second, so that the keys sort in the order
 * of the instants: `Instant.toString()` leaves the decimals out when they are zero, and `10:00:00.5Z` sorts before `10:00:00Z`.
 */
internal fun sortableInstant(instant: Instant): String = SORTABLE_INSTANT.format(instant.toJavaInstant())

/** The workout and performance items of DES-001 §5.2, both under `PK` = `USER#<userId>`. */
class DynamoDbWorkoutStore(private val client: DynamoDbClient, private val tableName: String) : WorkoutStore {
    override fun find(userId: String, workoutId: String): Workout? {
        // Consistent, so that a workout can be read as soon as its create has been answered.
        val response = client.getItem { it.tableName(tableName).key(keyOf(userId, WORKOUT_PREFIX + workoutId)).consistentRead(true) }
        return if (response.hasItem()) workoutOf(response.item()) else null
    }

    override fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout> {
        // `~` sorts after `#`, so every key of a workout on [to] is within the upper bound (DES-001 AP-1).
        val bounds = mapOf(":pk" to string("USER#$userId"), ":from" to string(from.toString()), ":to" to string("$to~"))
        val found = mutableListOf<Workout>()
        var startKey: Map<String, AttributeValue>? = null
        do {
            val request =
                QueryRequest.builder()
                    .tableName(tableName)
                    .indexName("GSI1")
                    .keyConditionExpression("GSI1PK = :pk AND GSI1SK BETWEEN :from AND :to")
                    .expressionAttributeValues(bounds)
                    .apply { startKey?.let(::exclusiveStartKey) }
                    .build()
            val response = client.query(request)
            found += response.items().map(::workoutOf)
            startKey = response.lastEvaluatedKey()?.takeIf { it.isNotEmpty() }
        } while (startKey != null)
        return found
    }

    override fun create(userId: String, workout: Workout): Boolean {
        val profileExists =
            TransactWriteItem.builder()
                .conditionCheck { it.tableName(tableName).key(profileKey(userId)).conditionExpression("attribute_exists(PK)") }
                .build()
        val performances =
            workout.exercises.map { PerformanceItem(it.exerciseId, workout.id, workout.performedAt, it.sets) }
        val puts = listOf(itemOf(userId, workout)) + performances.map { itemOf(userId, it) }
        val items =
            listOf(profileExists) + puts.map { item -> TransactWriteItem.builder().put { it.tableName(tableName).item(item) }.build() }
        return try {
            client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(items).build())
            true
        } catch (e: TransactionCanceledException) {
            if (e.cancellationReasons().getOrNull(PROFILE_CHECK)?.code() != CONDITION_FAILED) throw e
            false
        }
    }

    override fun previousPerformance(
        userId: String,
        exerciseId: String,
        before: PerformedAt,
        excludeWorkoutId: String?,
    ): PerformanceItem? {
        val prefix = "$PERFORMANCE_PREFIX$exerciseId#"
        // The upper bound has no `#<workoutId>`, so every key of a workout performed at [before] itself sorts after it.
        val bounds = mapOf(":from" to string(prefix), ":to" to string(prefix + sortableInstant(before.instant)))
        val request =
            QueryRequest.builder()
                .tableName(tableName)
                .keyConditionExpression("PK = :pk AND SK BETWEEN :from AND :to")
                .expressionAttributeValues(bounds + (":pk" to string("USER#$userId")))
                .scanIndexForward(false)
                .limit(PREVIOUS_CANDIDATES)
                // Consistent, so that a workout counts as soon as its create has been answered.
                .consistentRead(true)
                .build()
        val latest = client.query(request).items().map(::performanceOf)
        return previousPerformance(latest, exerciseId, before, excludeWorkoutId)
    }

    override fun performanceItems(userId: String): List<PerformanceItem> {
        val bounds = mapOf(":pk" to string("USER#$userId"), ":prefix" to string(PERFORMANCE_PREFIX))
        val found = mutableListOf<PerformanceItem>()
        var startKey: Map<String, AttributeValue>? = null
        do {
            val request =
                QueryRequest.builder()
                    .tableName(tableName)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                    .expressionAttributeValues(bounds)
                    // Consistent, so that a workout counts as soon as its create has been answered.
                    .consistentRead(true)
                    .apply { startKey?.let(::exclusiveStartKey) }
                    .build()
            val response = client.query(request)
            found += response.items().map(::performanceOf)
            startKey = response.lastEvaluatedKey()?.takeIf { it.isNotEmpty() }
        } while (startKey != null)
        return found
    }

    private fun keyOf(userId: String, sortKey: String) = mapOf("PK" to string("USER#$userId"), "SK" to string(sortKey))

    private fun itemOf(userId: String, workout: Workout): Map<String, AttributeValue> {
        val instant = sortableInstant(workout.performedAt.instant)
        return keyOf(userId, WORKOUT_PREFIX + workout.id) +
            mapOf(
                "GSI1PK" to string("USER#$userId"),
                "GSI1SK" to string("${workout.localDate}#$instant#${workout.id}"),
                "id" to string(workout.id),
                "performedAt" to string(workout.performedAt.toString()),
                "localDate" to string(workout.localDate.toString()),
                "exercises" to list(workout.exercises.map { map("exerciseId" to string(it.exerciseId), "sets" to setsOf(it.sets)) }),
                "mainMuscleGroups" to list(workout.mainMuscleGroups.map { string(it.storedName) }),
                "createdAt" to string(workout.createdAt.toString()),
                "updatedAt" to string(workout.updatedAt.toString()),
            )
    }

    private fun itemOf(userId: String, performance: PerformanceItem): Map<String, AttributeValue> {
        val instant = sortableInstant(performance.performedAt.instant)
        return keyOf(userId, "$PERFORMANCE_PREFIX${performance.exerciseId}#$instant#${performance.workoutId}") +
            mapOf(
                "exerciseId" to string(performance.exerciseId),
                "workoutId" to string(performance.workoutId),
                "performedAt" to string(performance.performedAt.toString()),
                "sets" to setsOf(performance.sets),
            )
    }

    /** The sets as a list, whose order is the set number (SPEC-001/BR-4). */
    private fun setsOf(sets: List<WorkoutSet>) = list(sets.map { map("reps" to number(it.reps), "weightKg" to number(it.weightKg)) })

    private fun workoutOf(item: Map<String, AttributeValue>) = Workout(
        id = item.getValue("id").s(),
        performedAt = PerformedAt.parse(item.getValue("performedAt").s()),
        exercises = item.getValue("exercises").l().map { exercise ->
            WorkoutExercise(exercise.m().getValue("exerciseId").s(), setsOf(exercise.m().getValue("sets")))
        },
        mainMuscleGroups = item.getValue("mainMuscleGroups").l().map { muscleGroupOf(it.s()) },
        createdAt = Instant.parse(item.getValue("createdAt").s()),
        updatedAt = Instant.parse(item.getValue("updatedAt").s()),
    )

    private fun setsOf(value: AttributeValue) =
        value.l().map { WorkoutSet(it.m().getValue("reps").n().toInt(), it.m().getValue("weightKg").n().toDouble()) }

    private fun performanceOf(item: Map<String, AttributeValue>) = PerformanceItem(
        exerciseId = item.getValue("exerciseId").s(),
        workoutId = item.getValue("workoutId").s(),
        performedAt = PerformedAt.parse(item.getValue("performedAt").s()),
        sets = setsOf(item.getValue("sets")),
    )

    private fun string(value: String) = AttributeValue.fromS(value)

    private fun number(value: Number) = AttributeValue.fromN(value.toString())

    private fun list(values: List<AttributeValue>) = AttributeValue.fromL(values)

    private fun map(vararg entries: Pair<String, AttributeValue>) = AttributeValue.fromM(mapOf(*entries))
}

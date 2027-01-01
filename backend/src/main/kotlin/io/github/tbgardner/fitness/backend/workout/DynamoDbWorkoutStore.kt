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
private const val WORKOUT_PUT = 1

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

    override fun findTimed(userId: String, workoutId: String): TimedWorkout? {
        val response = client.getItem { it.tableName(tableName).key(keyOf(userId, WORKOUT_PREFIX + workoutId)).consistentRead(true) }
        return if (response.hasItem()) timedWorkoutOf(response.item()) else null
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

    override fun create(userId: String, workout: Workout): Boolean = createTimed(userId, workout, emptyList())

    override fun createTimed(userId: String, workout: Workout, setTimes: SetTimes): Boolean =
        createOnceTimed(userId, workout, setTimes) == WorkoutCreateResult.DONE

    override fun createOnceTimed(userId: String, workout: Workout, setTimes: SetTimes): WorkoutCreateResult {
        val profileExists =
            TransactWriteItem.builder()
                .conditionCheck { it.tableName(tableName).key(profileKey(userId)).conditionExpression("attribute_exists(PK)") }
                .build()
        val performances =
            workout.exercises.map { PerformanceItem(it.exerciseId, workout.id, workout.performedAt, it.sets) }
        val workoutPut =
            TransactWriteItem.builder()
                .put { it.tableName(tableName).item(itemOf(userId, workout, setTimes)).conditionExpression("attribute_not_exists(PK)") }
                .build()
        val items =
            listOf(profileExists, workoutPut) +
                performances.map { item -> TransactWriteItem.builder().put { it.tableName(tableName).item(itemOf(userId, item)) }.build() }
        return try {
            client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(items).build())
            WorkoutCreateResult.DONE
        } catch (e: TransactionCanceledException) {
            val failed = e.cancellationReasons().map { it.code() == CONDITION_FAILED }
            when {
                failed.getOrNull(PROFILE_CHECK) == true -> WorkoutCreateResult.NO_PROFILE
                failed.getOrNull(WORKOUT_PUT) == true -> WorkoutCreateResult.EXISTS
                else -> throw e
            }
        }
    }

    override fun update(userId: String, previous: Workout, updated: Workout): ChangeResult =
        updateTimed(userId, previous, updated, emptyList())

    override fun updateTimed(userId: String, previous: Workout, updated: Workout, setTimes: SetTimes): ChangeResult {
        val profileExists =
            TransactWriteItem.builder()
                .conditionCheck { it.tableName(tableName).key(profileKey(userId)).conditionExpression("attribute_exists(PK)") }
                .build()
        val workoutPut = itemOf(userId, updated, setTimes)
        val performances = updated.exercises.map {
            itemOf(userId, PerformanceItem(it.exerciseId, updated.id, updated.performedAt, it.sets))
        }
        // One item can't be written twice in a transaction: an item of the old workout that has the same key as a new one is replaced.
        val overwritten = performances.map { it.getValue("SK").s() }.toSet()
        val deletes = performanceKeys(userId, previous).filter { it.getValue("SK").s() !in overwritten }
        val items =
            listOf(profileExists) +
                TransactWriteItem.builder()
                    .put {
                        it.tableName(tableName)
                            .item(workoutPut)
                            .conditionExpression("updatedAt = :previous")
                            .expressionAttributeValues(mapOf(":previous" to string(previous.updatedAt.toString())))
                    }
                    .build() +
                deletes.map { key -> TransactWriteItem.builder().delete { it.tableName(tableName).key(key) }.build() } +
                performances.map { item -> TransactWriteItem.builder().put { it.tableName(tableName).item(item) }.build() }
        return transact(items)
    }

    override fun delete(userId: String, previous: Workout): ChangeResult {
        val workoutDelete =
            TransactWriteItem.builder()
                .delete {
                    it.tableName(tableName)
                        .key(keyOf(userId, WORKOUT_PREFIX + previous.id))
                        .conditionExpression("updatedAt = :previous")
                        .expressionAttributeValues(mapOf(":previous" to string(previous.updatedAt.toString())))
                }
                .build()
        val items =
            listOf(workoutDelete) +
                performanceKeys(userId, previous).map { key ->
                    TransactWriteItem.builder().delete { it.tableName(tableName).key(key) }.build()
                }
        return transact(items)
    }

    /** Runs the transaction; its first item is the profile check of an update or the workout condition of a deletion. */
    private fun transact(items: List<TransactWriteItem>): ChangeResult = try {
        client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(items).build())
        ChangeResult.DONE
    } catch (e: TransactionCanceledException) {
        val failed = e.cancellationReasons().map { it.code() == CONDITION_FAILED }
        when {
            items.first().conditionCheck() != null && failed.getOrNull(PROFILE_CHECK) == true -> ChangeResult.NO_PROFILE
            failed.any { it } -> ChangeResult.CHANGED
            else -> throw e
        }
    }

    private fun performanceKeys(userId: String, workout: Workout) = workout.exercises.map {
        keyOf(userId, performanceSortKey(PerformanceItem(it.exerciseId, workout.id, workout.performedAt, it.sets)))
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

    private fun itemOf(userId: String, workout: Workout, setTimes: SetTimes): Map<String, AttributeValue> {
        val instant = sortableInstant(workout.performedAt.instant)
        return keyOf(userId, WORKOUT_PREFIX + workout.id) +
            mapOf(
                "GSI1PK" to string("USER#$userId"),
                "GSI1SK" to string("${workout.localDate}#$instant#${workout.id}"),
                "id" to string(workout.id),
                "performedAt" to string(workout.performedAt.toString()),
                "localDate" to string(workout.localDate.toString()),
                "exercises" to list(
                    workout.exercises.mapIndexed { e, it ->
                        map("exerciseId" to string(it.exerciseId), "sets" to setsOf(it.sets) { s -> setTimes.timeOf(e, s) })
                    },
                ),
                "mainMuscleGroups" to list(workout.mainMuscleGroups.map { string(it.storedName) }),
                "createdAt" to string(workout.createdAt.toString()),
                "updatedAt" to string(workout.updatedAt.toString()),
            )
    }

    private fun performanceSortKey(performance: PerformanceItem) =
        "$PERFORMANCE_PREFIX${performance.exerciseId}#${sortableInstant(performance.performedAt.instant)}#${performance.workoutId}"

    private fun itemOf(userId: String, performance: PerformanceItem): Map<String, AttributeValue> =
        keyOf(userId, performanceSortKey(performance)) +
            mapOf(
                "exerciseId" to string(performance.exerciseId),
                "workoutId" to string(performance.workoutId),
                "performedAt" to string(performance.performedAt.toString()),
                "sets" to setsOf(performance.sets),
            )

    /** The sets as a list, whose order is the set number (SPEC-001/BR-4). */
    private fun setsOf(sets: List<WorkoutSet>, timeOf: (Int) -> Instant? = { null }) = list(
        sets.mapIndexed { index, set ->
            // `drop` is written only when true (ARCH-005 §5.2).
            val attributes = mutableMapOf("reps" to number(set.reps), "weightKg" to number(set.weightKg))
            if (set.drop) attributes["drop"] = AttributeValue.builder().bool(true).build()
            // `finishedAt` only when the set has one (ARCH-006 §5.2); the performance items never get it.
            timeOf(index)?.let { attributes["finishedAt"] = string(it.toString()) }
            map(attributes)
        },
    )

    private fun workoutOf(item: Map<String, AttributeValue>) = timedWorkoutOf(item).workout

    private fun timedWorkoutOf(item: Map<String, AttributeValue>) = TimedWorkout(workoutWithoutTimesOf(item), setTimesOf(item))

    /** The set times of a stored workout item; an item of before ARCH-006 has none. */
    private fun setTimesOf(item: Map<String, AttributeValue>): SetTimes = item.getValue("exercises").l().map { exercise ->
        exercise.m().getValue("sets").l().map { set -> set.m()["finishedAt"]?.s()?.let { Instant.parse(it) } }
    }

    private fun workoutWithoutTimesOf(item: Map<String, AttributeValue>) = Workout(
        id = item.getValue("id").s(),
        performedAt = PerformedAt.parse(item.getValue("performedAt").s()),
        exercises = item.getValue("exercises").l().map { exercise ->
            WorkoutExercise(exercise.m().getValue("exerciseId").s(), setsOf(exercise.m().getValue("sets")))
        },
        mainMuscleGroups = item.getValue("mainMuscleGroups").l().map { muscleGroupOf(it.s()) },
        createdAt = Instant.parse(item.getValue("createdAt").s()),
        updatedAt = Instant.parse(item.getValue("updatedAt").s()),
    )

    private fun setsOf(value: AttributeValue) = value.l().map {
        val set = it.m()
        WorkoutSet(
            set.getValue("reps").n().toInt(),
            set.getValue("weightKg").n().toDouble(),
            set["drop"]?.bool() == true,
        )
    }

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

    private fun map(entries: Map<String, AttributeValue>) = AttributeValue.fromM(entries)
}

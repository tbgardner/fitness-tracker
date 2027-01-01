package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.PutRequest
import software.amazon.awssdk.services.dynamodb.model.WriteRequest
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.fail

/*
 * Items of the old form (PLAN-005/TASK-6; TST-005 strategy, integration level; ARCH-005 §5.2).
 *
 * The form of the workout, performance and custom-exercise items below is COPIED from the store's code as it was before
 * PLAN-005/TASK-12: backend/.../workout/DynamoDbWorkoutStore.kt (itemOf for a workout and for a performance, setsOf) and
 * backend/.../exercise/DynamoDbExerciseStore.kt (itemOf). A set has `reps` and `weightKg`, and `drop` when true (PLAN-006/TASK-7: the form of today), never `finishedAt`. A test puts them
 * into the dev table for a fixed account, through the test role (BatchWriteItem, which allows puts), and reads them back through
 * the API, to show that data written before this change still reads the same (CP-005/NFR-3). It is not kept in step with the
 * store's later code: the old form is what it is.
 */

/**
 * One set of an item of the form of before PLAN-006: reps and weight in kg, and `drop` only when true, as the store writes it today
 * (ARCH-005 §5.2). Never a `finishedAt` (ARCH-006 §5.2: a set may have it from this change on).
 */
data class OldSet(val reps: Int, val weightKg: Double, val drop: Boolean = false)

/** One exercise of an old-form workout. */
data class OldExercise(val exerciseId: String, val sets: List<OldSet>)

/** The `<utcInstant>` of the sort keys: always nine decimals of a second (DES-001 §5.2), copied from the store. */
private val OLD_SORTABLE_INSTANT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC)

private fun s(value: String) = AttributeValue.fromS(value)

private fun n(value: Number) = AttributeValue.fromN(value.toString())

private fun oldSets(sets: List<OldSet>) = AttributeValue.fromL(
    sets.map {
        val attributes = mutableMapOf("reps" to n(it.reps), "weightKg" to n(it.weightKg))
        if (it.drop) attributes["drop"] = AttributeValue.fromBool(true)
        AttributeValue.fromM(attributes)
    },
)

/** The account's `sub` (the id in the partition `USER#<sub>`), read with AdminGetUser through the test role. */
fun ApiUser.sub(): String {
    val user = DevPool.cognito.adminGetUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(email) }
    return user.userAttributes().firstOrNull { it.name() == "sub" }?.value() ?: fail("given: the account has no sub")
}

/**
 * Puts a workout of the old form, and one performance item per exercise, into the dev table under this account's partition
 * (a set has no `finishedAt`; `drop` only where [OldSet.drop] is true). [performedAt] is ISO 8601 with offset or `Z`; [localDate] the workout's local date, `YYYY-MM-DD`;
 * [mainMuscleGroups] as stored (lower case, for example `legs`). It can then be read through getWorkout, listWorkouts and the
 * other reads. The account must have its profile (a fixed account has).
 */
fun ApiUser.putOldFormWorkout(
    workoutId: String,
    performedAt: String,
    localDate: String,
    exercises: List<OldExercise>,
    mainMuscleGroups: List<String>,
    createdAt: String = performedAt,
    updatedAt: String = createdAt,
) {
    val pk = "USER#${sub()}"
    val instant = OLD_SORTABLE_INSTANT.format(OffsetDateTime.parse(performedAt).toInstant())
    val workout =
        mapOf(
            "PK" to s(pk),
            "SK" to s("WORKOUT#$workoutId"),
            "GSI1PK" to s(pk),
            "GSI1SK" to s("$localDate#$instant#$workoutId"),
            "id" to s(workoutId),
            "performedAt" to s(performedAt),
            "localDate" to s(localDate),
            "exercises" to AttributeValue.fromL(
                exercises.map { AttributeValue.fromM(mapOf("exerciseId" to s(it.exerciseId), "sets" to oldSets(it.sets))) },
            ),
            "mainMuscleGroups" to AttributeValue.fromL(mainMuscleGroups.map(::s)),
            "createdAt" to s(createdAt),
            "updatedAt" to s(updatedAt),
        )
    val performances =
        exercises.map {
            mapOf(
                "PK" to s(pk),
                "SK" to s("PERF#${it.exerciseId}#$instant#$workoutId"),
                "exerciseId" to s(it.exerciseId),
                "workoutId" to s(workoutId),
                "performedAt" to s(performedAt),
                "sets" to oldSets(it.sets),
            )
        }
    batchPut(listOf(workout) + performances)
}

/**
 * Puts a custom exercise of the old form into the dev table under this account's partition: `id`, `name`, `mainMuscleGroup` and,
 * when given, `secondaryMuscleGroup` (as stored, lower case). The name lock the API writes with it is not put.
 */
fun ApiUser.putOldFormExercise(id: String, name: String, mainMuscleGroup: String, secondaryMuscleGroup: String? = null) {
    val pk = "USER#${sub()}"
    batchPut(
        listOf(
            buildMap {
                put("PK", s(pk))
                put("SK", s("EX#$id"))
                put("id", s(id))
                put("name", s(name))
                put("mainMuscleGroup", s(mainMuscleGroup))
                secondaryMuscleGroup?.let { put("secondaryMuscleGroup", s(it)) }
            },
        ),
    )
}

/** Writes the items to the dev data table, 25 per batch, retrying unprocessed items (as [FixedAccounts] does for deletes). */
internal fun batchPut(items: List<Map<String, AttributeValue>>) {
    items.chunked(25).forEach { batch ->
        var pending = batch.map { WriteRequest.builder().putRequest(PutRequest.builder().item(it).build()).build() }
        var attempt = 0
        while (pending.isNotEmpty()) {
            if (attempt++ >= 8) fail("given: the items of the old form could not be written")
            if (attempt > 1) Thread.sleep(100L shl minOf(attempt, 6))
            pending = DevPool.dynamoDb.batchWriteItem { it.requestItems(mapOf(DevStack.DATA_TABLE_NAME to pending)) }
                .unprocessedItems()[DevStack.DATA_TABLE_NAME].orEmpty()
        }
    }
}

/** The answer to a request sent as JSON text: the HTTP status and the body (for a test that reads a field of it). */
data class JsonAnswer(val status: Int, val body: String)

/**
 * createWorkout (POST /workouts) with [json] as the body, as written, with the user's token and through the test's own HTTP
 * client: a body the shared request type can't express, such as one with an `id` or a `drop` (ARCH-005 openapi 3.1.0).
 */
suspend fun ApiUser.createWorkoutJson(json: String): JsonAnswer = withContext(Dispatchers.IO) {
    val token = (app.client.accessToken() as? AuthResult.Success)?.value?.value ?: fail("no access token for createWorkout")
    val request = HttpRequest.newBuilder(URI.create(DevStack.API_URL.trimEnd('/') + "/workouts"))
        .header("Authorization", "Bearer $token")
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json))
        .build()
    val response = HttpClient.newHttpClient().use { it.send(request, HttpResponse.BodyHandlers.ofString()) }
    JsonAnswer(response.statusCode(), response.body())
}

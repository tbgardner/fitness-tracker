package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.CancellationReason
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// PLAN-001/TASK-36: the requests of the workout operations to DynamoDB (DES-001 AP-2, AP-3, D-6, §5.2).
class DynamoDbWorkoutStoreTest {
    private val workout =
        Workout(
            id = "w-1",
            performedAt = PerformedAt.parse("2026-11-19T00:30:00+02:00"),
            exercises = listOf(
                WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0), WorkoutSet(3, 62.55))),
                WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(8, 60.0))),
            ),
            mainMuscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.LEGS),
            createdAt = NOW,
            updatedAt = NOW,
        )

    /** Records the requests and keeps what is put; cancels a transaction with [cancelled] reasons. */
    private class FakeTable(private val cancelled: List<String>? = null) : DynamoDbClient {
        val writes = mutableListOf<TransactWriteItemsRequest>()
        val reads = mutableListOf<GetItemRequest>()
        private val stored = mutableListOf<Map<String, AttributeValue>>()

        override fun transactWriteItems(request: TransactWriteItemsRequest): TransactWriteItemsResponse {
            writes += request
            cancelled?.let { codes ->
                throw TransactionCanceledException.builder()
                    .cancellationReasons(codes.map { CancellationReason.builder().code(it).build() })
                    .build()
            }
            stored += request.transactItems().filter { it.put() != null }.map { it.put().item() }
            return TransactWriteItemsResponse.builder().build()
        }

        override fun getItem(request: GetItemRequest): GetItemResponse {
            reads += request
            val item = stored.find { it["PK"] == request.key()["PK"] && it["SK"] == request.key()["SK"] }
            return GetItemResponse.builder().apply { if (item != null) item(item) }.build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    private fun Map<String, AttributeValue>.string(name: String) = getValue(name).s()

    @Test
    fun aCreateChecksTheProfileAndPutsTheWorkoutAndOnePerformanceItemPerExerciseInOneTransaction() {
        val table = FakeTable()

        assertTrue(DynamoDbWorkoutStore(table, "fitness-dev").create(USER_ID, workout))

        val items = table.writes.single().transactItems()
        assertEquals(4, items.size)
        val check = items.first().conditionCheck()
        assertEquals("USER#$USER_ID", check.key().string("PK"))
        assertEquals("PROFILE", check.key().string("SK"))
        assertEquals("attribute_exists(PK)", check.conditionExpression())
        assertEquals("fitness-dev", check.tableName())
        val puts = items.drop(1).map { it.put() }
        assertEquals(listOf("fitness-dev"), puts.map { it.tableName() }.distinct())
        assertEquals(listOf("USER#$USER_ID"), puts.map { it.item().string("PK") }.distinct())
        assertEquals(
            listOf(
                "WORKOUT#w-1",
                "PERF#back-squat#2026-11-18T22:30:00.000000000Z#w-1",
                "PERF#barbell-bench-press#2026-11-18T22:30:00.000000000Z#w-1",
            ),
            puts.map { it.item().string("SK") },
        )
        val item = puts.first().item()
        assertEquals("USER#$USER_ID", item.string("GSI1PK"))
        // The calendar day is the local one (D-8), the order within it the UTC instant's.
        assertEquals("2026-11-19#2026-11-18T22:30:00.000000000Z#w-1", item.string("GSI1SK"))
        assertEquals("2026-11-19", item.string("localDate"))
        assertEquals("2026-11-19T00:30:00+02:00", item.string("performedAt"))
        assertEquals(listOf("chest", "legs"), item.getValue("mainMuscleGroups").l().map { it.s() })
        val performance = puts[1].item()
        assertEquals("back-squat", performance.string("exerciseId"))
        assertEquals("w-1", performance.string("workoutId"))
        assertEquals("2026-11-19T00:30:00+02:00", performance.string("performedAt"))
        assertEquals(listOf("5", "3"), performance.getValue("sets").l().map { it.m().getValue("reps").n() })
        assertEquals(listOf("100.0", "62.55"), performance.getValue("sets").l().map { it.m().getValue("weightKg").n() })
        assertNull(performance["GSI1PK"])
    }

    @Test
    fun aStoredWorkoutIsReadBackWithAConsistentGetOfItsKey() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-dev")
        store.create(USER_ID, workout)

        assertEquals(workout, store.find(USER_ID, "w-1"))
        assertNull(store.find("another-user", "w-1"))

        val read = table.reads.first()
        assertEquals("fitness-dev", read.tableName())
        assertEquals("USER#$USER_ID", read.key().string("PK"))
        assertEquals("WORKOUT#w-1", read.key().string("SK"))
        assertEquals(true, read.consistentRead())
    }

    @Test
    fun aFailedProfileCheckStoresNothingAndAnyOtherCancellationFails() {
        fun create(vararg codes: String) = DynamoDbWorkoutStore(FakeTable(codes.toList()), "fitness-dev").create(USER_ID, workout)

        assertFalse(create("ConditionalCheckFailed", "None", "None", "None"))
        assertFailsWith<TransactionCanceledException> { create("TransactionConflict", "None", "None", "None") }
    }

    @Test
    fun theInstantsOfTheSortKeysSortInTheOrderOfTime() {
        val instants =
            listOf("2026-11-19T10:00:00Z", "2026-11-19T10:00:00.000001Z", "2026-11-19T10:00:00.5Z", "2026-11-19T10:00:01Z")
                .map { sortableInstant(Instant.parse(it)) }

        assertEquals(instants.sorted(), instants)
    }
}

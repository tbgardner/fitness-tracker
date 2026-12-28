package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.CancellationReason
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import software.amazon.awssdk.services.dynamodb.model.QueryRequest
import software.amazon.awssdk.services.dynamodb.model.QueryResponse
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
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
        val queries = mutableListOf<QueryRequest>()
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

        /** Only the key condition of AP-4: `SK BETWEEN` in one partition, in the order of the sort keys, up to the limit. */
        override fun query(request: QueryRequest): QueryResponse {
            queries += request
            val values = request.expressionAttributeValues()
            val (pk, sk) = if (request.indexName() == "GSI1") "GSI1PK" to "GSI1SK" else "PK" to "SK"
            val prefix = values[":prefix"]?.s()
            val range = if (prefix == null) values.getValue(":from").s()..values.getValue(":to").s() else null
            val inRange = { item: Map<String, AttributeValue> ->
                val key = item[sk]?.s()
                if (prefix != null) key?.startsWith(prefix) == true else key in checkNotNull(range)
            }
            val found = stored.filter { it[pk] == values[":pk"] && inRange(it) }.sortedBy { it.getValue(sk).s() }
            val ordered = if (request.scanIndexForward() == false) found.reversed() else found
            return QueryResponse.builder().items(ordered.take(request.limit() ?: Int.MAX_VALUE)).build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    private fun Map<String, AttributeValue>.string(name: String) = getValue(name).s()

    @Test
    fun aCreateChecksTheProfileAndPutsTheWorkoutAndOnePerformanceItemPerExerciseInOneTransaction() {
        val table = FakeTable()

        assertEquals(WorkoutCreateResult.DONE, DynamoDbWorkoutStore(table, "fitness-dev").createOnce(USER_ID, workout))

        val items = table.writes.single().transactItems()
        assertEquals(4, items.size)
        val check = items.first().conditionCheck()
        assertEquals("USER#$USER_ID", check.key().string("PK"))
        assertEquals("PROFILE", check.key().string("SK"))
        assertEquals("attribute_exists(PK)", check.conditionExpression())
        assertEquals("fitness-dev", check.tableName())
        val puts = items.drop(1).map { it.put() }
        assertEquals("attribute_not_exists(PK)", puts.first().conditionExpression())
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

    private val edited =
        workout.copy(
            performedAt = PerformedAt.parse("2026-11-18T10:00:00Z"),
            exercises = listOf(
                WorkoutExercise("back-squat", listOf(WorkoutSet(5, 102.5))),
                WorkoutExercise("leg-press", listOf(WorkoutSet(10, 150.0))),
            ),
            updatedAt = NOW + kotlin.time.Duration.parse("1h"),
        )

    @Test
    fun anUpdateChecksTheProfileAndTheStoredWorkoutAndDeletesTheOldPerformanceItemsInOneTransaction() {
        val table = FakeTable()

        assertEquals(ChangeResult.DONE, DynamoDbWorkoutStore(table, "fitness-dev").update(USER_ID, workout, edited))

        val items = table.writes.single().transactItems()
        assertEquals("attribute_exists(PK)", items[0].conditionCheck().conditionExpression())
        val workoutPut = items[1].put()
        assertEquals("WORKOUT#w-1", workoutPut.item().string("SK"))
        assertEquals("updatedAt = :previous", workoutPut.conditionExpression())
        assertEquals(NOW.toString(), workoutPut.expressionAttributeValues().getValue(":previous").s())
        assertEquals(
            listOf(
                "PERF#back-squat#2026-11-18T22:30:00.000000000Z#w-1",
                "PERF#barbell-bench-press#2026-11-18T22:30:00.000000000Z#w-1",
            ),
            items.mapNotNull { it.delete()?.key()?.string("SK") },
        )
        assertEquals(
            listOf(
                "PERF#back-squat#2026-11-18T10:00:00.000000000Z#w-1",
                "PERF#leg-press#2026-11-18T10:00:00.000000000Z#w-1",
            ),
            items.drop(2).mapNotNull { it.put()?.item()?.string("SK") },
        )
    }

    @Test
    fun anItemThatTheUpdateWritesAgainIsNotAlsoDeleted() {
        val table = FakeTable()
        val sameKeys = workout.copy(exercises = workout.exercises.take(1).map { it.copy(sets = listOf(WorkoutSet(6, 80.0))) })

        DynamoDbWorkoutStore(table, "fitness-dev").update(USER_ID, workout, sameKeys)

        val items = table.writes.single().transactItems()
        assertEquals(
            listOf("PERF#barbell-bench-press#2026-11-18T22:30:00.000000000Z#w-1"),
            items.mapNotNull {
                it.delete()?.key()?.string("SK")
            },
        )
        assertEquals(1, items.count { it.put()?.item()?.string("SK") == "PERF#back-squat#2026-11-18T22:30:00.000000000Z#w-1" })
    }

    @Test
    fun aDeleteRemovesTheWorkoutAndItsPerformanceItemsInOneTransaction() {
        val table = FakeTable()

        assertEquals(ChangeResult.DONE, DynamoDbWorkoutStore(table, "fitness-dev").delete(USER_ID, workout))

        val items = table.writes.single().transactItems()
        assertEquals(
            listOf(
                "WORKOUT#w-1",
                "PERF#back-squat#2026-11-18T22:30:00.000000000Z#w-1",
                "PERF#barbell-bench-press#2026-11-18T22:30:00.000000000Z#w-1",
            ),
            items.map { it.delete().key().string("SK") },
        )
        assertEquals("updatedAt = :previous", items.first().delete().conditionExpression())
    }

    @Test
    fun theOutcomeOfACancelledChangeTellsAMissingProfileFromAChangedWorkout() {
        fun update(vararg codes: String) = DynamoDbWorkoutStore(FakeTable(codes.toList()), "fitness-dev").update(USER_ID, workout, edited)

        fun delete(vararg codes: String) = DynamoDbWorkoutStore(FakeTable(codes.toList()), "fitness-dev").delete(USER_ID, workout)

        assertEquals(ChangeResult.NO_PROFILE, update("ConditionalCheckFailed", "None", "None"))
        assertEquals(ChangeResult.CHANGED, update("None", "ConditionalCheckFailed", "None"))
        assertEquals(ChangeResult.CHANGED, delete("ConditionalCheckFailed", "None", "None"))
        assertFailsWith<TransactionCanceledException> { update("None", "TransactionConflict", "None") }
        assertFailsWith<TransactionCanceledException> { delete("TransactionConflict", "None", "None") }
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
    fun aFailedProfileCheckStoresNothingAnExistingIdIsReportedAndAnyOtherCancellationFails() {
        fun create(vararg codes: String) = DynamoDbWorkoutStore(FakeTable(codes.toList()), "fitness-dev").createOnce(USER_ID, workout)

        assertEquals(WorkoutCreateResult.NO_PROFILE, create("ConditionalCheckFailed", "None", "None", "None"))
        assertEquals(WorkoutCreateResult.EXISTS, create("None", "ConditionalCheckFailed", "None", "None"))
        assertFailsWith<TransactionCanceledException> { create("TransactionConflict", "None", "None", "None") }
    }

    @Test
    fun aDropIsWrittenOnlyWhenTrueAndReadBackAndOldSetsReadAsNoDrop() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-dev")
        val sets = listOf(WorkoutSet(8, 60.0), WorkoutSet(6, 40.0, drop = true))
        val dropped = workout.copy(exercises = listOf(WorkoutExercise("back-squat", sets)))
        store.create(USER_ID, dropped)

        val written = table.writes.single().transactItems().map { it.put()?.item() }.filterNotNull()
        written.forEach { item ->
            val stored = (item["sets"] ?: item.getValue("exercises").l().first().m().getValue("sets")).l().map { it.m() }
            if (item["SK"]?.s()?.startsWith("PERF#back-squat") == true || item["SK"]?.s()?.startsWith("WORKOUT#") == true) {
                assertEquals(listOf(false, true), stored.map { "drop" in it }, "drop only on the set that is one")
            }
        }
        assertEquals(sets, store.find(USER_ID, "w-1")!!.exercises.single().sets)
        assertEquals(sets, store.performanceItems(USER_ID).single { it.exerciseId == "back-squat" }.sets)
    }

    @Test
    fun theInstantsOfTheSortKeysSortInTheOrderOfTime() {
        val instants =
            listOf("2026-11-19T10:00:00Z", "2026-11-19T10:00:00.000001Z", "2026-11-19T10:00:00.5Z", "2026-11-19T10:00:01Z")
                .map { sortableInstant(Instant.parse(it)) }

        assertEquals(instants.sorted(), instants)
    }

    private fun squatOn(id: String, performedAt: String, reps: Int = 5) = workout.copy(
        id = id,
        performedAt = PerformedAt.parse(performedAt),
        exercises = listOf(WorkoutExercise("back-squat", listOf(WorkoutSet(reps, 100.0), WorkoutSet(3, 62.55)))),
    )

    @Test
    fun thePreviousPerformanceIsAConsistentDescendingQueryOfTheExercisesItemsUpToTheTime() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-dev")
        store.create(USER_ID, squatOn("w-1", "2026-03-01T10:00:00+02:00", reps = 8))

        val previous = store.previousPerformance(USER_ID, "back-squat", PerformedAt.parse("2026-03-08T10:00:00+02:00"), null)

        assertEquals(
            PerformanceItem(
                "back-squat",
                "w-1",
                PerformedAt.parse("2026-03-01T10:00:00+02:00"),
                listOf(WorkoutSet(8, 100.0), WorkoutSet(3, 62.55)),
            ),
            previous,
        )
        val query = table.queries.single()
        assertEquals("fitness-dev", query.tableName())
        assertEquals("PK = :pk AND SK BETWEEN :from AND :to", query.keyConditionExpression())
        assertEquals("USER#$USER_ID", query.expressionAttributeValues().string(":pk"))
        assertEquals("PERF#back-squat#", query.expressionAttributeValues().string(":from"))
        assertEquals("PERF#back-squat#2026-03-08T08:00:00.000000000Z", query.expressionAttributeValues().string(":to"))
        assertEquals(false, query.scanIndexForward())
        assertEquals(true, query.consistentRead())
        assertEquals(2, query.limit())
    }

    @Test
    fun thePreviousPerformanceIsTheLatestEarlierOneOfThatUserAndExerciseButNeverTheExcludedWorkout() {
        val store = DynamoDbWorkoutStore(FakeTable(), "fitness-dev")
        val first = "2026-03-01T10:00:00Z"
        val eighth = "2026-03-08T10:00:00Z"
        store.create(USER_ID, squatOn("w-1", first))
        store.create(USER_ID, squatOn("w-8", eighth))
        store.create(USER_ID, squatOn("w-10", "2026-03-10T10:00:00Z"))

        fun previous(before: String, exclude: String? = null, exercise: String = "back-squat", user: String = USER_ID) =
            store.previousPerformance(user, exercise, PerformedAt.parse(before), exclude)?.workoutId

        assertEquals("w-1", previous(eighth, exclude = "w-8"))
        // A workout performed at the time itself is not before it.
        assertEquals("w-1", previous(eighth))
        assertEquals("w-8", previous("2026-03-08T10:00:00.000000001Z"))
        // The workout being edited may now have a later date than it has stored.
        assertEquals("w-1", previous("2026-03-09T10:00:00Z", exclude = "w-8"))
        assertNull(previous(first))
        assertNull(previous("2026-03-09T10:00:00Z", exercise = "hip-thrust"))
        assertNull(previous("2026-03-09T10:00:00Z", user = "another-user"))
    }

    @Test
    fun theWorkoutsOfALocalDateRangeAreQueriedOnGsi1() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-test")
        val other = workout.copy(id = "w-2", performedAt = PerformedAt.parse("2026-11-20T23:59:00-05:00"))
        val outside = workout.copy(id = "w-3", performedAt = PerformedAt.parse("2026-11-21T00:00:00+02:00"))
        listOf(workout, other, outside).forEach { store.create(USER_ID, it) }

        val found = store.listByLocalDate(USER_ID, kotlinx.datetime.LocalDate(2026, 11, 19), kotlinx.datetime.LocalDate(2026, 11, 20))

        assertEquals(setOf("w-1", "w-2"), found.map { it.id }.toSet())
        val request = table.queries.single()
        assertEquals("GSI1", request.indexName())
        assertEquals("2026-11-20~", request.expressionAttributeValues().getValue(":to").s())
    }

    @Test
    fun thePerformanceItemsOfAUserAreAConsistentQueryOnThePerfPrefix() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-test")
        store.create(USER_ID, workout)
        store.create("someone-else", workout.copy(id = "w-2"))

        val found = store.performanceItems(USER_ID)

        assertEquals(setOf("back-squat", "barbell-bench-press"), found.map { it.exerciseId }.toSet())
        assertEquals(
            listOf(listOf(WorkoutSet(5, 100.0), WorkoutSet(3, 62.55))),
            found.filter {
                it.exerciseId == "back-squat"
            }.map { it.sets },
        )
        val request = table.queries.single()
        assertEquals("PK = :pk AND begins_with(SK, :prefix)", request.keyConditionExpression())
        assertEquals("PERF#", request.expressionAttributeValues().getValue(":prefix").s())
        assertEquals(true, request.consistentRead())
    }

    @Test
    fun aSetTimeIsWrittenInTheWorkoutItemOnlyAndReadBackAndOldItemsReadWithoutOne() {
        val table = FakeTable()
        val store = DynamoDbWorkoutStore(table, "fitness-dev")
        val time = kotlin.time.Instant.parse("2026-11-19T00:03:20Z")
        val times = listOf(listOf(time, null), listOf(null))
        store.createTimed(USER_ID, workout, times)

        val written = table.writes.single().transactItems().mapNotNull { it.put()?.item() }
        val stored = written.single { it["SK"]?.s()?.startsWith("WORKOUT#") == true }
            .getValue("exercises").l().first().m().getValue("sets").l().map { it.m() }
        assertEquals("2026-11-19T00:03:20Z", stored[0].getValue("finishedAt").s())
        assertEquals(false, "finishedAt" in stored[1])
        written.filter { it["SK"]?.s()?.startsWith("PERF#") == true }.forEach { item ->
            assertEquals(false, item.getValue("sets").l().any { "finishedAt" in it.m() })
        }
        assertEquals(TimedWorkout(workout, listOf(listOf(time, null), listOf(null))), store.findTimed(USER_ID, "w-1"))
        assertEquals(workout, store.find(USER_ID, "w-1"))
        assertEquals(workout.exercises.flatMap { it.sets }, store.performanceItems(USER_ID).flatMap { it.sets })

        val old = FakeTable()
        DynamoDbWorkoutStore(old, "fitness-dev").create(USER_ID, workout)
        assertEquals(
            listOf(listOf(null, null), listOf(null)),
            DynamoDbWorkoutStore(old, "fitness-dev").findTimed(USER_ID, "w-1")!!.setTimes,
        )
    }
}

package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiHandler
import io.github.tbgardner.fitness.backend.api.InMemoryExerciseStore
import io.github.tbgardner.fitness.backend.api.InMemoryProfileStore
import io.github.tbgardner.fitness.backend.api.InMemoryWorkoutStore
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.backend.api.call
import io.github.tbgardner.fitness.backend.api.event
import io.github.tbgardner.fitness.backend.api.handler
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val ID = "5f0c3a52-8f1d-4c43-9f3e-0a1b2c3d4e5f"
private const val DATE = "2026-12-06T18:10:00Z"

// PLAN-006/TASK-13: the set time of a set (ARCH-006 D-7, §5.2, AP-4; CP-006/US-7, BR-1).
class SetTimesTest {
    private val profiles = InMemoryProfileStore()
    private val workouts = InMemoryWorkoutStore(profiles)
    private val api: ApiHandler = handler(profiles, exercises = InMemoryExerciseStore(profiles), workouts = workouts)

    private fun at(time: String) = Instant.parse("2026-12-06T${time}Z")

    private fun squat(vararg times: Instant?) =
        WorkoutExerciseInputDto("back-squat", times.mapIndexed { i, t -> SetDto(5, 100.0 + 5 * i, finishedAt = t) })

    private fun create(vararg exercises: WorkoutExerciseInputDto, performedAt: String = DATE, id: String = ID) = api.call(
        event(
            routeKey = "POST /workouts",
            body = ApiJson.encodeToString(
                CreateWorkoutInputDto.serializer(),
                CreateWorkoutInputDto(PerformedAt.parse(performedAt), exercises.toList(), id),
            ),
        ),
    )

    private fun update(vararg exercises: WorkoutExerciseInputDto, performedAt: String = DATE) = api.call(
        event(
            routeKey = "PUT /workouts/{workoutId}",
            pathParameters = mapOf("workoutId" to ID),
            body = ApiJson.encodeToString(
                io.github.tbgardner.fitness.shared.api.WorkoutInputDto.serializer(),
                io.github.tbgardner.fitness.shared.api.WorkoutInputDto(PerformedAt.parse(performedAt), exercises.toList()),
            ),
        ),
    )

    private fun get() = api.call(event(routeKey = "GET /workouts/{workoutId}", pathParameters = mapOf("workoutId" to ID)))

    private fun timesOf(body: String) =
        ApiJson.decodeFromString(WorkoutDto.serializer(), body).exercises.flatMap { e -> e.sets.map { it.finishedAt } }

    @Test
    fun theSetTimesAreStoredAndReadBack() {
        val times = listOf(at("18:00:00"), at("18:03:20"), at("18:06:50"))

        assertEquals(201, create(squat(*times.toTypedArray())).status)

        assertEquals(times, timesOf(get().body))
        assertEquals(times, workouts.setTimes.getValue(USER_ID to ID).single())
    }

    @Test
    fun aSetWithoutATimeIsReadWithoutOne() {
        create(squat(null, at("18:03:20")))

        assertEquals(listOf(null, at("18:03:20")), timesOf(get().body))
        assertTrue("\"finishedAt\"" !in create(squat(null)).body)
    }

    @Test
    fun oneSetTimeMoreThanTwelveHoursFromTheDateRemovesAllOfThemAndTheSaveSucceeds() {
        val far = Instant.parse("2026-12-05T18:09:00Z")

        val answer = create(squat(at("18:00:00"), far))

        assertEquals(201, answer.status)
        assertEquals(listOf(null, null), timesOf(answer.body))
        assertEquals(listOf(null, null), timesOf(get().body))
    }

    @Test
    fun aSetTimeAfterTheDateByMoreThanTwelveHoursAlsoRemovesAllOfThem() {
        val answer = create(squat(at("18:00:00"), Instant.parse("2026-12-07T06:11:00Z")))

        assertEquals(listOf(null, null), timesOf(answer.body))
    }

    @Test
    fun setTimesExactlyTwelveHoursFromTheDateAreKept() {
        val answer = create(squat(Instant.parse("2026-12-06T06:10:00Z")))

        assertEquals(listOf(Instant.parse("2026-12-06T06:10:00Z")), timesOf(answer.body))
    }

    @Test
    fun anUpdateKeepsTheSentTimesAndAnAddedSetHasNone() {
        create(squat(at("18:00:00"), at("18:03:20")))

        val answer = update(squat(at("18:00:00"), at("18:03:20"), null))

        assertEquals(200, answer.status)
        assertEquals(listOf(at("18:00:00"), at("18:03:20"), null), timesOf(get().body))
    }

    @Test
    fun anUpdateWithADateMovedFurtherBackRemovesTheSetTimes() {
        create(squat(at("18:00:00")))

        val answer = update(squat(at("18:00:00")), performedAt = "2026-12-05T18:10:00Z")

        assertEquals(listOf(null), timesOf(answer.body))
        assertEquals(listOf(null), timesOf(get().body))
    }

    @Test
    fun aSetSentWithoutATimeIsStoredWithoutOne() {
        create(squat(at("18:00:00")))

        update(squat(null))

        assertEquals(listOf(null), timesOf(get().body))
    }

    @Test
    fun aRepeatedSaveWithTheSameIdAndSetTimesIsTheSameWorkout() {
        val first = create(squat(at("18:00:00"), at("18:03:20")))
        val again = create(squat(at("18:00:00"), at("18:03:20")))

        assertEquals(201, again.status)
        assertEquals(1, workouts.items.size)
        val a = ApiJson.decodeFromString(WorkoutDto.serializer(), first.body)
        val b = ApiJson.decodeFromString(WorkoutDto.serializer(), again.body)
        assertEquals(a.exercises, b.exercises)
        assertEquals(a.performedAt, b.performedAt)
        assertEquals(a.createdAt, b.createdAt)
    }

    @Test
    fun thePerformanceItemsCarryNoSetTime() {
        create(squat(at("18:00:00")))

        val items = workouts.performanceItems(USER_ID)
        assertEquals(1, items.size)
        assertEquals(listOf(io.github.tbgardner.fitness.shared.model.WorkoutSet(5, 100.0)), items.single().sets)
    }
}

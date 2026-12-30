package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiHandler
import io.github.tbgardner.fitness.backend.api.EMAIL
import io.github.tbgardner.fitness.backend.api.FakeAccounts
import io.github.tbgardner.fitness.backend.api.InMemoryExerciseStore
import io.github.tbgardner.fitness.backend.api.InMemoryProfileStore
import io.github.tbgardner.fitness.backend.api.InMemoryWorkoutStore
import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.SIGNED_UP_AT
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.backend.api.call
import io.github.tbgardner.fitness.backend.api.event
import io.github.tbgardner.fitness.backend.api.handler
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val OTHER_USER_ID = "00000000-0000-4000-8000-000000000002"
private const val UNKNOWN_ID = "00000000-0000-4000-8000-000000000099"

// PLAN-001/TASK-44: updateWorkout and deleteWorkout (DES-001 AP-2, AP-3, D-6, §9 "Deleted accounts"; SPEC-001/US-10, US-11, US-9.AC-4).
class UpdateAndDeleteWorkoutTest {
    private val profiles = InMemoryProfileStore()
    private val exercises = InMemoryExerciseStore(profiles)
    private val workouts = InMemoryWorkoutStore(profiles)

    private fun api(accounts: FakeAccounts = FakeAccounts()) = handler(profiles, accounts, exercises, workouts = workouts)

    private fun input(vararg logged: Pair<String, List<SetDto>>, performedAt: String = "2026-11-19T18:30:00+02:00") =
        ApiJson.encodeToString(
            WorkoutInputDto.serializer(),
            WorkoutInputDto(PerformedAt.parse(performedAt), logged.map { WorkoutExerciseInputDto(it.first, it.second) }),
        )

    private fun sets(vararg repsAndWeight: Pair<Int, Double>) = repsAndWeight.map { SetDto(it.first, it.second) }

    private fun ApiHandler.create(body: String) = call(event(routeKey = "POST /workouts", body = body))

    private fun ApiHandler.update(id: String, body: String, userId: String = USER_ID) = call(
        event(
            claims = mapOf("token_use" to "access", "sub" to userId, "username" to userId),
            routeKey = "PUT /workouts/{workoutId}",
            body = body,
            pathParameters = mapOf("workoutId" to id),
        ),
    )

    private fun ApiHandler.delete(id: String, userId: String = USER_ID) = call(
        event(
            claims = mapOf("token_use" to "access", "sub" to userId, "username" to userId),
            routeKey = "DELETE /workouts/{workoutId}",
            pathParameters = mapOf("workoutId" to id),
        ),
    )

    private fun workoutOf(body: String) = ApiJson.decodeFromString(WorkoutDto.serializer(), body)

    private fun created(api: ApiHandler, body: String = input("barbell-bench-press" to sets(5 to 100.0))) =
        workoutOf(api.create(body).body).id

    @Test
    fun theWorkoutIsReplacedAndKeepsItsIdAndCreationTime() {
        val api = api()
        val id = created(api, input("back-squat" to sets(5 to 100.0), performedAt = "2026-11-08T10:00:00Z"))

        val answer = api.update(
            id,
            input("back-squat" to sets(5 to 102.5), "leg-press" to sets(10 to 150.0), performedAt = "2026-11-07T10:00:00Z"),
        )

        assertEquals(200, answer.status)
        val workout = workoutOf(answer.body)
        assertEquals(id, workout.id)
        assertEquals(NOW, workout.createdAt)
        assertEquals(PerformedAt.parse("2026-11-07T10:00:00Z"), workout.performedAt)
        assertEquals(listOf("back-squat", "leg-press"), workout.exercises.map { it.exerciseId })
        assertEquals(sets(5 to 102.5), workout.exercises.first().sets)
        assertEquals(listOf(MuscleGroup.LEGS), workouts.items.values.single().mainMuscleGroups)
    }

    @Test
    fun theDerivedViewsFollowAnEditAtOnce() {
        val api = api()
        val id = created(api, input("barbell-bench-press" to sets(8 to 80.0)))

        api.update(id, input("back-squat" to sets(8 to 80.0)))

        assertEquals(listOf(MuscleGroup.LEGS), workouts.items.values.single().mainMuscleGroups)
        assertEquals(listOf("back-squat"), workouts.performanceItems(USER_ID).map { it.exerciseId })
    }

    @Test
    fun aDeletedWorkoutIsGoneFromEveryView() {
        val api = api()
        val id = created(api)

        val answer = api.delete(id)

        assertEquals(204, answer.status)
        assertEquals("", answer.body)
        assertTrue(workouts.items.isEmpty() && workouts.performanceItems(USER_ID).isEmpty())
        assertEquals(404, api.delete(id).status)
    }

    @Test
    fun anotherUsersWorkoutIsNotFoundLikeOneThatDoesNotExistAndIsLeftAlone() {
        val api = api()
        val id = created(api)
        val before = workouts.items.toMap()

        val update = api.update(id, input("back-squat" to sets(5 to 100.0)), userId = OTHER_USER_ID)
        val delete = api.delete(id, userId = OTHER_USER_ID)
        val unknown = api.update(UNKNOWN_ID, input("back-squat" to sets(5 to 100.0)))

        assertEquals(listOf(404, 404, 404), listOf(update.status, delete.status, unknown.status))
        assertEquals(unknown.body, update.body)
        assertEquals(unknown.body, delete.body)
        assertEquals(before, workouts.items)
        assertEquals(404, api.delete("abc").status)
    }

    @Test
    fun aWorkoutDatedInTheFutureIsRejectedAndNotStored() {
        val api = api()
        val id = created(api)
        val before = workouts.items.toMap()

        val answer = api.update(id, input("back-squat" to sets(5 to 100.0), performedAt = "2026-12-08T08:00:00Z"))

        assertEquals(422, answer.status)
        assertEquals(
            """{"code":"FUTURE_DATE","message":"Workouts can't be dated in the future","field":"${'$'}.performedAt"}""",
            answer.body,
        )
        assertEquals(before, workouts.items)
    }

    @Test
    fun anExerciseTheUserCanNotSeeIsRejectedLikeInCreateWorkoutAndNothingIsStored() {
        exercises.items[OTHER_USER_ID] =
            mutableListOf(
                io.github.tbgardner.fitness.shared.model.Exercise(
                    "custom-b",
                    "Their Press",
                    MuscleGroup.CHEST,
                    null,
                    io.github.tbgardner.fitness.shared.model.ExerciseSource.CUSTOM,
                ),
            )
        val api = api()
        val id = created(api)
        val before = workouts.items.toMap()

        for (exerciseId in listOf("custom-b", "no-such-exercise")) {
            val answer = api.update(id, input("back-squat" to sets(5 to 100.0), exerciseId to sets(5 to 100.0)))

            assertEquals(422, answer.status, exerciseId)
            assertEquals(
                """{"code":"VALIDATION_ERROR","message":"Invalid input","field":"${'$'}.exercises[1].exerciseId"}""",
                answer.body,
                exerciseId,
            )
        }
        assertEquals(before, workouts.items)
    }

    @Test
    fun aDisabledOrUnknownUserWithoutAProfileIsNotFoundAndNothingIsStored() {
        val id = created(api())
        val before = workouts.items.toMap()
        profiles.items.clear()
        val disabled = Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)

        for (accounts in listOf(mutableMapOf(USER_ID to disabled), mutableMapOf())) {
            for (exerciseId in listOf("back-squat", "swept-custom-exercise")) {
                val answer = api(FakeAccounts(accounts)).update(id, input(exerciseId to sets(5 to 100.0)))

                assertEquals(404, answer.status)
                assertEquals("""{"code":"NOT_FOUND","message":"Not found"}""", answer.body)
                assertTrue(profiles.items.isEmpty())
                assertEquals(before, workouts.items)
            }
        }
    }

    @Test
    fun anEnabledUserWithoutAProfileGetsOneAndTheUpdateGoesAhead() {
        val id = created(api())
        profiles.items.clear()

        val answer = api().update(id, input("back-squat" to sets(5 to 110.0)))

        assertEquals(200, answer.status)
        assertEquals(setOf(USER_ID), profiles.items.keys)
        assertEquals(listOf("back-squat"), workouts.items.values.single().exercises.map { it.exerciseId })
    }

    @Test
    fun aWorkoutChangedByAnotherRequestInBetweenIsTriedAgain() {
        val api = api()
        val id = created(api)
        val racing =
            object : WorkoutStore by workouts {
                var raced = false

                override fun updateTimed(
                    userId: String,
                    previous: io.github.tbgardner.fitness.shared.model.Workout,
                    updated: io.github.tbgardner.fitness.shared.model.Workout,
                    setTimes: SetTimes,
                ): ChangeResult {
                    if (!raced) {
                        raced = true
                        workouts.items[userId to id] = previous.copy(updatedAt = previous.updatedAt + kotlin.time.Duration.parse("1s"))
                    }
                    return workouts.updateTimed(userId, previous, updated, setTimes)
                }
            }

        val answer = handler(profiles, exercises = exercises, workouts = racing).update(id, input("back-squat" to sets(5 to 100.0)))

        assertEquals(200, answer.status)
        assertEquals(listOf("back-squat"), workouts.items.values.single().exercises.map { it.exerciseId })
    }
}

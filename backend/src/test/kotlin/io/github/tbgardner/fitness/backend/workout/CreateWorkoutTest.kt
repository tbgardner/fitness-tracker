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
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val OTHER_USER_ID = "00000000-0000-4000-8000-000000000002"

// PLAN-001/TASK-36: createWorkout and getWorkout (DES-001 AP-2, AP-3, D-6, D-8, §9 "Deleted accounts"; SPEC-001/US-4, US-2.AC-4).
class CreateWorkoutTest {
    private val profiles = InMemoryProfileStore()
    private val exercises = InMemoryExerciseStore(profiles)
    private val workouts = InMemoryWorkoutStore(profiles)

    private fun api(accounts: FakeAccounts = FakeAccounts()) = handler(profiles, accounts, exercises, workouts = workouts)

    private fun sets(vararg repsAndWeight: Pair<Int, Double>) = repsAndWeight.map { SetDto(it.first, it.second) }

    private fun logged(exerciseId: String, sets: List<SetDto> = sets(5 to 100.0)) = WorkoutExerciseInputDto(exerciseId, sets)

    private fun ApiHandler.create(vararg logged: WorkoutExerciseInputDto, performedAt: String = "2026-11-19T18:30:00+02:00") = call(
        event(
            routeKey = "POST /workouts",
            body = ApiJson.encodeToString(WorkoutInputDto.serializer(), WorkoutInputDto(PerformedAt.parse(performedAt), logged.toList())),
        ),
    )

    private fun ApiHandler.get(id: String, userId: String = USER_ID) = call(
        event(
            claims = mapOf("token_use" to "access", "sub" to userId, "username" to userId),
            routeKey = "GET /workouts/{workoutId}",
            pathParameters = mapOf("workoutId" to id),
        ),
    )

    private fun workoutOf(body: String) = ApiJson.decodeFromString(WorkoutDto.serializer(), body)

    private fun custom(userId: String, id: String, name: String, main: MuscleGroup) {
        exercises.items.getOrPut(userId) { mutableListOf() } += Exercise(id, name, main, null, ExerciseSource.CUSTOM)
    }

    @Test
    fun aDisabledOrUnknownUserWithoutAProfileIsNotFoundAndNothingIsStored() {
        val disabled = Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)

        for (accounts in listOf(mutableMapOf(USER_ID to disabled), mutableMapOf())) {
            // Also with an exercise id that is not known: a deleted account's custom exercises are gone.
            for (exerciseId in listOf("back-squat", "swept-custom-exercise")) {
                val answer = api(FakeAccounts(accounts)).create(logged(exerciseId))

                assertEquals(404, answer.status)
                assertEquals("""{"code":"NOT_FOUND","message":"Not found"}""", answer.body)
                assertTrue(profiles.items.isEmpty() && workouts.items.isEmpty())
            }
        }
    }

    @Test
    fun anEnabledUserWithoutAProfileGetsOneAndTheWorkoutIsCreated() {
        val answer = api().create(logged("back-squat"))

        assertEquals(201, answer.status)
        assertEquals(setOf(USER_ID), profiles.items.keys)
        assertEquals(listOf(USER_ID to workoutOf(answer.body).id), workouts.items.keys.toList())
    }

    @Test
    fun aProfileThatIsDeletedAgainBeforeTheWriteIsNotFound() {
        val deleting =
            object : WorkoutStore {
                var attempts = 0

                override fun find(userId: String, workoutId: String): Workout? = null

                override fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout> = emptyList()

                override fun performanceItems(userId: String): List<PerformanceItem> = emptyList()

                override fun create(userId: String, workout: Workout, setTimes: SetTimes): Boolean {
                    attempts++
                    return false
                }

                override fun update(userId: String, previous: Workout, updated: Workout, setTimes: SetTimes) = ChangeResult.DONE

                override fun delete(userId: String, previous: Workout) = ChangeResult.DONE

                override fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?) = null
            }

        val answer = handler(profiles, workouts = deleting).create(logged("back-squat"))

        assertEquals(404, answer.status)
        assertEquals(2, deleting.attempts)
    }

    @Test
    fun theWorkoutIsReadAsItWasLoggedWithDerivedValuesAndExerciseNames() {
        custom(USER_ID, "custom-1", "Landmine Press", MuscleGroup.SHOULDERS)
        val api = api()

        val created = api.create(
            logged("back-squat", sets(5 to 100.0, 5 to 105.0, 3 to 110.0)),
            logged("custom-1", sets(8 to 62.55)),
            logged("barbell-bench-press"),
            performedAt = "2026-11-19T23:30:00-05:00",
        )
        val answer = api.get(workoutOf(created.body).id)

        assertEquals(200, answer.status)
        assertEquals(created.body, answer.body)
        val workout = workoutOf(answer.body)
        assertEquals(LocalDate(2026, 11, 19), workout.localDate)
        assertEquals(PerformedAt.parse("2026-11-19T23:30:00-05:00"), workout.performedAt)
        assertEquals(NOW, workout.createdAt)
        assertEquals(NOW, workout.updatedAt)
        assertEquals(listOf("back-squat", "custom-1", "barbell-bench-press"), workout.exercises.map { it.exerciseId })
        assertEquals(listOf("Back Squat", "Landmine Press", "Barbell Bench Press"), workout.exercises.map { it.exerciseName })
        assertEquals(listOf(MuscleGroup.LEGS, MuscleGroup.SHOULDERS, MuscleGroup.CHEST), workout.exercises.map { it.mainMuscleGroup })
        assertEquals(sets(5 to 100.0, 5 to 105.0, 3 to 110.0), workout.exercises.first().sets)
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.LEGS, MuscleGroup.SHOULDERS), workouts.items.values.single().mainMuscleGroups)
    }

    @Test
    fun theLargestWorkoutIsStored() {
        val ids = Catalogue.bundled().exercises.take(40).map { it.id }
        val fifty = List(50) { SetDto(100, 1000.0) }

        val answer = api().create(*ids.map { logged(it, fifty) }.toTypedArray())

        assertEquals(201, answer.status)
        assertEquals(ids, workoutOf(answer.body).exercises.map { it.exerciseId })
    }

    @Test
    fun aWorkoutOverTheSizeLimitsIsRejectedWithTheSpecsMessage() {
        val ids = Catalogue.bundled().exercises.take(41).map { it.id }

        val exercisesAnswer = api().create(*ids.map { logged(it) }.toTypedArray())
        val setsAnswer = api().create(logged("back-squat", List(51) { SetDto(5, 100.0) }))

        assertEquals(
            """{"code":"VALIDATION_ERROR","message":"A workout can have at most 40 exercises","field":"$.exercises"}""",
            exercisesAnswer.body,
        )
        assertEquals(
            """{"code":"VALIDATION_ERROR","message":"An exercise can have at most 50 sets","field":"$.exercises[0].sets"}""",
            setsAnswer.body,
        )
        assertTrue(workouts.items.isEmpty())
    }

    @Test
    fun theServerAllowsFiveMinutesOfClockDifference() {
        // The server's clock reads 2026-12-07T08:00:00Z.
        assertEquals(201, api().create(logged("back-squat"), performedAt = "2026-12-07T10:05:00+02:00").status)

        val answer = api().create(logged("back-squat"), performedAt = "2026-12-07T08:05:01Z")

        assertEquals(
            """{"code":"FUTURE_DATE","message":"Workouts can't be dated in the future","field":"$.performedAt"}""",
            answer.body,
        )
        assertEquals(1, workouts.items.size)
    }

    @Test
    fun anotherUsersCustomExerciseGetsTheSameAnswerAsAnIdThatDoesNotExist() {
        custom(OTHER_USER_ID, "custom-b", "Their Press", MuscleGroup.CHEST)

        for (id in listOf("custom-b", "no-such-exercise")) {
            val answer = api().create(logged("back-squat"), logged(id))

            assertEquals(422, answer.status, id)
            assertEquals(
                """{"code":"VALIDATION_ERROR","message":"Invalid input","field":"$.exercises[1].exerciseId"}""",
                answer.body,
                id,
            )
        }
        assertTrue(workouts.items.isEmpty())
    }

    @Test
    fun anotherUsersWorkoutIsNotFoundLikeOneThatDoesNotExist() {
        val api = api()
        val id = workoutOf(api.create(logged("back-squat")).body).id

        val theirs = api.get(id, userId = OTHER_USER_ID)
        val unknown = api.get("00000000-0000-4000-8000-000000000099")

        assertEquals(404, theirs.status)
        assertEquals(404, unknown.status)
        assertEquals(unknown.body, theirs.body)
    }

    @Test
    fun anIdThatIsNoUuidIsNotFoundWithoutReadingTheTable() {
        val reading =
            object : WorkoutStore {
                override fun find(userId: String, workoutId: String): Workout = error("read $workoutId")

                override fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout> = emptyList()

                override fun performanceItems(userId: String): List<PerformanceItem> = emptyList()

                override fun create(userId: String, workout: Workout, setTimes: SetTimes) = true

                override fun update(userId: String, previous: Workout, updated: Workout, setTimes: SetTimes) = ChangeResult.DONE

                override fun delete(userId: String, previous: Workout) = ChangeResult.DONE

                override fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?) = null
            }

        for (id in listOf("", "abc", "x".repeat(2000))) assertEquals(404, handler(workouts = reading).get(id).status)
    }

    // CP-005/BR-2, ARCH-005 D-3: the kind comes from the bundled catalogue, never from the request.
    @Test
    fun weightZeroIsSavedForABodyweightExerciseAndRefusedForACustomExerciseNamedPullUp() {
        custom(USER_ID, "11111111-1111-4111-8111-111111111111", "Pull-Up", MuscleGroup.BACK)

        for (id in listOf("weighted-pull-up", "push-up")) {
            val saved = api().create(logged(id, sets(8 to 0.0)))
            assertEquals(201, saved.status)
            assertTrue(workoutOf(saved.body).exercises.single().bodyweight)
        }
        for (id in listOf("11111111-1111-4111-8111-111111111111", "back-squat")) {
            val refused = api().create(logged(id, sets(8 to 0.0)))
            assertEquals(422, refused.status)
            assertTrue(refused.body.contains("""$.exercises[0].sets[0].weightKg"""))
        }
    }

    // ARCH-005 D-1: the client's id, a repeat replaces, 201 either way.
    private fun ApiHandler.createRaw(json: String) = call(event(routeKey = "POST /workouts", body = json))

    private fun bodyOf(id: String?, reps: Int = 5, drop: String = "") = (
        """{${id?.let {
            """"id":"$it","""
        }.orEmpty()}"performedAt":"2026-11-19T18:30:00+02:00","exercises":[{"exerciseId":"back-squat",""" +
            """"sets":[{"reps":$reps,"weightKg":100.0},{"reps":3,"weightKg":90.0$drop}]}]}"""
        )

    @Test
    fun aSentIdIsUsedAndTheSameIdAgainReplacesTheWorkoutWith201Twice() {
        val id = "5f0c3a52-8f1d-4c43-9f3e-0a1b2c3d4e5f"
        val api = api()

        val first = api.createRaw(bodyOf(id))
        val again = api.createRaw(bodyOf(id, reps = 6, drop = ""","drop":true"""))

        assertEquals(listOf(201, 201), listOf(first.status, again.status))
        assertEquals(id, workoutOf(first.body).id)
        assertEquals(1, workouts.items.size)
        val stored = workoutOf(api.get(id).body).exercises.single().sets
        assertEquals(listOf(SetDto(6, 100.0), SetDto(3, 90.0, drop = true)), stored)
        assertEquals(workoutOf(first.body).createdAt, workoutOf(again.body).createdAt)
    }

    @Test
    fun theSameIdOfAnotherUserIsAnotherWorkout() {
        val id = "5f0c3a52-8f1d-4c43-9f3e-0a1b2c3d4e5f"
        api().createRaw(bodyOf(id))

        val other = handler(
            profiles,
            FakeAccounts(mutableMapOf(OTHER_USER_ID to Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT))),
            exercises,
            workouts = workouts,
        ).call(
            event(
                claims = mapOf("token_use" to "access", "sub" to OTHER_USER_ID, "username" to OTHER_USER_ID),
                routeKey = "POST /workouts",
                body = bodyOf(id),
            ),
        )

        assertEquals(201, other.status)
        assertEquals(2, workouts.items.size)
    }

    @Test
    fun anIdThatIsNoUuidAndADropOnAFirstSetAre422() {
        val noUuid = api().createRaw(bodyOf("not-a-uuid"))
        assertEquals(422, noUuid.status)
        assertTrue(noUuid.body.contains("$.id"))

        val dropFirst = api().createRaw(
            """{"performedAt":"2026-11-19T18:30:00+02:00","exercises":[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":100.0,"drop":true}]}]}""",
        )
        assertEquals(422, dropFirst.status)
        assertTrue(dropFirst.body.contains("$.exercises[0].sets[0].drop"))
        assertTrue(workouts.items.isEmpty())
    }

    @Test
    fun aRepeatedIdReplacesAlsoWhenAnotherRequestChangesTheWorkoutInBetween() {
        val id = "5f0c3a52-8f1d-4c43-9f3e-0a1b2c3d4e5f"
        api().createRaw(bodyOf(id))
        var interfered = false
        val racing = object : WorkoutStore by workouts {
            override fun update(userId: String, previous: Workout, updated: Workout, setTimes: SetTimes): ChangeResult {
                if (!interfered) {
                    interfered = true
                    workouts.items[userId to id] = previous.copy(updatedAt = previous.updatedAt.plus(kotlin.time.Duration.parse("1s")))
                }
                return workouts.update(userId, previous, updated, setTimes)
            }
        }

        val again = handler(profiles, FakeAccounts(), exercises, workouts = racing).createRaw(bodyOf(id, reps = 9))

        assertEquals(201, again.status)
        assertEquals(9, workouts.items.getValue(USER_ID to id).exercises.single().sets.first().reps)
    }

    @Test
    fun aRepeatedCreateForAnAccountBeingDeletedIsStillNotFound() {
        val id = "5f0c3a52-8f1d-4c43-9f3e-0a1b2c3d4e5f"
        val disabled = Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)

        val answer = api(FakeAccounts(mutableMapOf(USER_ID to disabled))).createRaw(bodyOf(id))

        assertEquals(404, answer.status)
        assertTrue(workouts.items.isEmpty())
    }
}

package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.calculation.mainMuscleGroups
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import io.github.tbgardner.fitness.shared.rest.keepSetTimes
import io.github.tbgardner.fitness.shared.validation.SERVER_CLOCK_TOLERANCE
import io.github.tbgardner.fitness.shared.validation.validateWorkout
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.time.Clock

/** For a rejected input for which SPEC-001 gives no message. */
internal const val INVALID_INPUT_MESSAGE = "Invalid input"

/** Reads the request body. `WorkoutInput` allows other properties (DES-001.openapi.yaml), so they are ignored. */
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

/** The `WorkoutInput` of a request body; 422 when it can't be read. */
internal fun workoutInputOf(body: String?): WorkoutInputDto = try {
    RequestJson.decodeFromString(WorkoutInputDto.serializer(), body.orEmpty())
} catch (e: IllegalArgumentException) {
    // Also a SerializationException; a `performedAt` that is no date-time with an offset throws the plain one.
    throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
}

/** The `CreateWorkoutInput` of a request body (ARCH-005 D-1); 422 when it can't be read. */
private fun createWorkoutInputOf(body: String?): CreateWorkoutInputDto = try {
    RequestJson.decodeFromString(CreateWorkoutInputDto.serializer(), body.orEmpty())
} catch (e: IllegalArgumentException) {
    throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
}

/** The set times of [input] (ARCH-006 D-7), in the order of its exercises and sets; apply `keepSetTimes` to it first. */
internal fun setTimesOf(input: WorkoutInputDto): SetTimes = input.exercises.map { e -> e.sets.map { it.finishedAt } }

/** The form of a UUID, in either case. */
private val UUID_FORM = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

/**
 * The exercises of [input] by id. An id that is neither in the catalogue nor the user's own is rejected with 422 on that field.
 * Another user's custom exercise gets exactly the answer of an id that does not exist (PLAN-001/TASK-36 Q-TASK-36-2); createWorkout
 * and updateWorkout answer alike.
 */
internal fun visibleExercisesOf(
    visibleExercises: VisibleExercises,
    ensureProfile: EnsureProfile,
    caller: Caller,
    input: WorkoutInputDto,
): Map<String, Exercise> {
    val ids = input.exercises.map { it.exerciseId }
    val found = visibleExercises.find(caller.userId, ids)
    val unknown = ids.indexOfFirst { it !in found }
    if (unknown >= 0) {
        // A deleted account's custom exercises are gone: it gets 404 like every write of such an account (DES-001 §9).
        ensureProfile(caller)
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "$.exercises[$unknown].exerciseId")
    }
    return found
}

/**
 * `createWorkout` — POST /workouts (DES-001 AP-3): the input is checked with the shared validators (§7), and every exercise must
 * be one the user can see. The workout's `localDate` (D-8) and `mainMuscleGroups` (SPEC-001/BR-5) are derived from it. For a user
 * without a profile item the [EnsureProfile] step runs: it answers 404 for a deleted account, and otherwise creates the profile
 * so that the write goes ahead.
 */
class CreateWorkout(
    private val visibleExercises: VisibleExercises,
    private val workouts: WorkoutStore,
    private val ensureProfile: EnsureProfile,
    private val clock: Clock = Clock.System,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    fun operation() = Operation("createWorkout", "POST /workouts") { request ->
        val sent = createWorkoutInputOf(request.body)
        // An id that is no UUID is 422 on that field (ARCH-005 D-1). Lower case is the form every path accepts.
        val id = sent.id?.let { if (UUID_FORM.matches(it)) it.lowercase() else throw invalidId() } ?: newId()
        create(request.caller, id, keepSetTimes(WorkoutInputDto(sent.performedAt, sent.exercises)))
    }

    private fun invalidId() = ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "$.id")

    private fun create(caller: Caller, id: String, input: WorkoutInputDto) = clock.now().let { now ->
        validateWorkout(input, now, SERVER_CLOCK_TOLERANCE, visibleExercises.bodyweightIdsOf(input)).firstOrNull()?.let {
            throw ApiError(422, it.code, it.message ?: INVALID_INPUT_MESSAGE, it.field)
        }
        val exercises = visibleExercisesOf(visibleExercises, ensureProfile, caller, input)
        val logged = input.exercises.map { exercise ->
            WorkoutExercise(exercise.exerciseId, exercise.sets.map { WorkoutSet(it.reps, it.weightKg, it.drop) })
        }
        val muscleGroups = mainMuscleGroups(logged.map { exercises.getValue(it.exerciseId) })
        val workout = Workout(id, input.performedAt, logged, muscleGroups, createdAt = now, updatedAt = now)
        val stored = store(caller, workout, setTimesOf(input))
        workoutResponse(201, stored.workout, exercises, stored.setTimes)
    }

    /** Creates [workout]; if the caller has one with its id, replaces that one through the path of updateWorkout (ARCH-005 D-1). */
    private fun store(caller: Caller, workout: Workout, setTimes: SetTimes): TimedWorkout {
        var result = workouts.createOnceTimed(caller.userId, workout, setTimes)
        if (result == WorkoutCreateResult.NO_PROFILE) {
            ensureProfile(caller)
            result = workouts.createOnceTimed(caller.userId, workout, setTimes)
        }
        return when (result) {
            WorkoutCreateResult.DONE -> TimedWorkout(workout, setTimes)
            // The profile is gone again: account deletion removed it in the meantime.
            WorkoutCreateResult.NO_PROFILE -> throw ApiError.notFound()
            WorkoutCreateResult.EXISTS -> replaceWorkout(workouts, ensureProfile, caller, workout.id) { previous ->
                TimedWorkout(
                    previous.copy(
                        performedAt = workout.performedAt,
                        exercises = workout.exercises,
                        mainMuscleGroups = workout.mainMuscleGroups,
                        updatedAt = workout.updatedAt,
                    ),
                    setTimes,
                )
            }
        }
    }
}

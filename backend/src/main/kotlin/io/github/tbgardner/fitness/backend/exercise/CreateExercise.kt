package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.validation.ViolationType
import io.github.tbgardner.fitness.shared.validation.exerciseNameToSave
import io.github.tbgardner.fitness.shared.validation.normaliseExerciseName
import io.github.tbgardner.fitness.shared.validation.validateNewExercise
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.UUID

/** `ExerciseInput.name` of DES-001.openapi.yaml: at most this many characters (code points) after trimming. */
private const val MAX_NAME_LENGTH = 60

/** For a rejected input for which SPEC-001 gives no message. */
private const val INVALID_INPUT_MESSAGE = "Invalid input"

/** Reads the request body. `ExerciseInput` allows other properties (DES-001.openapi.yaml), so they are ignored. */
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

/**
 * `createExercise` — POST /exercises (DES-001 AP-7): the name is trimmed and checked against the catalogue's name keys; the
 * transaction of [ExerciseStore.create] checks it against the user's own. For a user without a profile item the [EnsureProfile]
 * step runs: it answers 404 for a deleted account, and otherwise creates the profile so that the write goes ahead.
 */
class CreateExercise(
    private val catalogue: Catalogue,
    private val exercises: ExerciseStore,
    private val ensureProfile: EnsureProfile,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    fun operation() = Operation("createExercise", "POST /exercises") { request ->
        val created = create(request.caller, inputOf(request.body))
        jsonResponse(201, ExerciseDto.serializer(), created.toDto())
    }

    private fun create(caller: Caller, input: ExerciseInputDto): Exercise {
        validate(input)
        val name = exerciseNameToSave(input.name)
        val exercise = Exercise(newId(), name, input.mainMuscleGroup, input.secondaryMuscleGroup, ExerciseSource.CUSTOM)
        val nameKey = normaliseExerciseName(name)
        var result = exercises.create(caller.userId, exercise, nameKey)
        if (result == CreateResult.NO_PROFILE) {
            ensureProfile(caller)
            result = exercises.create(caller.userId, exercise, nameKey)
        }
        return when (result) {
            CreateResult.CREATED -> exercise
            CreateResult.NAME_TAKEN -> throw duplicateName()
            // Account deletion removed the profile again in the meantime.
            CreateResult.NO_PROFILE -> throw ApiError.notFound()
        }
    }

    private fun inputOf(body: String?): ExerciseInputDto = try {
        RequestJson.decodeFromString(ExerciseInputDto.serializer(), body.orEmpty())
    } catch (e: SerializationException) {
        throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
    }

    private fun validate(input: ExerciseInputDto) {
        val name = exerciseNameToSave(input.name)
        if (name.codePointCount(0, name.length) > MAX_NAME_LENGTH) {
            throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "$.name")
        }
        val violation = validateNewExercise(input, catalogue.names).firstOrNull() ?: return
        if (violation.type == ViolationType.DUPLICATE_NAME) throw duplicateName()
        throw ApiError(422, violation.code, violation.message ?: INVALID_INPUT_MESSAGE, violation.field)
    }

    private fun duplicateName() = ApiError(409, ViolationType.DUPLICATE_NAME.code, checkNotNull(ViolationType.DUPLICATE_NAME.message))
}

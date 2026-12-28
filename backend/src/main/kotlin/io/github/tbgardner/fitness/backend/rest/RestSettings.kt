package io.github.tbgardner.fitness.backend.rest

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.workout.VisibleExercises
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.DEFAULT_REST_SECONDS
import io.github.tbgardner.fitness.shared.rest.MAX_REST_SECONDS
import io.github.tbgardner.fitness.shared.rest.MIN_REST_SECONDS
import io.github.tbgardner.fitness.shared.rest.REST_STEP_SECONDS
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Instant

/** For a rejected input for which ARCH-006 gives no message. */
private const val INVALID_INPUT_MESSAGE = "Invalid input"

/** The request bodies allow other properties (ARCH-006.openapi.yaml), so they are ignored. */
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

private fun <T> inputOf(serializer: KSerializer<T>, body: String?): T = try {
    RequestJson.decodeFromString(serializer, body.orEmpty())
} catch (e: SerializationException) {
    throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
} catch (e: IllegalArgumentException) {
    throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
}

/**
 * The settings as kept, joined with the catalogue (ARCH-006 AP-1, D-6): the answer of the three operations. Custom exercises have
 * the predefined 60 seconds.
 */
class RestSettingsReader(private val catalogue: Catalogue, private val store: RestStore) {
    fun settingsOf(userId: String): RestSettingsDto {
        val kept = store.read(userId)
        return RestSettingsDto(kept.timerOn, catalogue.restSeconds, DEFAULT_REST_SECONDS, kept.own)
    }
}

/** `getRestSettings` — GET /rest-settings (ARCH-006 AP-1). The user is the token's. */
class GetRestSettings(private val settings: RestSettingsReader) {
    fun operation() = Operation("getRestSettings", "GET /rest-settings") { request ->
        ok(settings.settingsOf(request.caller.userId))
    }
}

/**
 * `setRestTimer` — PUT /rest-settings/timer (ARCH-006 AP-2, D-5): kept unless a newer change is kept; the answer is the settings as
 * kept either way. A [changedAt][RestTimerInputDto.changedAt] in the future counts as now. A deleted account answers 404.
 */
class SetRestTimer(
    private val settings: RestSettingsReader,
    private val store: RestStore,
    private val ensureProfile: EnsureProfile,
    private val clock: Clock = Clock.System,
) {
    fun operation() = Operation("setRestTimer", "PUT /rest-settings/timer") { request ->
        val input = inputOf(RestTimerInputDto.serializer(), request.body)
        val changedAt = notLaterThan(input.changedAt, clock)
        keep(request.caller, ensureProfile) { store.keepTimer(request.caller.userId, input.on, changedAt) }
        ok(settings.settingsOf(request.caller.userId))
    }
}

/**
 * `setRestTime` — PUT /rest-settings/exercises/{exerciseId} (ARCH-006 AP-2, AP-3, D-5): for an exercise of the catalogue or one of
 * the caller's custom ones, else 404 (also for another user's, ARCH-006 §9). `seconds` is a multiple of 15 from 15 to 600
 * (CP-006/BR-3), else 422 on `$.seconds`.
 */
class SetRestTime(
    private val settings: RestSettingsReader,
    private val store: RestStore,
    private val visibleExercises: VisibleExercises,
    private val ensureProfile: EnsureProfile,
    private val clock: Clock = Clock.System,
) {
    fun operation() = Operation("setRestTime", "PUT /rest-settings/exercises/{exerciseId}") { request ->
        val caller = request.caller
        val input = inputOf(RestTimeInputDto.serializer(), request.body)
        if (input.seconds !in MIN_REST_SECONDS..MAX_REST_SECONDS || input.seconds % REST_STEP_SECONDS != 0) {
            throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "$.seconds")
        }
        val exerciseId = request.pathParameters["exerciseId"].orEmpty()
        if (exerciseId.isEmpty() || visibleExercises.find(caller.userId, listOf(exerciseId)).isEmpty()) throw ApiError.notFound()
        val changedAt = notLaterThan(input.changedAt, clock)
        keep(caller, ensureProfile) { store.keepTime(caller.userId, exerciseId, input.seconds, changedAt) }
        ok(settings.settingsOf(caller.userId))
    }
}

/** A moment in the future counts as the server's now (ARCH-006 D-5). */
private fun notLaterThan(moment: Instant, clock: Clock): Instant = minOf(moment, clock.now())

/** Runs [write]. For a user without a profile item [ensureProfile] runs: 404 for a deleted account, else the write is tried once more. */
private fun keep(caller: Caller, ensureProfile: EnsureProfile, write: () -> KeepResult) {
    if (write() == KeepResult.NO_PROFILE) {
        ensureProfile(caller)
        // Account deletion removed the profile again in the meantime.
        if (write() == KeepResult.NO_PROFILE) throw ApiError.notFound()
    }
}

private fun ok(settings: RestSettingsDto): ApiResponse = jsonResponse(200, RestSettingsDto.serializer(), settings)

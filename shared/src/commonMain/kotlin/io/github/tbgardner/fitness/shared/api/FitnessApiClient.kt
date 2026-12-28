package io.github.tbgardner.fitness.shared.api

import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.datetime.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/**
 * Supplies the Cognito access token sent with every API request (DES-001 COMP-1, OpenAPI security scheme `cognitoJwt`).
 * Called before each request, so a refreshed token is picked up at once. Returns null when nobody is signed in;
 * the request is then sent without a token and the API answers 401 `UNAUTHORIZED`.
 */
fun interface AccessTokenProvider {
    suspend fun accessToken(): String?
}

/** A non-2xx answer of the API. [error] is the `Error` body, or null if the body was not one. */
class ApiException(val status: Int, val error: ErrorDto?) : Exception("API answered $status" + (error?.let { ": ${it.code}" } ?: ""))

/**
 * Ktor client for DES-001.openapi.yaml. One function per operation; each sends the Cognito access token as
 * `Authorization: Bearer <token>`, returns the 2xx body and throws [ApiException] for any other status.
 *
 * @param baseUrl the API address, e.g. `https://api.fiare.app`.
 * @param engine the HTTP engine; by default the engine of the platform (Java, Android, Darwin or JS).
 */
class FitnessApiClient(baseUrl: String, private val tokenProvider: AccessTokenProvider, engine: HttpClientEngine? = null) : AutoCloseable {
    private val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    private val http: HttpClient = if (engine == null) HttpClient { configure() } else HttpClient(engine) { configure() }

    private fun HttpClientConfig<*>.configure() {
        expectSuccess = false
        install(ContentNegotiation) { json(ApiClientJson) }
        install(CognitoBearerToken) { tokenProvider = this@FitnessApiClient.tokenProvider }
        // Paths below are relative, so a base path in [baseUrl] is kept.
        defaultRequest { url(base) }
    }

    /** `getProfile` — GET /profile. */
    suspend fun getProfile(): ProfileDto = http.get("profile").bodyOrThrow()

    /**
     * `acceptPrivacyNotice` — PUT /profile/privacy-notice. Before it, an account that has not accepted the notice gets 403
     * `PRIVACY_NOTICE_REQUIRED` from every other operation (ARCH-004 D-4).
     */
    suspend fun acceptPrivacyNotice(request: AcceptPrivacyNoticeRequestDto): ProfileDto =
        http.put("profile/privacy-notice") { jsonBody(request) }.bodyOrThrow()

    /** `requestAccountDeletion` — POST /profile/deletion (202). */
    suspend fun requestAccountDeletion(request: AccountDeletionRequestDto): AccountDeletionAcceptedDto =
        http.post("profile/deletion") { jsonBody(request) }.bodyOrThrow()

    /** `listExercises` — GET /exercises. */
    suspend fun listExercises(): List<ExerciseDto> = http.get("exercises").bodyOrThrow()

    /** `createExercise` — POST /exercises (201). */
    suspend fun createExercise(input: ExerciseInputDto): ExerciseDto = http.post("exercises") { jsonBody(input) }.bodyOrThrow()

    /** `getPreviousPerformance` — GET /exercises/{exerciseId}/previous-performance?before&excludeWorkoutId. */
    suspend fun getPreviousPerformance(
        exerciseId: String,
        before: PerformedAt,
        excludeWorkoutId: String? = null,
    ): PreviousPerformanceResultDto {
        val response =
            http.get("exercises/${exerciseId.encodeURLParameter()}/previous-performance") {
                parameter("before", before.toString())
                if (excludeWorkoutId != null) parameter("excludeWorkoutId", excludeWorkoutId)
            }
        return response.bodyOrThrow()
    }

    /** `listWorkouts` — GET /workouts?from&to (both inclusive local dates). */
    suspend fun listWorkouts(from: LocalDate, to: LocalDate): List<WorkoutSummaryDto> {
        val response =
            http.get("workouts") {
                parameter("from", from.toString())
                parameter("to", to.toString())
            }
        return response.bodyOrThrow()
    }

    /** `createWorkout` — POST /workouts (201). */
    suspend fun createWorkout(input: WorkoutInputDto): WorkoutDto = http.post("workouts") { jsonBody(input) }.bodyOrThrow()

    /**
     * `createWorkout` with the workout's own `id` (ARCH-005 D-1): sent again with every try of the same save, so a repeat never
     * makes a second workout (CP-005/BR-6).
     */
    suspend fun createWorkout(input: CreateWorkoutInputDto): WorkoutDto = http.post("workouts") { jsonBody(input) }.bodyOrThrow()

    /** `getWorkout` — GET /workouts/{workoutId}. */
    suspend fun getWorkout(workoutId: String): WorkoutDto = http.get(workoutPath(workoutId)).bodyOrThrow()

    /** `updateWorkout` — PUT /workouts/{workoutId}. */
    suspend fun updateWorkout(workoutId: String, input: WorkoutInputDto): WorkoutDto {
        val response = http.put(workoutPath(workoutId)) { jsonBody(input) }
        return response.bodyOrThrow()
    }

    /** `deleteWorkout` — DELETE /workouts/{workoutId} (204). */
    suspend fun deleteWorkout(workoutId: String) {
        http.delete(workoutPath(workoutId)).successOrThrow()
    }

    /** `getRestSettings` — GET /rest-settings (ARCH-006 §6). */
    suspend fun getRestSettings(): RestSettingsDto = http.get("rest-settings").bodyOrThrow()

    /** `setRestTimer` — PUT /rest-settings/timer; answers the settings as kept (ARCH-006 D-5). */
    suspend fun setRestTimer(input: RestTimerInputDto): RestSettingsDto = http.put("rest-settings/timer") { jsonBody(input) }.bodyOrThrow()

    /** `setRestTime` — PUT /rest-settings/exercises/{exerciseId}; answers the settings as kept (ARCH-006 D-5). */
    suspend fun setRestTime(exerciseId: String, input: RestTimeInputDto): RestSettingsDto =
        http.put("rest-settings/exercises/${exerciseId.encodeURLParameter()}") { jsonBody(input) }.bodyOrThrow()

    /** `listPersonalRecords` — GET /personal-records. */
    suspend fun listPersonalRecords(): List<PersonalRecordDto> = http.get("personal-records").bodyOrThrow()

    override fun close() = http.close()

    private fun workoutPath(workoutId: String) = "workouts/${workoutId.encodeURLParameter()}"

    // Reified, so the body is serialised with the serializer of its declared type.
    private inline fun <reified T> HttpRequestBuilder.jsonBody(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }
}

/** Adds `Authorization: Bearer <access token>` to every request (security scheme `cognitoJwt`). */
internal class CognitoBearerTokenConfig {
    var tokenProvider: AccessTokenProvider = AccessTokenProvider { null }
}

internal val CognitoBearerToken =
    createClientPlugin("CognitoBearerToken", ::CognitoBearerTokenConfig) {
        val provider = pluginConfig.tokenProvider
        onRequest { request, _ ->
            val token = provider.accessToken()
            if (token != null) request.headers[HttpHeaders.Authorization] = "Bearer $token"
        }
    }

private suspend inline fun <reified T> HttpResponse.bodyOrThrow(): T {
    successOrThrow()
    return body()
}

private suspend fun HttpResponse.successOrThrow() {
    if (status.isSuccess()) return
    val error =
        try {
            body<ErrorDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    throw ApiException(status.value, error)
}

@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.api

import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.InstantIso8601Serializer
import io.github.tbgardner.fitness.shared.model.LocalDateIso8601Serializer
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// kotlinx.serialization models of DES-001.openapi.yaml#/components/schemas, one class per schema.
// Class name = schema name + "Dto" (the schemas `Set` and `Error` would otherwise hide Kotlin's own types).
// `MuscleGroup` is shared with the domain model: io.github.tbgardner.fitness.shared.model.MuscleGroup.
// Optional properties default to null and are left out of the JSON when null; required nullable ones are always written.
// The contract tests (jvmTest, ContractTest) check every schema against the OpenAPI document (SPEC-001/NFR-9).

/**
 * The strict JSON configuration of the API: kotlinx.serialization defaults. Unknown properties are rejected
 * and properties holding their default value (optional nulls) are not written. The contract tests use it, and the backend's
 * request readers are built on it (they add their own tolerance of unknown properties, DES-001) (ARCH-006 D-8).
 */
val ApiJson: Json = Json

/**
 * The configuration of the API client (ARCH-006 D-8): as [ApiJson], but properties it does not know are skipped, so a later
 * optional property does not break an installed app.
 */
val ApiClientJson: Json = Json(from = ApiJson) { ignoreUnknownKeys = true }

/** Schema `Profile`. */
@Serializable
data class ProfileDto(
    val userId: String,
    val email: String,
    val privacyNoticeVersion: String,
    @Serializable(with = InstantIso8601Serializer::class)
    val privacyAcceptedAt: Instant,
)

/** Schema `AccountDeletionRequest` (ARCH-004 D-5). [confirmation] must be the word DELETE in any capitalisation (CP-004/BR-6). */
@Serializable
data class AccountDeletionRequestDto(val confirmation: String)

/**
 * Schema `AccountDeletionAccepted` (ARCH-004 D-5). [appleAccessRemoved] is false only for an Apple account whose access Apple did
 * not end, so the app tells the user to remove Fiare in their Apple account settings (CP-004/US-6.AC-5).
 */
@Serializable
data class AccountDeletionAcceptedDto(val appleAccessRemoved: Boolean)

/** Schema `AcceptPrivacyNoticeRequest` (ARCH-004 D-4). [privacyNoticeVersion] is the version the user was shown. */
@Serializable
data class AcceptPrivacyNoticeRequestDto(val privacyNoticeVersion: String)

/** Schema `Exercise`. */
@Serializable
data class ExerciseDto(
    val id: String,
    val name: String,
    val mainMuscleGroup: MuscleGroup,
    val secondaryMuscleGroup: MuscleGroup? = null,
    val source: ExerciseSource,
    /** ARCH-005 D-3. Left out of the JSON when false. */
    val bodyweight: Boolean = false,
)

/** Schema `ExerciseInput`. */
@Serializable
data class ExerciseInputDto(val name: String, val mainMuscleGroup: MuscleGroup, val secondaryMuscleGroup: MuscleGroup? = null)

/**
 * Schema `Set`. The position in its list is the set number (SPEC-001/BR-4). [drop] (ARCH-005 D-2) is left out of the JSON when false.
 * [finishedAt] (ARCH-006 D-7) is the set time. It is written as the Instant holds it: whoever records it truncates it to whole
 * seconds (UTC, as in `Z`); left out of the JSON, not written as null, when there is none.
 */
@Serializable
data class SetDto(
    val reps: Int,
    val weightKg: Double,
    val drop: Boolean = false,
    @Serializable(with = InstantIso8601Serializer::class)
    val finishedAt: Instant? = null,
)

/** Schema `WorkoutExerciseInput`. */
@Serializable
data class WorkoutExerciseInputDto(val exerciseId: String, val sets: List<SetDto>)

/** Schema `WorkoutInput`. */
@Serializable
data class WorkoutInputDto(val performedAt: PerformedAt, val exercises: List<WorkoutExerciseInputDto>)

/**
 * Schema `CreateWorkoutInput` (ARCH-005 D-1): `WorkoutInput` plus the workout's [id], made by the client once per workout and sent
 * again with every retry (CP-005/BR-6). Without it the server makes one.
 */
@Serializable
data class CreateWorkoutInputDto(val performedAt: PerformedAt, val exercises: List<WorkoutExerciseInputDto>, val id: String? = null)

/** Schema `WorkoutExercise`: `WorkoutExerciseInput` plus the exercise's name, main muscle group and [bodyweight] (left out when false). */
@Serializable
data class WorkoutExerciseDto(
    val exerciseId: String,
    val sets: List<SetDto>,
    val exerciseName: String,
    val mainMuscleGroup: MuscleGroup,
    val bodyweight: Boolean = false,
)

/** Schema `Workout`. */
@Serializable
data class WorkoutDto(
    val id: String,
    val performedAt: PerformedAt,
    @Serializable(with = LocalDateIso8601Serializer::class)
    val localDate: LocalDate,
    val exercises: List<WorkoutExerciseDto>,
    @Serializable(with = InstantIso8601Serializer::class)
    val createdAt: Instant,
    @Serializable(with = InstantIso8601Serializer::class)
    val updatedAt: Instant,
)

/** Schema `WorkoutSummary`. */
@Serializable
data class WorkoutSummaryDto(
    val id: String,
    val performedAt: PerformedAt,
    @Serializable(with = LocalDateIso8601Serializer::class)
    val localDate: LocalDate,
    val mainMuscleGroups: List<MuscleGroup>,
    val exerciseNames: List<String>,
)

/** Schema `PreviousPerformanceResult`. [previous] is null when there is none (SPEC-001/US-5.AC-3). */
@Serializable
data class PreviousPerformanceResultDto(val previous: PreviousPerformanceDto?)

/** Schema `PreviousPerformance`. */
@Serializable
data class PreviousPerformanceDto(val workoutId: String, val performedAt: PerformedAt, val sets: List<SetDto>)

/** Schema `PersonalRecord`. [setScore] = weightKg × reps (SPEC-001/BR-1). */
@Serializable
data class PersonalRecordDto(
    val exerciseId: String,
    val exerciseName: String,
    val mainMuscleGroup: MuscleGroup,
    val reps: Int,
    val weightKg: Double,
    val setScore: Double,
    val workoutId: String,
    val performedAt: PerformedAt,
    val setNumber: Int,
)

/**
 * Schema `RestSettings` (ARCH-006 §6). [predefined] and [own] are rest times in seconds by exercise id; [predefinedCustom] is the
 * predefined rest time of a custom exercise.
 */
@Serializable
data class RestSettingsDto(val timerOn: Boolean, val predefined: Map<String, Int>, val predefinedCustom: Int, val own: Map<String, Int>)

/** Schema `RestTimerInput` (ARCH-006 §6): [on] is whether the timer is on; [changedAt] when the user changed it on their device. */
@Serializable
data class RestTimerInputDto(
    val on: Boolean,
    @Serializable(with = InstantIso8601Serializer::class)
    val changedAt: Instant,
)

/** Schema `RestTimeInput` (ARCH-006 §6): [seconds] (15 to 600, in steps of 15) and [changedAt] as in [RestTimerInputDto]. */
@Serializable
data class RestTimeInputDto(
    val seconds: Int,
    @Serializable(with = InstantIso8601Serializer::class)
    val changedAt: Instant,
)

/** Schema `Error`. [field] is the JSON path of the offending field, for [ErrorCode.VALIDATION_ERROR]. */
@Serializable
data class ErrorDto(val code: ErrorCode, val message: String, val field: String? = null)

/** Schema `Error.code`. */
@Serializable
enum class ErrorCode {
    @SerialName("UNAUTHORIZED")
    UNAUTHORIZED,

    @SerialName("NOT_FOUND")
    NOT_FOUND,

    @SerialName("VALIDATION_ERROR")
    VALIDATION_ERROR,

    @SerialName("FUTURE_DATE")
    FUTURE_DATE,

    @SerialName("DUPLICATE_EXERCISE")
    DUPLICATE_EXERCISE,

    @SerialName("DUPLICATE_NAME")
    DUPLICATE_NAME,

    @SerialName("CONFIRMATION_MISMATCH")
    CONFIRMATION_MISMATCH,

    @SerialName("PRIVACY_NOTICE_REQUIRED")
    PRIVACY_NOTICE_REQUIRED,
}

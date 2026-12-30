@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.api

import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate
import kotlinx.serialization.KSerializer
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** One value of an API model with its serializer. */
class Sample<T>(val value: T, val serializer: KSerializer<T>) {
    fun encode(): String = ApiJson.encodeToString(serializer, value)

    fun decode(json: String): T = ApiJson.decodeFromString(serializer, json)

    override fun toString(): String = encode()
}

/**
 * Sample values for every schema in the merged contract (contracts/openapi.yaml with ARCH-004.openapi.yaml over it), keyed by schema name.
 * Each schema has a sample with every optional property set and, where there are any, one with them left out or null.
 * No real personal data: example.com addresses and made-up ids only.
 */
object ApiSamples {
    const val WORKOUT_ID = "3f1c2d4e-5a6b-4c7d-8e9f-0a1b2c3d4e5f"
    const val OTHER_WORKOUT_ID = "7b8c9d0e-1f2a-4b3c-9d4e-5f6a7b8c9d0e"
    const val CUSTOM_EXERCISE_ID = "0d9e8f7a-6b5c-4d3e-8f2a-1b0c9d8e7f6a"

    val performedAt = PerformedAt.parse("2026-11-19T18:30:00+02:00")
    val earlierPerformedAt = PerformedAt.parse("2026-11-12T07:05:30-05:00")
    val createdAt = Instant.parse("2026-11-19T16:45:00Z")
    val updatedAt = Instant.parse("2026-11-20T09:15:30.250Z")

    val sets = listOf(SetDto(reps = 8, weightKg = 82.5), SetDto(reps = 6, weightKg = 85.25))

    /** Sets with a drop (the second) and, for a bodyweight exercise, added weight 0 (ARCH-005 D-2, D-3). */
    val setsWithDrop = listOf(SetDto(reps = 8, weightKg = 0.0), SetDto(reps = 6, weightKg = 0.0, drop = true))

    /** Sets with a set time (ARCH-006 D-7): in UTC and whole seconds. */
    val setsWithTimes =
        listOf(
            SetDto(reps = 8, weightKg = 82.5, finishedAt = Instant.parse("2026-11-19T16:33:20Z")),
            SetDto(reps = 6, weightKg = 85.25, drop = true, finishedAt = Instant.parse("2026-11-19T16:36:05Z")),
        )

    val restSettings =
        RestSettingsDto(
            timerOn = true,
            predefined = mapOf("barbell-bench-press" to 180, "barbell-squat" to 240),
            predefinedCustom = 90,
            own = mapOf("barbell-bench-press" to 150, CUSTOM_EXERCISE_ID to 60),
        )

    val workoutInput =
        WorkoutInputDto(
            performedAt = performedAt,
            exercises = listOf(
                WorkoutExerciseInputDto(exerciseId = "barbell-bench-press", sets = sets),
                WorkoutExerciseInputDto(exerciseId = CUSTOM_EXERCISE_ID, sets = listOf(SetDto(reps = 12, weightKg = 20.5))),
            ),
        )

    val createWorkoutInput =
        CreateWorkoutInputDto(
            performedAt = performedAt,
            exercises = workoutInput.exercises,
            id = WORKOUT_ID,
        )

    val workout =
        WorkoutDto(
            id = WORKOUT_ID,
            performedAt = performedAt,
            localDate = LocalDate.parse("2026-11-19"),
            exercises = listOf(
                WorkoutExerciseDto(
                    exerciseId = "barbell-bench-press",
                    sets = sets,
                    exerciseName = "Barbell bench press",
                    mainMuscleGroup = MuscleGroup.CHEST,
                ),
            ),
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    val bodyweightExercise =
        WorkoutExerciseDto(
            exerciseId = "weighted-pull-up",
            sets = setsWithDrop,
            exerciseName = "Pull-Up",
            mainMuscleGroup = MuscleGroup.BACK,
            bodyweight = true,
        )

    val error =
        ErrorDto(
            code = ErrorCode.VALIDATION_ERROR,
            message = "Reps must be between 1 and 100",
            field = "$.exercises[0].sets[1].reps",
        )

    val bySchema: Map<String, List<Sample<*>>> =
        mapOf(
            "MuscleGroup" to MuscleGroup.entries.map { Sample(it, MuscleGroup.serializer()) },
            "Profile" to
                listOf(
                    Sample(
                        ProfileDto(
                            userId = "a1b2c3d4-0000-4000-8000-000000000001",
                            email = "test.user@example.com",
                            privacyNoticeVersion = "2026-11-01",
                            privacyAcceptedAt = createdAt,
                        ),
                        ProfileDto.serializer(),
                    ),
                ),
            "AccountDeletionRequest" to
                listOf(
                    Sample(AccountDeletionRequestDto(confirmation = "DELETE"), AccountDeletionRequestDto.serializer()),
                    Sample(AccountDeletionRequestDto(confirmation = "delete"), AccountDeletionRequestDto.serializer()),
                ),
            "AccountDeletionAccepted" to
                listOf(
                    Sample(AccountDeletionAcceptedDto(appleAccessRemoved = true), AccountDeletionAcceptedDto.serializer()),
                    Sample(AccountDeletionAcceptedDto(appleAccessRemoved = false), AccountDeletionAcceptedDto.serializer()),
                ),
            "AcceptPrivacyNoticeRequest" to
                listOf(
                    Sample(
                        AcceptPrivacyNoticeRequestDto(privacyNoticeVersion = "2026-11-01"),
                        AcceptPrivacyNoticeRequestDto.serializer(),
                    ),
                ),
            "Exercise" to
                listOf(
                    Sample(
                        ExerciseDto(
                            id = "barbell-bench-press",
                            name = "Barbell bench press",
                            mainMuscleGroup = MuscleGroup.CHEST,
                            secondaryMuscleGroup = MuscleGroup.ARMS,
                            source = ExerciseSource.CATALOGUE,
                        ),
                        ExerciseDto.serializer(),
                    ),
                    Sample(
                        ExerciseDto(
                            id = "weighted-pull-up",
                            name = "Pull-Up",
                            mainMuscleGroup = MuscleGroup.BACK,
                            source = ExerciseSource.CATALOGUE,
                            bodyweight = true,
                        ),
                        ExerciseDto.serializer(),
                    ),
                    Sample(
                        ExerciseDto(
                            id = CUSTOM_EXERCISE_ID,
                            name = "Band pull-apart",
                            mainMuscleGroup = MuscleGroup.SHOULDERS,
                            source = ExerciseSource.CUSTOM,
                        ),
                        ExerciseDto.serializer(),
                    ),
                ),
            "ExerciseInput" to
                listOf(
                    Sample(
                        ExerciseInputDto(
                            name = "Band pull-apart",
                            mainMuscleGroup = MuscleGroup.SHOULDERS,
                            secondaryMuscleGroup = MuscleGroup.BACK,
                        ),
                        ExerciseInputDto.serializer(),
                    ),
                    Sample(ExerciseInputDto(name = "Hanging leg raise", mainMuscleGroup = MuscleGroup.CORE), ExerciseInputDto.serializer()),
                ),
            "RestSettings" to
                listOf(
                    Sample(restSettings, RestSettingsDto.serializer()),
                    Sample(RestSettingsDto(false, restSettings.predefined, 90, emptyMap()), RestSettingsDto.serializer()),
                ),
            "RestTimerInput" to listOf(Sample(RestTimerInputDto(on = true, changedAt = createdAt), RestTimerInputDto.serializer())),
            "RestTimeInput" to
                listOf(
                    Sample(
                        RestTimeInputDto(seconds = 150, changedAt = Instant.parse("2026-11-19T16:45:00Z")),
                        RestTimeInputDto.serializer(),
                    ),
                ),
            "Set" to (sets + setsWithDrop + setsWithTimes).map { Sample(it, SetDto.serializer()) },
            "WorkoutExerciseInput" to workoutInput.exercises.map { Sample(it, WorkoutExerciseInputDto.serializer()) },
            "WorkoutInput" to listOf(Sample(workoutInput, WorkoutInputDto.serializer())),
            "CreateWorkoutInput" to
                listOf(
                    Sample(createWorkoutInput, CreateWorkoutInputDto.serializer()),
                    Sample(createWorkoutInput.copy(id = null), CreateWorkoutInputDto.serializer()),
                ),
            "WorkoutExercise" to (workout.exercises + bodyweightExercise).map { Sample(it, WorkoutExerciseDto.serializer()) },
            "Workout" to
                listOf(
                    Sample(workout, WorkoutDto.serializer()),
                    Sample(workout.copy(exercises = workout.exercises + bodyweightExercise), WorkoutDto.serializer()),
                ),
            "WorkoutSummary" to
                listOf(
                    Sample(
                        WorkoutSummaryDto(
                            id = WORKOUT_ID,
                            performedAt = performedAt,
                            localDate = LocalDate.parse("2026-11-19"),
                            mainMuscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
                            exerciseNames = listOf("Barbell bench press", "Band pull-apart"),
                        ),
                        WorkoutSummaryDto.serializer(),
                    ),
                ),
            "PreviousPerformanceResult" to
                listOf(
                    Sample(
                        PreviousPerformanceResultDto(
                            previous = PreviousPerformanceDto(workoutId = OTHER_WORKOUT_ID, performedAt = earlierPerformedAt, sets = sets),
                        ),
                        PreviousPerformanceResultDto.serializer(),
                    ),
                    Sample(PreviousPerformanceResultDto(previous = null), PreviousPerformanceResultDto.serializer()),
                ),
            "PreviousPerformance" to
                listOf(
                    Sample(
                        PreviousPerformanceDto(workoutId = OTHER_WORKOUT_ID, performedAt = earlierPerformedAt, sets = sets),
                        PreviousPerformanceDto.serializer(),
                    ),
                ),
            "PersonalRecord" to
                listOf(
                    Sample(
                        PersonalRecordDto(
                            exerciseId = "barbell-bench-press",
                            exerciseName = "Barbell bench press",
                            mainMuscleGroup = MuscleGroup.CHEST,
                            reps = 6,
                            weightKg = 85.25,
                            setScore = 511.5,
                            workoutId = WORKOUT_ID,
                            performedAt = performedAt,
                            setNumber = 2,
                        ),
                        PersonalRecordDto.serializer(),
                    ),
                ),
            "Error" to
                listOf(
                    Sample(error, ErrorDto.serializer()),
                    Sample(ErrorDto(code = ErrorCode.NOT_FOUND, message = "Workout not found"), ErrorDto.serializer()),
                ),
        )
}

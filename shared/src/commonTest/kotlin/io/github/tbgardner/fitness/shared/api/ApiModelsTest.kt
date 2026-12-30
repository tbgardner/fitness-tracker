package io.github.tbgardner.fitness.shared.api

import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** JSON shape of the API models on every target. The schema check against the OpenAPI document is in jvmTest (ContractTest). */
class ApiModelsTest {
    @Test
    fun everySampleSurvivesARoundTrip() {
        for ((schema, samples) in ApiSamples.bySchema) {
            for (sample in samples) {
                val json = sample.encode()
                assertEquals(sample.value, sample.decode(json), "$schema: $json")
            }
        }
    }

    @Test
    fun workoutInputIsWrittenWithLocalDateTimeAndOffset() {
        val expected =
            """{"performedAt":"2026-11-19T18:30:00+02:00","exercises":[""" +
                """{"exerciseId":"barbell-bench-press","sets":[{"reps":8,"weightKg":82.5},{"reps":6,"weightKg":85.25}]},""" +
                """{"exerciseId":"${ApiSamples.CUSTOM_EXERCISE_ID}","sets":[{"reps":12,"weightKg":20.5}]}]}"""
        assertEquals(expected, ApiJson.encodeToString(WorkoutInputDto.serializer(), ApiSamples.workoutInput))
    }

    @Test
    fun workoutIsReadFromTheContractShape() {
        val json =
            """{"id":"${ApiSamples.WORKOUT_ID}","performedAt":"2026-11-19T18:30:00+02:00","localDate":"2026-11-19",""" +
                """"exercises":[{"exerciseId":"barbell-bench-press","sets":[{"reps":8,"weightKg":82.5},{"reps":6,"weightKg":85.25}],""" +
                """"exerciseName":"Barbell bench press","mainMuscleGroup":"chest"}],""" +
                """"createdAt":"2026-11-19T16:45:00Z","updatedAt":"2026-11-20T09:15:30.250Z"}"""
        assertEquals(ApiSamples.workout, ApiJson.decodeFromString(WorkoutDto.serializer(), json))
    }

    @Test
    fun optionalSecondaryMuscleGroupIsLeftOutWhenNull() {
        val input = ExerciseInputDto(name = "Hanging leg raise", mainMuscleGroup = MuscleGroup.CORE)
        assertEquals(
            """{"name":"Hanging leg raise","mainMuscleGroup":"core"}""",
            ApiJson.encodeToString(ExerciseInputDto.serializer(), input),
        )
        val json = """{"name":"Plank","mainMuscleGroup":"core","secondaryMuscleGroup":null}"""
        val read = ApiJson.decodeFromString(ExerciseInputDto.serializer(), json)
        assertNull(read.secondaryMuscleGroup)
    }

    @Test
    fun missingPreviousPerformanceIsWrittenAsNull() {
        assertEquals(
            """{"previous":null}""",
            ApiJson.encodeToString(PreviousPerformanceResultDto.serializer(), PreviousPerformanceResultDto(previous = null)),
        )
    }

    @Test
    fun errorIsReadWithItsCodeAndField() {
        val json = """{"code":"VALIDATION_ERROR","message":"Reps must be between 1 and 100","field":"$.exercises[0].sets[1].reps"}"""
        assertEquals(ApiSamples.error, ApiJson.decodeFromString(ErrorDto.serializer(), json))
    }

    @Test
    fun muscleGroupsUseTheContractNames() {
        val names = MuscleGroup.entries.map { ApiJson.encodeToString(MuscleGroup.serializer(), it) }
        assertEquals(listOf("\"chest\"", "\"back\"", "\"legs\"", "\"shoulders\"", "\"arms\"", "\"core\""), names)
    }

    @Test
    fun dropAndBodyweightAreLeftOutWhenFalse() {
        assertEquals("""{"reps":8,"weightKg":82.5}""", ApiJson.encodeToString(SetDto.serializer(), SetDto(8, 82.5)))
        assertEquals("""{"reps":6,"weightKg":0.0,"drop":true}""", ApiJson.encodeToString(SetDto.serializer(), SetDto(6, 0.0, drop = true)))
        val exercise =
            ExerciseDto("push-up", "Push-Up", MuscleGroup.CHEST, source = io.github.tbgardner.fitness.shared.model.ExerciseSource.CATALOGUE)
        assertEquals(
            """{"id":"push-up","name":"Push-Up","mainMuscleGroup":"chest","source":"catalogue"}""",
            ApiJson.encodeToString(ExerciseDto.serializer(), exercise),
        )
        assertEquals(
            """{"id":"push-up","name":"Push-Up","mainMuscleGroup":"chest","source":"catalogue","bodyweight":true}""",
            ApiJson.encodeToString(ExerciseDto.serializer(), exercise.copy(bodyweight = true)),
        )
        val bodyweightJson = ApiJson.encodeToString(WorkoutExerciseDto.serializer(), ApiSamples.workout.exercises.first())
        assertEquals(false, "bodyweight" in bodyweightJson)
        assertEquals(true, "\"bodyweight\":true" in ApiJson.encodeToString(WorkoutExerciseDto.serializer(), ApiSamples.bodyweightExercise))
    }

    @Test
    fun theWorkoutsIdIsLeftOutWhenTheClientSendsNone() {
        val json = ApiJson.encodeToString(CreateWorkoutInputDto.serializer(), ApiSamples.createWorkoutInput.copy(id = null))
        assertEquals(false, "\"id\"" in json)
        assertEquals(
            true,
            "\"id\":\"${ApiSamples.WORKOUT_ID}\"" in
                ApiJson.encodeToString(CreateWorkoutInputDto.serializer(), ApiSamples.createWorkoutInput),
        )
    }

    @Test
    fun aDateTimeWithoutOffsetIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            ApiJson.decodeFromString(WorkoutInputDto.serializer(), """{"performedAt":"2026-11-19T18:30:00","exercises":[]}""")
        }
    }

    @Test
    fun unknownPropertiesAreRejected() {
        assertFailsWith<SerializationException> {
            ApiJson.decodeFromString(SetDto.serializer(), """{"reps":8,"weightKg":82.5,"rpe":8}""")
        }
    }

    @Test
    fun theClientJsonSkipsUnknownPropertiesAndTheStrictOneRefusesThem() {
        val json = """{"reps":8,"weightKg":82.5,"rpe":8}"""
        assertEquals(SetDto(reps = 8, weightKg = 82.5), ApiClientJson.decodeFromString(SetDto.serializer(), json))
        assertFailsWith<SerializationException> { ApiJson.decodeFromString(SetDto.serializer(), json) }
    }

    @Test
    fun aSetWithoutASetTimeIsWrittenWithoutFinishedAt() {
        assertEquals("""{"reps":8,"weightKg":82.5}""", ApiJson.encodeToString(SetDto.serializer(), SetDto(reps = 8, weightKg = 82.5)))
        assertEquals("""{"reps":8,"weightKg":82.5}""", ApiClientJson.encodeToString(SetDto.serializer(), SetDto(reps = 8, weightKg = 82.5)))
    }

    @Test
    fun aSetTimeIsWrittenInUtcAndWholeSeconds() {
        val set = SetDto(reps = 8, weightKg = 82.5, finishedAt = kotlin.time.Instant.parse("2026-12-28T18:03:20Z"))
        assertEquals(
            """{"reps":8,"weightKg":82.5,"finishedAt":"2026-12-28T18:03:20Z"}""",
            ApiJson.encodeToString(SetDto.serializer(), set),
        )
    }
}

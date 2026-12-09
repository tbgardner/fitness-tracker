package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiHandler
import io.github.tbgardner.fitness.backend.api.InMemoryExerciseStore
import io.github.tbgardner.fitness.backend.api.InMemoryProfileStore
import io.github.tbgardner.fitness.backend.api.InMemoryWorkoutStore
import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.backend.api.call
import io.github.tbgardner.fitness.backend.api.event
import io.github.tbgardner.fitness.backend.api.handler
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-43: listPersonalRecords (DES-001 AP-5, D-6; SPEC-001/US-9.AC-1, US-9.AC-2, BR-1, BR-2, BR-9).
class ListPersonalRecordsTest {
    private val profiles = InMemoryProfileStore()
    private val workouts = InMemoryWorkoutStore(profiles)
    private val api: ApiHandler = handler(profiles, exercises = InMemoryExerciseStore(profiles), workouts = workouts)

    private fun log(id: String, performedAt: String, exerciseId: String, vararg sets: WorkoutSet, userId: String = USER_ID) {
        workouts.items[userId to id] =
            Workout(
                id,
                PerformedAt.parse(performedAt),
                listOf(WorkoutExercise(exerciseId, sets.toList())),
                listOf(MuscleGroup.LEGS),
                NOW,
                NOW,
            )
    }

    private fun records(): List<PersonalRecordDto> {
        val answer = api.call(event(routeKey = "GET /personal-records"))
        assertEquals(200, answer.status)
        return ApiJson.decodeFromString(ListSerializer(PersonalRecordDto.serializer()), answer.body)
    }

    @Test
    @Suppress("ktlint:standard:function-naming") // named after the case ID (conventions: Task execution)
    fun TC_9_1_1() {
        log("w-1", "2026-03-01T10:00:00+02:00", "back-squat", WorkoutSet(5, 120.0))
        log("w-x", "2026-03-01T10:00:00+02:00", "deadlift", WorkoutSet(5, 150.0), userId = "someone-else")

        val found = records()

        val squat = found.single()
        assertEquals("back-squat", squat.exerciseId)
        assertEquals("Back Squat", squat.exerciseName)
        assertEquals(MuscleGroup.LEGS, squat.mainMuscleGroup)
        assertEquals(120.0, squat.weightKg)
        assertEquals(5, squat.reps)
        assertEquals(600.0, squat.setScore)
        assertEquals("2026-03-01T10:00:00+02:00", squat.performedAt.toString())
        assertEquals("w-1", squat.workoutId)
        assertEquals(1, squat.setNumber)
    }

    @Test
    @Suppress("ktlint:standard:function-naming") // named after the case ID (conventions: Task execution)
    fun TC_9_2_2() {
        log("w-1", "2026-03-01T10:00:00+02:00", "back-squat", WorkoutSet(5, 120.0))
        log("w-2", "2026-03-08T10:00:00+02:00", "back-squat", WorkoutSet(5, 110.0))

        val squat = records().single()

        assertEquals("w-1", squat.workoutId)
        assertEquals(120.0, squat.weightKg)
        assertEquals(5, squat.reps)
    }

    @Test
    fun theHighestScoreWinsOverTheHeaviestWeightAndEachExerciseHasOneEntryByName() {
        log("w-1", "2026-03-01T10:00:00+02:00", "back-squat", WorkoutSet(5, 100.0), WorkoutSet(8, 80.0))
        log("w-2", "2026-03-02T10:00:00+02:00", "barbell-bench-press", WorkoutSet(5, 60.0))

        val found = records()

        assertEquals(listOf("Back Squat", "Barbell Bench Press"), found.map { it.exerciseName })
        assertEquals(80.0, found[0].weightKg)
        assertEquals(2, found[0].setNumber)
        assertEquals(640.0, found[0].setScore)
    }

    @Test
    fun aUserWithoutWorkoutsGetsAnEmptyList() {
        assertTrue(records().isEmpty())
    }
}

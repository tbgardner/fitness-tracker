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
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-42: listWorkouts (DES-001 AP-1, D-8; SPEC-001/US-8.AC-1, BR-5).
class ListWorkoutsTest {
    private val profiles = InMemoryProfileStore()
    private val workouts = InMemoryWorkoutStore(profiles)
    private val api: ApiHandler = handler(profiles, exercises = InMemoryExerciseStore(profiles), workouts = workouts)

    private fun add(id: String, performedAt: String, userId: String = USER_ID, vararg ids: String) {
        val exercises = ids.map { WorkoutExercise(it, listOf(WorkoutSet(5, 100.0))) }
        val groups = ids.map { if (it == "barbell-row") MuscleGroup.BACK else MuscleGroup.CHEST }.distinct().sortedBy { it.ordinal }
        workouts.items[userId to id] = Workout(id, PerformedAt.parse(performedAt), exercises, groups, NOW, NOW)
    }

    private fun list(from: String?, to: String?) = api.call(
        event(
            routeKey = "GET /workouts",
            queryParameters = listOfNotNull(from?.let { "from" to it }, to?.let { "to" to it }).toMap(),
        ),
    )

    private fun summaries(body: String) = ApiJson.decodeFromString(ListSerializer(WorkoutSummaryDto.serializer()), body)

    @Test
    fun theRangeIsInclusiveByLocalDateAndOrderedByInstant() {
        add("late", "2026-03-03T19:00:00+02:00", ids = arrayOf("barbell-bench-press", "barbell-row"))
        add("early", "2026-03-03T08:00:00+02:00", ids = arrayOf("barbell-bench-press"))
        add("before", "2026-03-02T23:59:00+02:00", ids = arrayOf("barbell-bench-press"))
        add("after", "2026-03-04T00:00:00+02:00", ids = arrayOf("barbell-bench-press"))
        add("other", "2026-03-03T09:00:00+02:00", userId = "someone-else", ids = arrayOf("barbell-bench-press"))

        val answer = list("2026-03-03", "2026-03-03")

        assertEquals(200, answer.status)
        val found = summaries(answer.body)
        assertEquals(listOf("early", "late"), found.map { it.id })
        assertEquals(listOf(MuscleGroup.CHEST), found[0].mainMuscleGroups)
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.BACK), found[1].mainMuscleGroups)
        assertEquals(listOf("Barbell Bench Press", "Barbell Row"), found[1].exerciseNames)
    }

    @Test
    fun aRangeOf62DaysIsAllowedAndOf63IsNot() {
        assertEquals(200, list("2026-01-01", "2026-03-04").status)
        val answer = list("2026-01-01", "2026-03-05")
        assertEquals(422, answer.status)
        assertTrue(""""field":"to"""" in answer.body)
    }

    @Test
    fun missingUnreadableOrReversedDatesAreRejected() {
        for ((from, to) in listOf(null to "2026-03-01", "2026-03-01" to null, "x" to "2026-03-01", "2026-03-02" to "2026-03-01")) {
            assertEquals(422, list(from, to).status, "$from $to")
        }
    }
}

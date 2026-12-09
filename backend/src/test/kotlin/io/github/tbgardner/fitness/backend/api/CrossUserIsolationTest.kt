package io.github.tbgardner.fitness.backend.api

import io.github.tbgardner.fitness.backend.profile.Account
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val USER_B = "00000000-0000-4000-8000-000000000002"
private val CLAIMS_B = mapOf("token_use" to "access", "sub" to USER_B, "username" to USER_B)

private val LOGGED =
    """{"performedAt":"2026-12-01T10:00:00Z","exercises":[{"exerciseId":"back-squat","sets":[{"reps":5,"weightKg":100}]}]}"""
private val CHANGED =
    """{"performedAt":"2026-12-02T10:00:00Z","exercises":[{"exerciseId":"back-squat","sets":[{"reps":1,"weightKg":20}]}]}"""

// PLAN-001/TASK-51: DES-001 §8 NFR-2, "automated cross-user tests for every operation", at the level of the API function.
// The deployed cases are TC-2.4.1, TC-2.4.2, TC-2.4.3 and TC-7.2.1 (integration level, against dev).
class CrossUserIsolationTest {
    private val accounts = FakeAccounts(
        mutableMapOf(
            USER_ID to Account(true, EMAIL, "2026-11-01", Instant.parse("2026-11-19T16:45:00Z")),
            USER_B to Account(true, "other@example.com", "2026-11-01", Instant.parse("2026-11-19T16:45:00Z")),
        ),
    )
    private val api = handler(accounts = accounts)

    private fun ApiHandler.asB(
        routeKey: String,
        body: String? = null,
        path: Map<String, String>? = null,
        query: Map<String, String>? = null,
    ) = call(event(CLAIMS_B, routeKey, body, path, query))

    private fun ApiHandler.asA(
        routeKey: String,
        body: String? = null,
        path: Map<String, String>? = null,
        query: Map<String, String>? = null,
    ) = call(event(ACCESS_CLAIMS, routeKey, body, path, query))

    private fun idOf(body: String) = Regex(""""id"\s*:\s*"([^"]+)"""").find(body)!!.groupValues[1]

    private fun assertNotFound(answer: Answer, vararg secrets: String) {
        assertEquals(404, answer.status)
        assertTrue(""""NOT_FOUND"""" in answer.body, answer.body)
        secrets.forEach { assertFalse(it in answer.body, "the answer names $it") }
    }

    @Test
    fun anotherUsersWorkoutIsNotFoundAndCannotBeReadChangedOrDeleted() {
        val workout = idOf(api.asB("POST /workouts", LOGGED).body)
        val path = mapOf("workoutId" to workout)

        assertNotFound(api.asA("GET /workouts/{workoutId}", path = path), workout, "back-squat")
        assertNotFound(api.asA("PUT /workouts/{workoutId}", CHANGED, path), workout, "back-squat")
        assertNotFound(api.asA("DELETE /workouts/{workoutId}", path = path), workout, "back-squat")

        val forB = api.asB("GET /workouts/{workoutId}", path = path)
        assertEquals(200, forB.status)
        assertTrue("2026-12-01T10:00:00Z" in forB.body, forB.body)
        assertTrue(""""reps":5""" in forB.body, forB.body)
    }

    @Test
    fun anotherUsersDataIsInNoList() {
        val workout = idOf(api.asB("POST /workouts", LOGGED).body)
        val custom = idOf(api.asB("POST /exercises", """{"name":"Landmine Press","mainMuscleGroup":"shoulders"}""").body)

        val workouts = api.asA("GET /workouts", query = mapOf("from" to "2026-12-01", "to" to "2026-12-02"))
        val records = api.asA("GET /personal-records")
        val exercises = api.asA("GET /exercises")

        assertEquals("[]", workouts.body.trim())
        assertEquals("[]", records.body.trim())
        assertFalse(workout in workouts.body)
        assertFalse(custom in exercises.body)
        assertFalse("Landmine Press" in exercises.body)
    }

    @Test
    fun anotherUsersCustomExerciseIsNotFoundForPreviousPerformanceAndNotUsableInAWorkout() {
        val custom = idOf(api.asA("POST /exercises", """{"name":"Landmine Press","mainMuscleGroup":"shoulders"}""").body)
        val workout = """{"performedAt":"2026-12-01T10:00:00Z","exercises":[{"exerciseId":"$custom","sets":[{"reps":5,"weightKg":40}]}]}"""

        val previous = api.asB(
            "GET /exercises/{exerciseId}/previous-performance",
            path = mapOf("exerciseId" to custom),
            query = mapOf("before" to "2026-12-05T10:00:00Z"),
        )
        assertNotFound(previous, custom)

        // The exercise is not visible to B, so B can't log it either; nothing is stored.
        assertTrue(api.asB("POST /workouts", workout).status in setOf(404, 422))
        assertEquals("[]", api.asB("GET /personal-records").body.trim())
    }
}

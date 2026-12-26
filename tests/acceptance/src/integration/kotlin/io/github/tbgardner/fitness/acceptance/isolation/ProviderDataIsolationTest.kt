package io.github.tbgardner.fitness.acceptance.isolation

import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.api
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.returning
import io.github.tbgardner.fitness.acceptance.support.workoutInput
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

private val DAY = LocalDate(2025, 3, 10)

/** Data isolation holds for provider accounts (CP-004/US-2.AC-4, as CP-001/US-2.AC-4). */
class ProviderDataIsolationTest {
    @Test
    fun tst_004_tc_2_4_2_aProviderAccountSeesNoneOfAnotherProviderAccountsData() = runBlocking {
        withTimeout(10.minutes) {
            // Given returning.google (one logged workout) and returning.apple (no workouts), the second one logged in
            val google = FixedProviderAccount.RETURNING_GOOGLE.returning(PRIVACY_NOTICE_VERSION)
            val apple = FixedProviderAccount.RETURNING_APPLE.returning(PRIVACY_NOTICE_VERSION)
            val bench = exerciseInput("barbell-bench-press", 5 to 60.0, 5 to 60.0, 5 to 60.0)
            val workout = google.api().use { it.createWorkout(workoutInput("2025-03-10T10:00:00Z", bench)) }

            apple.api().use { api ->
                // When the second user reads the workouts, calendar and PRs
                val workouts = api.listWorkouts(DAY, DAY)
                val calendar = api.listWorkouts(LocalDate(2025, 3, 1), LocalDate(2025, 3, 31))
                val records = api.listPersonalRecords()

                // Then none of the first user's data is shown or returned
                assertTrue(workouts.isEmpty(), "the day's workouts: $workouts")
                assertTrue(calendar.isEmpty(), "the month's workouts (the calendar): $calendar")
                assertFalse(calendar.any { it.id == workout.id })
                assertTrue(records.isEmpty(), "the PRs: $records")
            }
            assertEquals(1, google.api().use { it.listWorkouts(DAY, DAY).size }, "given: the first user still has the workout")
        }
    }
}

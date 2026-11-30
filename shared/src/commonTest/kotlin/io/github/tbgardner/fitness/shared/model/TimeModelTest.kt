@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Time model of DES-001 D-8: local date-time with offset, derived local date, ordering by UTC instant. */
class TimeModelTest {
    @Test
    fun performedAtIsReadAndWrittenAsIso8601WithOffset() {
        val performedAt = PerformedAt.parse("2026-11-19T18:30:00+02:00")
        assertEquals(LocalDateTime(2026, 11, 19, 18, 30, 0), performedAt.dateTime)
        assertEquals(UtcOffset(hours = 2), performedAt.offset)
        assertEquals("2026-11-19T18:30:00+02:00", performedAt.toString())
    }

    @Test
    fun secondsAreAlwaysWritten() {
        assertEquals("2026-11-19T18:30:00-05:00", PerformedAt(LocalDateTime(2026, 11, 19, 18, 30), UtcOffset(hours = -5)).toString())
    }

    @Test
    fun localDateIsTheUsersCalendarDayNotTheUtcDay() {
        // 00:30 in UTC+2 is still the previous day in UTC: the calendar must show the local day (D-8).
        val performedAt = PerformedAt.parse("2026-11-20T00:30:00+02:00")
        assertEquals(LocalDate(2026, 11, 20), performedAt.localDate)
        assertEquals(Instant.parse("2026-11-19T22:30:00Z"), performedAt.instant)
    }

    @Test
    fun lateEveningWorkoutWestOfUtcStaysOnItsLocalDay() {
        val performedAt = PerformedAt.parse("2026-11-19T21:15:00-05:00")
        assertEquals(LocalDate(2026, 11, 19), performedAt.localDate)
        assertEquals(Instant.parse("2026-11-20T02:15:00Z"), performedAt.instant)
    }

    @Test
    fun orderingUsesTheUtcInstant() {
        val inBucharest = PerformedAt.parse("2026-11-19T20:00:00+02:00") // 18:00 UTC
        val inLondon = PerformedAt.parse("2026-11-19T19:30:00Z") // 19:30 UTC
        val inNewYork = PerformedAt.parse("2026-11-19T12:00:00-05:00") // 17:00 UTC
        assertEquals(listOf(inNewYork, inBucharest, inLondon), listOf(inLondon, inBucharest, inNewYork).sortedWith(PerformedAt.byInstant))
    }

    @Test
    fun aDateTimeWithoutOffsetIsRejected() {
        assertFailsWith<IllegalArgumentException> { PerformedAt.parse("2026-11-19T18:30:00") }
    }

    @Test
    fun workoutLocalDateIsDerivedFromPerformedAt() {
        val workout =
            Workout(
                id = "3f1c2d4e-5a6b-4c7d-8e9f-0a1b2c3d4e5f",
                performedAt = PerformedAt.parse("2026-11-19T23:45:00+02:00"),
                exercises = listOf(WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(reps = 8, weightKg = 82.5)))),
                mainMuscleGroups = listOf(MuscleGroup.CHEST),
                createdAt = Instant.parse("2026-11-19T21:50:00Z"),
                updatedAt = Instant.parse("2026-11-19T21:50:00Z"),
            )
        assertEquals(LocalDate(2026, 11, 19), workout.localDate)
    }

    @Test
    fun muscleGroupsAreInTheFixedCalendarOrder() {
        assertEquals(
            listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.LEGS, MuscleGroup.SHOULDERS, MuscleGroup.ARMS, MuscleGroup.CORE),
            MuscleGroup.entries,
        )
    }
}

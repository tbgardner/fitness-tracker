@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.workouts.WorkoutDraft
import io.github.tbgardner.fitness.app.workouts.repsOf
import io.github.tbgardner.fitness.app.workouts.weightOf
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** What is typed on the log-workout screen: the fields of a set against SPEC-001/BR-4 (US-4.AC-4), the date against D-8. */
class WorkoutInputTest {
    @Test
    fun repsIsAWholeNumberFrom1To100() {
        assertEquals(listOf(1, 100, 8), listOf("1", "100", " 8 ").map(::repsOf))
        listOf("", "0", "101", "7.5", "7,5", "-1", "+8", "ten", "99999999999").forEach { assertEquals(null, repsOf(it), it) }
    }

    @Test
    fun weightIsOver0AtMost1000WithUpTo2Decimals() {
        assertEquals(listOf(0.01, 1000.0, 62.55, 62.5, 0.5, 60.0), listOf("0.01", "1000", "62.55", "62,5", ".5", "60.").map(::weightOf))
        listOf("", "0", "0.001", "1000.01", "60.000", "-5", "1e2", "NaN", "1,000.5", ".").forEach { assertEquals(null, weightOf(it), it) }
    }

    @Test
    fun aDateIsReadInTheDevicesOwnTimeZoneWithItsOffset() {
        val zone = TimeZone.currentSystemDefault()
        val now = Instant.parse("2026-11-19T16:30:00Z")
        val draft = WorkoutDraft(now, zone)

        assertEquals(now, draft.performedAt()?.instant, "the default is now")
        draft.dateTime = "2025-07-15 12:00"
        val past = draft.performedAt()!!
        assertEquals(zone.offsetAt(past.instant), past.offset)
    }
}

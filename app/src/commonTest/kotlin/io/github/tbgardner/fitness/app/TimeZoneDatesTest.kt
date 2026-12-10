@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.workouts.WorkoutDraft
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * SPEC-001/NFR-10 (PLAN-001/TASK-55): dates and times are in the device's time zone, in UTC+2 and in UTC−5 (DES-001 D-8):
 * the local date is the date on the device, the offset is the zone's, and ordering uses the UTC instant.
 */
class TimeZoneDatesTest {
    private val zones = listOf("UTC+02:00" to "+02:00", "UTC-05:00" to "-05:00")

    @Test
    fun aNewWorkoutStartsAtTheLocalTimeOfTheDevice() {
        // 18:30 in UTC+2 is 11:30 in UTC−5 (TC-4.2.1 in both zones).
        val now = Instant.parse("2026-11-19T16:30:00Z")
        val expected = mapOf("UTC+02:00" to "2026-11-19 18:30", "UTC-05:00" to "2026-11-19 11:30")
        zones.forEach { (zone, _) -> assertEquals(expected[zone], WorkoutDraft(now, TimeZone.of(zone)).dateTime, zone) }
    }

    @Test
    fun aWorkoutLoggedLateInTheEveningKeepsItsLocalDate() {
        // TC-8.1.3 in both zones: 23:30 local on 1 March stays on 1 March. At -05:00 the UTC instant is already 2 March.
        zones.forEach { (zone, offset) ->
            val draft = WorkoutDraft(Instant.parse("2027-03-01T12:00:00Z"), TimeZone.of(zone))
            draft.dateTime = "2027-03-01 23:30"
            val performedAt = draft.performedAt()!!
            assertEquals("2027-03-01", performedAt.localDate.toString(), zone)
            assertEquals("2027-03-01T23:30:00$offset", performedAt.toString(), zone)
        }
        val minus5 = WorkoutDraft(Instant.parse("2027-03-01T12:00:00Z"), TimeZone.of("UTC-05:00")).apply { dateTime = "2027-03-01 23:30" }
        assertEquals(Instant.parse("2027-03-02T04:30:00Z"), minus5.performedAt()!!.instant, "the UTC instant is on 2 March")
    }
}

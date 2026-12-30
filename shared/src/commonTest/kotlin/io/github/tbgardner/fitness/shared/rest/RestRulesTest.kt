@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** ARCH-006 §3.1 and D-1, D-6, D-7; CP-006/BR-1 to BR-5, at their limits. */
class RestRulesTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")

    @Test
    fun isCurrent_limits() {
        assertTrue(isCurrent(now, now))
        assertTrue(isCurrent(now - 12.hours, now))
        assertFalse(isCurrent(now - 12.hours - 1.seconds, now))
        assertFalse(isCurrent(now - 12.hours - 1.milliseconds, now))
    }

    @Test
    fun restTimeOf_ownThenPredefinedThenSixty() {
        assertEquals(90, restTimeOf("a", mapOf("a" to 90), mapOf("a" to 180)))
        assertEquals(180, restTimeOf("a", emptyMap(), mapOf("a" to 180)))
        assertEquals(60, restTimeOf("new", emptyMap(), mapOf("a" to 180)))
    }

    @Test
    fun step_limits() {
        assertEquals(15, stepRestTime(15, up = false))
        assertEquals(30, stepRestTime(15, up = true))
        assertEquals(585, stepRestTime(600, up = false))
        assertEquals(600, stepRestTime(600, up = true))
        assertEquals(600, stepRestTime(585, up = true))
        assertEquals(75, stepRestTime(60, up = true))
    }

    private fun rest(seconds: Int = 60) = startRest("w", "e", "Squat", 2, seconds, now)

    @Test
    fun start_setsEndMomentAndReplacesNothingElse() {
        val r = rest(90)
        assertEquals(now, r.startedAt)
        assertEquals(now + 90.seconds, r.endsAt)
        assertEquals(90, r.lengthSeconds)
        assertEquals(2, r.setNumber)
    }

    @Test
    fun remaining_roundsUp() {
        val r = rest()
        assertEquals(60, r.remainingSeconds(now))
        assertEquals(60, r.remainingSeconds(now + 1.milliseconds))
        assertEquals(1, r.remainingSeconds(now + 59.seconds + 1.milliseconds))
        assertEquals(0, r.remainingSeconds(now + 60.seconds))
        assertEquals(0, r.remainingSeconds(now + 70.seconds))
        assertTrue(r.isOver(now + 60.seconds))
        assertFalse(r.isOver(now + 59.seconds))
    }

    @Test
    fun add_disabledWhenMoreThanTenMinutesWouldBeLeft() {
        val r = rest(600)
        val at = now + 15.seconds // 9:45 left
        assertTrue(canAdd(r, at))
        val added = addToRest(r, at)
        assertEquals(r.endsAt + 15.seconds, added.endsAt)
        assertEquals(600, added.remainingSeconds(at))
        assertEquals(600, added.lengthSeconds)
        val at2 = now + 14.seconds // 9:46 left
        assertFalse(canAdd(r, at2))
        assertSame(r, addToRest(r, at2))
    }

    @Test
    fun add_growsTheLineWhenMoreIsLeftThanItsLength() {
        val r = rest(60)
        val added = addToRest(r, now)
        assertEquals(75, added.lengthSeconds)
        assertEquals(75, added.remainingSeconds(now))
    }

    @Test
    fun takeOff_skipsAtFifteenSecondsOrLess() {
        val r = rest(60)
        val taken = takeOffRest(r, now)
        assertEquals(r.endsAt - 15.seconds, taken?.endsAt)
        assertEquals(60, taken?.lengthSeconds)
        assertEquals(30, takeOffRest(r, now + 15.seconds)?.remainingSeconds(now + 15.seconds)) // 45 left
        assertNull(takeOffRest(r, now + 45.seconds)) // 15 left
        assertNull(takeOffRest(r, now + 50.seconds))
        assertNull(takeOffRest(r, now + 90.seconds)) // over
        assertEquals(r.endsAt - 15.seconds, takeOffRest(r, now + 44.seconds + 999.milliseconds)?.endsAt) // 15.001 left
    }

    @Test
    fun restart_usesTheRestTimeOfNow() {
        val later = now + 20.seconds
        val r = restartRest(rest(60), 120, later)
        assertEquals(later, r.startedAt)
        assertEquals(later + 120.seconds, r.endsAt)
        assertEquals(120, r.lengthSeconds)
        assertEquals("e", r.exerciseId)
        assertEquals(2, r.setNumber)
    }

    @Test
    fun skip_givesNone() {
        assertNull(skipRest(rest()))
        assertNull(skipRest(null))
    }

    private val date = PerformedAt.parse("2026-12-28T10:00:00Z")
    private fun workout(vararg times: Instant?) =
        WorkoutInputDto(date, listOf(WorkoutExerciseInputDto("e", times.map { SetDto(5, 50.0, finishedAt = it) })))

    private fun timesOf(w: WorkoutInputDto) = w.exercises.flatMap { it.sets.map { s -> s.finishedAt } }

    @Test
    fun keepSetTimes_twelveHoursBothWays() {
        val d = date.instant
        val ok = workout(d + 12.hours, d - 12.hours, null)
        assertEquals(timesOf(ok), timesOf(keepSetTimes(ok)))
        val after = workout(d + 1.hours, d + 12.hours + 1.seconds)
        assertEquals(listOf(null, null), timesOf(keepSetTimes(after)))
        val before = workout(d - 12.hours - 1.seconds, d)
        assertEquals(listOf(null, null), timesOf(keepSetTimes(before)))
    }

    @Test
    fun keepSetTimes_noTimesStaysAsItIs() {
        val w = workout(null, null)
        assertEquals(w, keepSetTimes(w))
    }

    private fun t(seconds: Long) = now + seconds.seconds
    private fun between(vararg e: TimedExercise) = timesBetweenSets(e.toList())

    @Test
    fun timesBetweenSets_sameExercise() {
        val r = between(TimedExercise("a", listOf(TimedSet(t(0)), TimedSet(t(90)), TimedSet(t(200)))))
        assertEquals(listOf(null, SinceSet(90, "a", 1, true), SinceSet(110, "a", 2, true)), r[0])
    }

    @Test
    fun timesBetweenSets_gapOfSixtyMinutes() {
        val r = between(TimedExercise("a", listOf(TimedSet(t(0)), TimedSet(t(3600)), TimedSet(t(3600 + 3601)))))
        assertEquals(SinceSet(3600, "a", 1, true), r[0][1])
        assertNull(r[0][2])
    }

    @Test
    fun timesBetweenSets_dropAndMissingTimes() {
        val r = between(TimedExercise("a", listOf(TimedSet(t(0)), TimedSet(t(30), drop = true), TimedSet(null), TimedSet(t(100)))))
        assertNull(r[0][0])
        assertNull(r[0][1])
        assertNull(r[0][2])
        assertEquals(SinceSet(70, "a", 2, true), r[0][3])
    }

    @Test
    fun timesBetweenSets_alternatingExercises() {
        val r = between(
            TimedExercise("a", listOf(TimedSet(t(0)), TimedSet(t(200)), TimedSet(t(400)))),
            TimedExercise("b", listOf(TimedSet(t(100)), TimedSet(t(300)))),
        )
        assertEquals(listOf(null, SinceSet(100, "b", 1, false), SinceSet(100, "b", 2, false)), r[0])
        assertEquals(listOf(SinceSet(100, "a", 1, false), SinceSet(100, "a", 2, false)), r[1])
    }

    @Test
    fun timesBetweenSets_noEarlierSetTimeIsFirstSet() {
        val r = between(TimedExercise("a", listOf(TimedSet(null), TimedSet(t(5)))))
        assertEquals(listOf(null, null), r[0])
    }
}

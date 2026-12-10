package io.github.tbgardner.fitness.backend.loadtest

import java.time.OffsetDateTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-001/TASK-52: the measurement and projection code of the load test.
class LoadModelTest {
    @Test
    fun `percentile uses the nearest rank`() {
        val values = (1L..100L).toList().shuffled()
        assertEquals(95, percentile(values, 95.0))
        assertEquals(50, percentile(values, 50.0))
        assertEquals(100, percentile(values, 100.0))
        assertEquals(7, percentile(listOf(7), 95.0))
    }

    @Test
    fun `report groups by operation and flags cold requests`() {
        val samples = listOf(Sample("a", 200, 100), Sample("a", 200, 900, coldWindow = true), Sample("b", 200, 50))
        val report = latencyReport(samples)
        assertEquals(900, report.cold?.p95)
        assertEquals(900, report.perOperation.getValue("a").p95)
        assertEquals(50, report.perOperation.getValue("b").p95)
        assertFalse(nfr1Verdict(report))
    }

    @Test
    fun `NFR-1 needs p95 under 500 ms and no 5xx or 429`() {
        val fast = List(100) { Sample("a", 200, 120L, coldWindow = it < 5) }
        assertTrue(nfr1Verdict(latencyReport(fast)))
        assertFalse(nfr1Verdict(latencyReport(fast + Sample("a", 500, 10))))
        assertFalse(nfr1Verdict(latencyReport(fast + Sample("a", 429, 10))))
        assertFalse(nfr1Verdict(latencyReport(List(100) { Sample("a", 200, 500L) })))
        assertFalse(nfr1Verdict(latencyReport(emptyList())))
    }

    @Test
    fun `NFR-1 also needs the cold window under 500 ms, and a cold window to judge`() {
        val warm = List(95) { Sample("a", 200, 100L) }
        assertTrue(nfr1Verdict(latencyReport(warm + List(5) { Sample("a", 200, 450L, coldWindow = true) })))
        assertFalse(nfr1Verdict(latencyReport(warm + List(5) { Sample("a", 200, 900L, coldWindow = true) })))
        assertFalse(nfr1Verdict(latencyReport(warm)))
    }

    @Test
    fun `target load is about 1,733 workouts a month and the load test runs ten times a day of that`() {
        assertEquals(1733.0, targetWorkoutsPerMonth(), 1.0)
        assertEquals(578, sessionsAtLoadFactor())
    }

    @Test
    fun `a generous session stays inside the budget at the target and fails when it is far above the Design's estimate`() {
        val session = SessionUsage(requests = 14.0, lambdaSeconds = 14 * 0.25, writeUnits = 12.0, readUnits = 20.0)
        val cost = projectMonthlyCost(session)
        assertTrue(nfr4Verdict(cost), "total ${cost.totalUsd}")
        assertTrue(cost.totalUsd in 3.0..6.0, "total ${cost.totalUsd}")
        val absurd = projectMonthlyCost(SessionUsage(1_000_000.0, 100_000.0, 1e6, 1e6))
        assertFalse(nfr4Verdict(absurd))
    }

    @Test
    fun `the Design's own assumption of 100k requests at 200 ms fits the budget`() {
        val workouts = targetWorkoutsPerMonth()
        val cost = projectMonthlyCost(SessionUsage(100_000 / workouts, 100_000 * 0.2 / workouts, 20_000 / workouts, 1_000_000 / workouts))
        assertTrue(cost.totalUsd <= 5.0, "total ${cost.totalUsd}")
    }

    @Test
    fun `the workout body has the requested exercises and sets`() {
        val body = workoutBody(listOf("back-squat", "bench-press"), OffsetDateTime.parse("2026-12-01T10:00:00Z"), Random(1))
        assertTrue(body.startsWith("""{"performedAt":"2026-12-01T10:00Z","exercises":["""), body)
        assertEquals(2, Regex("exerciseId").findAll(body).count())
        assertEquals(6, Regex("weightKg").findAll(body).count())
    }

    @Test
    fun `any answer that is not 2xx or 429 is a failure`() {
        val ok = List(100) { Sample("a", 200, 10L) }
        assertFalse(nfr1Verdict(latencyReport(ok + Sample("a", 401, 10))))
        assertEquals(1, latencyReport(ok + Sample("a", 598, 0)).errors)
    }

    @Test
    fun `the pacer spaces requests by the interval and starts at once`() {
        var now = 0L
        val sleeps = mutableListOf<Long>()
        val pacer = Pacer(10.0, nanoTime = { now }, sleepNanos = {
            sleeps += it
            now += it
        })
        repeat(4) { pacer.await() }
        assertEquals(listOf(100_000_000L, 100_000_000L, 100_000_000L), sleeps)
        now += 1_000_000_000L // idle: no catch-up burst beyond one slot
        pacer.await()
        assertEquals(3, sleeps.size)
    }

    @Test
    fun `the pacer refuses a rate above the API's steady rate`() {
        assertFailsWith<IllegalArgumentException> { Pacer(MAX_RATE_PER_SECOND + 1) }
        assertFailsWith<IllegalArgumentException> { Pacer(0.0) }
        assertTrue(DEFAULT_RATE_PER_SECOND <= MAX_RATE_PER_SECOND)
    }
}

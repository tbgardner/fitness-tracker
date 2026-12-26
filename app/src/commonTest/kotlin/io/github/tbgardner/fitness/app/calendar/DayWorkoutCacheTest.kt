@file:OptIn(kotlin.time.ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DayWorkoutCacheTest {
    private fun workout(id: String): WorkoutDto {
        val at = PerformedAt.parse("2026-12-22T08:00:00+02:00")
        return WorkoutDto(id, at, at.localDate, emptyList(), at.instant, at.instant)
    }

    @Test
    fun `a loaded workout is kept until the cache is cleared`() {
        val cache = DayWorkoutCache()
        assertNull(cache["a"])
        cache["a"] = workout("a")
        assertEquals("a", cache["a"]?.id)
        cache.clear()
        assertNull(cache["a"])
    }
}

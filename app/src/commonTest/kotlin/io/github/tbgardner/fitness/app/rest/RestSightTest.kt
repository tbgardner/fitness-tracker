package io.github.tbgardner.fitness.app.rest

import kotlin.test.Test
import kotlin.test.assertEquals

/** When the bar stands in for the rest row (UXD-006 §3): less than half of the row visible, or no row in the workout. */
class RestSightTest {
    private fun sight(placed: Boolean, visible: Float) = RestSight().also {
        it.placed = placed
        it.visible = visible
    }

    @Test
    fun `a row that is fully visible or half visible stays the row`() {
        assertEquals(false, sight(placed = true, visible = 1f).outOfSight)
        assertEquals(false, sight(placed = true, visible = 0.5f).outOfSight)
    }

    @Test
    fun `a row with less than half visible is replaced by the bar`() {
        assertEquals(true, sight(placed = true, visible = 0.49f).outOfSight)
        assertEquals(true, sight(placed = true, visible = 0f).outOfSight)
    }

    @Test
    fun `a rest whose exercise was removed has no row and is shown in the bar`() {
        assertEquals(true, sight(placed = false, visible = 1f).outOfSight)
    }
}

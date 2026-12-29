package io.github.tbgardner.fitness.app.rest

import kotlin.test.Test
import kotlin.test.assertEquals

/** When the bar stands in for the rest row (UXD-006 §3): less than half of the row visible, or no row in the workout. */
class RestSightTest {
    private fun sight(measured: Boolean, visible: Float) = RestSight().also {
        it.measured = measured
        it.visible = visible
    }

    @Test
    fun `a row that is fully visible or half visible stays the row`() {
        assertEquals(false, sight(measured = true, visible = 1f).outOfSight(rowExists = true))
        assertEquals(false, sight(measured = true, visible = 0.5f).outOfSight(rowExists = true))
    }

    @Test
    fun `a row with less than half visible is replaced by the bar`() {
        assertEquals(true, sight(measured = true, visible = 0.49f).outOfSight(rowExists = true))
        assertEquals(true, sight(measured = true, visible = 0f).outOfSight(rowExists = true))
    }

    @Test
    fun `a row that is not measured yet is the row, so the bar does not flicker when a rest starts`() {
        assertEquals(false, sight(measured = false, visible = 0f).outOfSight(rowExists = true))
    }

    @Test
    fun `a rest whose exercise was removed has no row and is shown in the bar`() {
        assertEquals(true, sight(measured = false, visible = 1f).outOfSight(rowExists = false))
    }
}

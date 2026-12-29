package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.ui.KeyboardClosing
import kotlin.test.Test
import kotlin.test.assertEquals

/** When closing the keyboard leaves the field (CP-006, "Leaving a field"; CP-006/US-2.AC-1). */
class KeyboardClosingTest {
    private val closing = KeyboardClosing()

    private fun look(shown: Boolean, inFront: Boolean = true) = closing.closed(windowInFront = inFront, keyboardShown = shown)

    @Test
    fun `a shown keyboard that goes was closed, once`() {
        assertEquals(listOf(false, false, true, false), listOf(look(true), look(true), look(false), look(false)))
    }

    @Test
    fun `a keyboard that is still to come was not closed`() {
        assertEquals(listOf(false, false, false), listOf(look(false), look(false), look(true)))
    }

    @Test
    fun `a keyboard that goes with the window was not closed, and neither when the window is back without it`() {
        assertEquals(listOf(false, false, false), listOf(look(true), look(false, inFront = false), look(false)))
    }

    @Test
    fun `a keyboard that is shown again after the window came back can be closed`() {
        look(true)
        look(true, inFront = false)
        assertEquals(listOf(false, true), listOf(look(true), look(false)))
    }
}

package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.ui.browserKeyboardHeight
import kotlin.test.Test
import kotlin.test.assertEquals

/** The keyboard's height in a phone's browser (ARCH-010 D-2, PLAN-010/TASK-19). */
class BrowserKeyboardHeightTest {
    @Test
    fun `a keyboard over a touch screen is the height the visible part lost`() =
        assertEquals(300.0, browserKeyboardHeight(800.0, 500.0, 0.0, touchScreen = true))

    @Test
    fun `a moving address bar is no keyboard`() {
        assertEquals(0.0, browserKeyboardHeight(800.0, 750.0, 0.0, touchScreen = true), "a bar of 50 px")
        assertEquals(0.0, browserKeyboardHeight(800.0, 701.0, 0.0, touchScreen = true), "99 px")
    }

    @Test
    fun `100 px is the least taken for a keyboard`() = assertEquals(100.0, browserKeyboardHeight(800.0, 700.0, 0.0, touchScreen = true))

    @Test
    fun `a mouse device has no keyboard`() = assertEquals(0.0, browserKeyboardHeight(800.0, 400.0, 0.0, touchScreen = false))

    @Test
    fun `what the browser scrolled the visible part down is not the keyboard`() =
        assertEquals(250.0, browserKeyboardHeight(800.0, 400.0, 150.0, touchScreen = true))
}

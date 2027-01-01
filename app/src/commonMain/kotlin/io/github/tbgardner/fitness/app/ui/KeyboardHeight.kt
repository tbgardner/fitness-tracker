package io.github.tbgardner.fitness.app.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Room for the keyboard (ARCH-010 §3.1, D-2): the height of the on-screen keyboard over the app's content, 0 when there is none. It is
 * a function, so that a change of the keyboard recomposes only what reads it. The app's value is the window's insets; the iPhone app
 * can hand in its own.
 */
val LocalKeyboardHeight = compositionLocalOf<() -> Dp> { { 0.dp } }

/**
 * The height of the keyboard that a phone's browser lays over the page (ARCH-010 D-2), from `visualViewport`: what the page's layout
 * height has and the visible part has not. It is 0 on a device whose main pointer is not a touch screen (a mouse device has no
 * on-screen keyboard), and below [BROWSER_KEYBOARD_MIN] px, so that a moving address bar isn't taken for a keyboard.
 * [viewportOffsetTop] is how far the browser scrolled the visible part down the page, which the keyboard did not take.
 */
fun browserKeyboardHeight(layoutHeight: Double, viewportHeight: Double, viewportOffsetTop: Double, touchScreen: Boolean): Double {
    if (!touchScreen) return 0.0
    val covered = layoutHeight - viewportHeight - viewportOffsetTop
    return if (covered >= BROWSER_KEYBOARD_MIN) covered else 0.0
}

/** The least height in px that the web app takes for a keyboard. */
const val BROWSER_KEYBOARD_MIN = 100.0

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

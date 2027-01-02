package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Keeps clear of the system bars and of the keyboard (ARCH-010 D-2): the app alone makes room for the keyboard, with the height of
 * [LocalKeyboardHeight], so that the host view need not move the screen. The window's own keyboard insets are left out, so that a
 * keyboard isn't counted twice. The bottom is the larger of the bottom bar and the keyboard, and what is taken is consumed, so
 * that a screen inside another one doesn't take it again.
 */
@Composable
fun Modifier.safeDrawingAndKeyboardPadding(): Modifier {
    val keyboard = LocalKeyboardHeight.current
    val insets = WindowInsets.safeDrawing.exclude(WindowInsets.ime).union(KeyboardInsets(keyboard))
    return windowInsetsPadding(insets)
}

private class KeyboardInsets(private val height: () -> Dp) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
    override fun getTop(density: Density) = 0
    override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
    override fun getBottom(density: Density) = with(density) { height().roundToPx() }
}

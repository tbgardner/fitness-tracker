package io.github.tbgardner.fitness.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// "pointer: coarse" is a touch screen as the main pointer; a laptop with a touch screen and a mouse says "fine".
private fun touchScreen(): Boolean = js("globalThis.matchMedia('(pointer: coarse)').matches")

private fun layoutHeight(): Double = js("globalThis.document.documentElement.clientHeight")

private fun viewportHeight(): Double = js("globalThis.visualViewport ? globalThis.visualViewport.height : globalThis.innerHeight")

private fun viewportOffsetTop(): Double = js("globalThis.visualViewport ? globalThis.visualViewport.offsetTop : 0")

private fun listenToViewportResize(callback: () -> Unit): Unit =
    js("if (globalThis.visualViewport) globalThis.visualViewport.addEventListener('resize', function () { callback() })")

private fun listenToViewportScroll(callback: () -> Unit): Unit =
    js("if (globalThis.visualViewport) globalThis.visualViewport.addEventListener('scroll', function () { callback() })")

/**
 * The height of the keyboard that a phone's browser lays over the page, from `visualViewport` (ARCH-010 D-2): only with a touch
 * screen as the main pointer and from 100 px on. The browser's px are the app's dp.
 */
@Composable
fun rememberBrowserKeyboardHeight(): () -> Dp {
    var height by remember { mutableStateOf(0.dp) }
    DisposableEffect(Unit) {
        val read = {
            height = browserKeyboardHeight(layoutHeight(), viewportHeight(), viewportOffsetTop(), touchScreen()).dp
        }
        read()
        listenToViewportResize(read)
        listenToViewportScroll(read)
        onDispose {}
    }
    return { height }
}

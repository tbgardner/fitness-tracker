package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Tells when the user closes the keyboard. Only a keyboard that was shown can be closed: it is not shown yet when a field gets the
 * cursor, and never with a hardware keyboard. A keyboard that goes while the app's window is not in front was not closed by the user.
 */
internal class KeyboardClosing {
    private var wasShown = false

    /** Takes what is seen now; true when the keyboard was closed since the look before. */
    fun closed(windowInFront: Boolean, keyboardShown: Boolean): Boolean {
        val closed = windowInFront && wasShown && !keyboardShown
        wasShown = windowInFront && keyboardShown
        return closed
    }
}

/**
 * Calls [onClosed] when the user closes the keyboard while this is in the composition. Android's back key closes it and leaves the
 * cursor in the field, but closing the keyboard is leaving the field (CP-006 §2, "Leaving a field").
 */
@Composable
internal fun WhenKeyboardCloses(onClosed: () -> Unit) {
    val window = LocalWindowInfo.current
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    val latest by rememberUpdatedState(onClosed)
    LaunchedEffect(window, keyboard, density) {
        val closing = KeyboardClosing()
        snapshotFlow { window.isWindowFocused to (keyboard.getBottom(density) > 0) }.collect { (inFront, shown) ->
            if (closing.closed(inFront, shown)) latest()
        }
    }
}

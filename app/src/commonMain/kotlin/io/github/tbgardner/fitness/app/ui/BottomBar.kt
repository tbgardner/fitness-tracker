package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme

/**
 * Where a screen's bottom action bar is drawn (UXD-002 §3, "in a bar at the bottom"): outside the scrolling area, so that it
 * stays at the bottom of the window. The signed-in shell holds one; a screen hands its bar to it with [BottomBar].
 */
class BottomBarHost {
    internal var content by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** The bar a screen has handed over, if any, drawn [maxWidth] wide at most, like the screen's column. */
    @Composable
    fun Bar(maxWidth: Dp) {
        content?.let { BarSurface(maxWidth, it) }
    }
}

/** The host of the screens shown now; none outside the signed-in shell, where [BottomBar] draws the bar in place. */
val LocalBottomBarHost = staticCompositionLocalOf<BottomBarHost?> { null }

/**
 * A screen's bottom action bar on `bar` (UXD-002-theme.yaml): handed to the [LocalBottomBarHost] while the screen is shown,
 * or drawn in place when there is no host.
 */
@Composable
fun BottomBar(content: @Composable () -> Unit) {
    val host = LocalBottomBarHost.current
    if (host == null) {
        BarSurface(Dp.Unspecified, content)
        return
    }
    val latest by rememberUpdatedState(content)
    DisposableEffect(host) {
        val shown: @Composable () -> Unit = { latest() }
        host.content = shown
        onDispose { if (host.content === shown) host.content = null }
    }
}

@Composable
private fun BarSurface(maxWidth: Dp, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().background(AppTheme.bar), horizontalAlignment = Alignment.CenterHorizontally) {
        // The divider above the bar.
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppTheme.border))
        Box(
            modifier = Modifier.widthIn(
                max = maxWidth,
            ).fillMaxWidth().padding(horizontal = AppTheme.spacing[1], vertical = AppTheme.spacing[2]),
        ) {
            content()
        }
    }
}

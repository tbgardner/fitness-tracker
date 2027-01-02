package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi

/** The height of iOS's bar before it has been measured: a regular navigation bar. */
private val defaultBarHeight = 44.dp

/**
 * The iPhone's top bar (ARCH-010 D-1): a `UINavigationBar` that Compose places at the top of the screen, above the drawn content as an
 * overlay. It tells its height, and the content starts below it. It isn't part of the shared accessibility tree: iOS reads it itself.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
class IosTopBar : TopBar {
    override val initialHeight: Dp get() = defaultBarHeight

    @Composable
    override fun Draw(spec: TopBarSpec, onHeight: (Dp) -> Unit) {
        val bar = remember { IosNavigationBar() }
        val height = remember(bar) { bar.height().dp.takeIf { it > 0.dp } ?: defaultBarHeight }
        LaunchedEffect(height) { onHeight(height) }
        UIKitView(
            factory = { bar.view },
            modifier = Modifier.fillMaxWidth().height(height),
            update = { bar.show(spec) },
            properties = UIKitInteropProperties(placedAsOverlay = true),
        )
    }
}

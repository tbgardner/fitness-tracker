package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider

/** One thing that stands over the screen in [PopupsInTheScene]. */
private class ScenePopup(val position: PopupPositionProvider) {
    /** Where the thing that it belongs to stands in the window; `null` until it is known. */
    var anchor by mutableStateOf<IntRect?>(null)
    var content by mutableStateOf<@Composable () -> Unit>({})
    var onDismissRequest: (() -> Unit)? = null

    /** Where it is drawn itself, in the scene. */
    var bounds = IntRect.Zero
}

private val LocalScenePopups = compositionLocalOf<MutableList<ScenePopup>?> { null }

/**
 * Draws every [AppPopup] of [content] in the scene of [content] itself, over it, instead of in a layer of its own. The web starts the
 * app in it: on the web (Compose Multiplatform 1.10.3) the page's accessibility tree follows the layer that was opened last, and once
 * that one is closed it never changes again, so that a screen reader stays on the screen of that moment (CP-001/NFR-7, CP-010/NFR-2).
 */
@Composable
fun PopupsInTheScene(content: @Composable () -> Unit) {
    val popups = remember { mutableStateListOf<ScenePopup>() }
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow().round() }
            // Escape closes the popup that was opened last, when the key reaches the scene (a field has the focus). The menus'
            // own `closesOnEscape` stays for popups drawn in a layer of their own (no scene), where this handler is not there.
            .onPreviewKeyEvent { event ->
                val popup = popups.lastOrNull { it.onDismissRequest != null }
                val escape = popup != null && event.key == Key.Escape
                if (escape && event.type == KeyEventType.KeyUp) popup?.onDismissRequest?.invoke()
                escape
            }
            .pointerInput(popups) {
                // A press beside a popup closes it and still reaches what it was for, as with a layer that doesn't take the focus.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val at = event.changes.first().position.round()
                        if (event.type == PointerEventType.Press) {
                            popups.filterNot { it.bounds.contains(at) }.forEach { it.onDismissRequest?.invoke() }
                        }
                    }
                }
            },
    ) {
        CompositionLocalProvider(LocalScenePopups provides popups) { content() }
        for (popup in popups) key(popup) { DrawnPopup(popup, origin) }
    }
}

@Composable
private fun DrawnPopup(popup: ScenePopup, origin: IntOffset) {
    val anchor = popup.anchor ?: return
    Layout(content = { popup.content() }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val window = IntSize(constraints.maxWidth, constraints.maxHeight)
        val drawn = measurables.map { it.measure(Constraints(maxWidth = window.width, maxHeight = window.height)) }
        val size = IntSize(drawn.maxOfOrNull { it.width } ?: 0, drawn.maxOfOrNull { it.height } ?: 0)
        layout(window.width, window.height) {
            val at = popup.position.calculatePosition(anchor.translate(-origin), window, layoutDirection, size)
            popup.bounds = IntRect(at, size)
            drawn.forEach { it.place(at) }
        }
    }
}

/**
 * Shows [content] over the screen, placed by [position] from the bounds of the layout it is called in. The one way to do so in the
 * app, in place of Compose's `Popup`: see [PopupsInTheScene]. A press beside it calls [onDismissRequest].
 */
@Composable
fun AppPopup(position: PopupPositionProvider, onDismissRequest: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val popups = LocalScenePopups.current
    if (popups == null) {
        Popup(popupPositionProvider = position, onDismissRequest = onDismissRequest, content = content)
        return
    }
    // What the popup shows is composed in another place, with the theme and the other values of this one.
    val locals = currentCompositionLocalContext
    val popup = remember(popups, position) { ScenePopup(position) }
    SideEffect {
        popup.onDismissRequest = onDismissRequest
        popup.content = { CompositionLocalProvider(locals) { content() } }
    }
    DisposableEffect(popup) {
        popups.add(popup)
        onDispose { popups.remove(popup) }
    }
    Box(Modifier.onGloballyPositioned { popup.anchor = it.parentLayoutCoordinates?.boundsInWindow() })
}

/** The bounds in the window, also of a part that is scrolled out of sight. */
private fun LayoutCoordinates.boundsInWindow(): IntRect = IntRect(positionInWindow().round(), size)

/** At [alignment] in the anchor, moved by [offset] px, as Compose's `Popup(alignment, offset)`. */
internal data class AlignedToAnchor(private val alignment: Alignment, private val offset: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val inAnchor = alignment.align(IntSize.Zero, anchorBounds.size, layoutDirection)
        val inPopup = alignment.align(IntSize.Zero, popupContentSize, layoutDirection)
        val x = if (layoutDirection == LayoutDirection.Ltr) offset.x else -offset.x
        return anchorBounds.topLeft + inAnchor - inPopup + IntOffset(x, offset.y)
    }
}

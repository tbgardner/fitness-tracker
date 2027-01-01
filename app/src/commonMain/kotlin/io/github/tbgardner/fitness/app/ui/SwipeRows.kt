package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.abs
import kotlin.math.max

// The swipe of a set's row (ARCH-010 D-6), written with the pointer input of Compose: no library is added for it.

/**
 * The row that is open on its bin, of all the rows on the screen: at most one (ARCH-010 D-6). Touching anything but the open row's
 * bin closes it ([closesSwipedRows]).
 */
internal class SwipeRows {
    /** The key of the row that stays open on its bin; `null` when none is. */
    var open by mutableStateOf<Any?>(null)

    /** Where the open row's bin is in the window; read when a finger touches the screen. */
    var binArea: (() -> Rect?)? = null

    /** The window's right edge in root pixels; `null` when not known. */
    var rightEdge: Float? = null

    /** Closes the row [key] when it is the open one. */
    fun closeIf(key: Any) {
        if (open === key) open = null
    }

    fun touched(at: Offset) {
        if (open == null) return
        if (binArea?.invoke()?.contains(at) != true) open = null
    }
}

/** The rows of the screen being shown. A row without them keeps its own, which closes only when another of its kind opens. */
internal val LocalSwipeRows = compositionLocalOf<SwipeRows?> { null }

/** Puts [rows] over this content: a finger that goes down anywhere else than on the open row's bin closes that row. */
@Composable
internal fun Modifier.closesSwipedRows(rows: SwipeRows): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned {
            origin = it.positionInRoot()
            rows.rightEdge = it.boundsInRoot().right
        }
        .pointerInput(rows) {
            awaitEachGesture {
                // Only looked at: the touch goes on to what lies under it.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                rows.touched(origin + down.position)
            }
        }
}

/**
 * A finger that moves to the left, sideways rather than up or down: [onDrag] tells how far it is from where it went down (never
 * below 0), and [onRelease] how far it was when it let go. A movement that starts up or down is left to scrolling, and so is a touch
 * for which [mayStart] says no (the edge of the screen). The events are seen before the fields in the row see them, so that once the
 * row follows the finger the fields don't take the movement for a selection.
 */
internal fun Modifier.swipeToTheLeft(
    enabled: Boolean,
    mayStart: (Offset) -> Boolean,
    onDrag: (Float) -> Unit,
    onRelease: (Float) -> Unit,
): Modifier = if (!enabled) {
    this
} else {
    composed {
        val start by rememberUpdatedState(mayStart)
        val drag by rememberUpdatedState(onDrag)
        val release by rememberUpdatedState(onRelease)
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!start(down.position)) return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                var swiping = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    val moved = change.position - down.position
                    if (!swiping) {
                        if (!change.pressed) return@awaitEachGesture
                        if (abs(moved.x) > slop || abs(moved.y) > slop) {
                            // Sideways and to the left is ours; anything else belongs to scrolling or to the fields.
                            if (moved.x < 0 && abs(moved.x) > abs(moved.y)) swiping = true else return@awaitEachGesture
                        }
                    }
                    if (swiping) {
                        change.consume()
                        val far = max(0f, -moved.x)
                        if (change.pressed) {
                            drag(far)
                        } else {
                            release(far)
                            return@awaitEachGesture
                        }
                    }
                }
            }
        }
    }
}

package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import kotlinx.coroutines.delay

/** How long the name of an icon stays after the finger lets go, so that it can be read from under the finger. */
internal const val NAME_LINGER_MILLIS = 1500L

/**
 * The one control for every icon the app draws (ARCH-010 D-10, CP-010/BR-2): a 48 dp target around the [icon], with its [name], the
 * accessibility label and the word shown by the tooltip. The name has no default, so an icon without one doesn't compile.
 *
 * - Holding the icon shows its name in a small dark label below it, and the mouse resting on it shows it too. A press that
 *   showed the name does nothing else: [onClick] isn't called when the finger lets go.
 * - [state] is an on/off state that goes in the accessibility tree (the link icon); `null` for a button with no state.
 * - The keyboard focus ring is a 2 dp outline in the theme's `focus` colour. With [takesCursor] false the icon never takes the
 *   cursor, so a press on it doesn't leave the field being edited (the keyboard bar).
 * - A disabled icon is dimmed to 40%.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IconButton(
    icon: AppIcon,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    state: Boolean? = null,
    tint: Color = AppTheme.workoutScreenIconFill,
    iconSize: Dp = AppTheme.workoutScreenIconBar,
    takesCursor: Boolean = true,
    // With [takesCursor] false: the keyboard still reaches the icon (Tab) and presses it (Enter, Space), but a pointer press doesn't
    // take the focus from the field being edited (CP-005/US-2, CP-010/NFR-2).
    keyboardReachable: Boolean = false,
    // The main action of a bar is the only filled icon (UXD-010 §3): a disc in [tint] with the drawing in `on_accent`.
    filled: Boolean = false,
    // The icon's frame, for the link icon of a set that is on (UXD-010 §3, `workout_screen.drop.frame`).
    frame: Color? = null,
    // A button over the width it is given, [height] high (the plus below the sets, "Add exercise").
    wide: Boolean = false,
    height: Dp = AppTheme.touchTargetMin,
    // The word the tooltip shows, when it isn't the long accessibility [name] (the link icon: "Drop set", ARCH-010 §3.2).
    shownName: String = name,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    // The name stays a moment after the finger lets go.
    LaunchedEffect(held, pressed) {
        if (held && !pressed) {
            delay(NAME_LINGER_MILLIS)
            held = false
        }
    }
    val shape = RoundedCornerShape(AppTheme.cornerMedium)
    // True while a pointer is pressing the icon: read when the focus is asked for, which comes after the press is seen.
    var pointerDown by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .then(if (wide) Modifier.fillMaxWidth().height(height) else Modifier.size(AppTheme.touchTargetMin))
            .alpha(if (enabled) 1f else DISABLED_ICON_ALPHA)
            .then(
                when {
                    takesCursor -> Modifier
                    keyboardReachable ->
                        Modifier
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        pointerDown = event.changes.any { it.pressed }
                                    }
                                }
                            }
                            .focusProperties { canFocus = !pointerDown }
                    else -> Modifier.focusProperties { canFocus = false }
                },
            )
            .then(if (frame != null) Modifier.border(AppTheme.workoutScreenDropFrame, frame, shape) else Modifier)
            .then(if (focused) Modifier.border(AppTheme.todayRing, AppTheme.focus, shape) else Modifier)
            .hoverable(source)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onLongClick = { held = true },
                onClick = onClick,
            )
            .semantics {
                if (state == null) {
                    contentDescription = name
                } else {
                    switchLabel(name, state) // the web page says on or off in the name
                    toggleableState = if (state) ToggleableState.On else ToggleableState.Off
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (filled) {
            Box(Modifier.size(iconSize + FILL_PADDING * 2).background(tint, CircleShape), contentAlignment = Alignment.Center) {
                Image(
                    icon.image,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    colorFilter = ColorFilter.tint(AppTheme.onAccent),
                )
            }
        } else {
            Image(icon.image, contentDescription = null, modifier = Modifier.size(iconSize), colorFilter = ColorFilter.tint(tint))
        }
        if (held || hovered) NameLabel(shownName)
    }
}

private const val DISABLED_ICON_ALPHA = 0.4f

private val FILL_PADDING = 6.dp

/** The small dark label with the icon's name, below the icon and inside the window (UXD-010 §5, "Holding an icon"). */
@Composable
private fun NameLabel(name: String) {
    AppPopup(BelowAnchor(with(LocalDensity.current) { LABEL_GAP.roundToPx() })) {
        BasicText(
            name,
            modifier = Modifier
                .background(AppTheme.bar, RoundedCornerShape(AppTheme.cornerSmall))
                .border(1.dp, AppTheme.border, RoundedCornerShape(AppTheme.cornerSmall))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            style = AppTheme.small.toTextStyle(AppTheme.text),
        )
    }
}

private val LABEL_GAP = 4.dp

/** Centred under the anchor, or above it when there is no room below; kept inside the window. */
internal data class BelowAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val below = anchorBounds.bottom + gap
        val y = if (below + popupContentSize.height <= windowSize.height) below else anchorBounds.top - gap - popupContentSize.height
        return IntOffset(x, y.coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height)))
    }
}

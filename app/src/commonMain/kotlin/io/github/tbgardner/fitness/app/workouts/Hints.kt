package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import io.github.tbgardner.fitness.app.LocalHintStore
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.AppPopup
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.hint.Hint
import io.github.tbgardner.fitness.shared.hint.HintScreen
import io.github.tbgardner.fitness.shared.hint.hintToShow
import kotlinx.coroutines.launch

// The hints of the workout screen (ARCH-010 D-7, CP-010/US-6). The rule that picks the hint is the shared module's `hintToShow`; this
// file holds what is on the screen, shows the bubble over it, and stores a hint when it appears.

/** The hint state of the workout screen, for the sets that carry the anchor of a hint; `null` outside the workout screen. */
internal val LocalHintPlace = compositionLocalOf<HintPlace?> { null }

/** The words of a hint (ARCH-010 §3.2). */
private fun textOf(hint: Hint): String = when (hint) {
    Hint.Drop -> ScreenLabels.HINT_DROP
    // The other hints are shown by later tasks of PLAN-010.
    else -> ""
}

/**
 * What the workout screen knows about its hints: the hints shown so far (read once), the hint on the screen, where the first link icon
 * stands and where the rows of the sets stand, in the window, for the test whether a bubble would cover the field with the cursor.
 */
internal class HintPlace {
    /** The hints shown on this device; `null` until the store was read. */
    var shown by mutableStateOf<Set<Hint>?>(null)

    /** The hint on the screen: it counts as shown from the moment it appears. */
    var active by mutableStateOf<Hint?>(null)

    /** The set whose link icon is the first on the screen, and where that icon stands. */
    var anchorSet by mutableStateOf<SetDraft?>(null)
    var anchor by mutableStateOf<IntRect?>(null)

    /** Where the rows of the sets stand; read only when a hint is about to appear, so no state. */
    val rows = HashMap<SetDraft, IntRect>()

    /** A field of the screen has the cursor (and so the focus): then the scene's Escape handler hears the key. */
    var fieldHasCursor by mutableStateOf(false)

    /** The height of the bubble as last drawn; an estimate until then. */
    var bubbleHeight by mutableStateOf(0)

    fun close() {
        active = null
    }
}

/**
 * Decides which hint is on the screen (ARCH-010 D-7): reads the store once, asks the rule when nothing is shown, and stores the hint as
 * it appears. [cursorSet] is the set whose field has the cursor; a bubble that would cover it waits.
 */
@Composable
internal fun HintEffects(place: HintPlace, screen: HintScreen, anchorSet: SetDraft?, cursorSet: SetDraft?, anyCursor: Boolean) {
    val store = LocalHintStore.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(store) { place.shown = store.read() }
    SideEffect {
        place.anchorSet = anchorSet
        place.fieldHasCursor = anyCursor
    }
    val shown = place.shown
    val candidate = if (shown == null || place.active != null) null else hintToShow(shown, screen)
    val waiting = candidate != null && covers(place, density.density, cursorSet)
    LaunchedEffect(candidate, waiting) {
        if (candidate != null && !waiting) {
            place.active = candidate
            place.shown = (place.shown ?: emptySet()) + candidate
            scope.launch { store.add(candidate) }
        }
    }
    // A hint that was on the screen when something that blocks came goes with it; it isn't brought back (it counts as shown).
    if (screen.blocked && place.active != null) SideEffect { place.close() }
}

/** Whether the bubble under the first link icon would cover the row of the set whose field has the cursor. */
private fun covers(place: HintPlace, density: Float, cursorSet: SetDraft?): Boolean {
    val row = cursorSet?.let { place.rows[it] } ?: return false
    val anchor = place.anchor ?: return false
    val height = (if (place.bubbleHeight > 0) place.bubbleHeight else (ESTIMATED_HEIGHT * density).toInt())
    val width = (AppTheme.workoutScreenHintWidth.value * density).toInt()
    val bubble = IntRect(anchor.right - width, anchor.bottom, anchor.right, anchor.bottom + height)
    return bubble.overlaps(row)
}

private val ESTIMATED_HEIGHT = 96.dp.value

/** The bubble of the hint on the screen, drawn over it under the first link icon; place it inside the box of that icon. */
@Composable
internal fun HintBubble(place: HintPlace) {
    val hint = place.active ?: return
    val text = textOf(hint)
    if (text.isEmpty()) return
    // Escape closes the hint also when no field has the focus (the scene's handler hears keys only while something has it): a passive
    // target of no size takes the focus then, and only then. A field that gets the cursor later takes the focus from it.
    val escape = remember { FocusRequester() }
    Box(
        Modifier.size(0.dp).focusRequester(escape)
            .onPreviewKeyEvent { event ->
                val isEscape = event.key == Key.Escape
                if (isEscape && event.type == KeyEventType.KeyUp) place.close()
                isEscape
            }
            .focusable()
            .clearAndSetSemantics {},
    )
    LaunchedEffect(hint) { if (!place.fieldHasCursor) escape.requestFocus() }
    AppPopup(remember { UnderAnchor(0) }, onDismissRequest = place::close) {
        Column(
            // The arrow at the icon, under the last 24 dp of the bubble's right edge: the middle of the 48 dp icon.
            Modifier.width(AppTheme.workoutScreenHintWidth).onSizeChanged { place.bubbleHeight = it.height },
            horizontalAlignment = Alignment.End,
        ) {
            val arrowColour = AppTheme.workoutScreenHintFill
            Box(
                Modifier.padding(end = 16.dp).size(AppTheme.workoutScreenHintArrow, AppTheme.workoutScreenHintArrow / 2)
                    .drawBehind {
                        val path = Path().apply {
                            moveTo(0f, size.height)
                            lineTo(size.width / 2, 0f)
                            lineTo(size.width, size.height)
                            close()
                        }
                        drawPath(path, arrowColour)
                    },
            )
            Row(
                Modifier
                    .width(AppTheme.workoutScreenHintWidth)
                    .heightIn(min = AppTheme.workoutScreenHintMinHeight)
                    .background(AppTheme.workoutScreenHintFill, RoundedCornerShape(AppTheme.workoutScreenHintRadius))
                    // The whole bubble is the button; it never takes the focus, and its tap reaches nothing under it (ARCH-010 D-7).
                    .focusProperties { canFocus = false }
                    .clickable(role = Role.Button) { place.close() }
                    // Read once by a screen reader when it appears (ARCH-010 §3.2).
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text,
                    modifier = Modifier.weight(1f),
                    style = AppTheme.body.toTextStyle(AppTheme.workoutScreenHintText).copy(fontSize = AppTheme.workoutScreenHintSize),
                )
                // The cross only shows that the bubble can be closed; it isn't in the accessibility tree.
                Image(
                    AppIcon.Close.image,
                    contentDescription = null,
                    modifier = Modifier.size(AppTheme.workoutScreenHintCross).clearAndSetSemantics {},
                    colorFilter = ColorFilter.tint(AppTheme.workoutScreenHintText),
                )
            }
        }
    }
}

/** Under the anchor, its right edge in line with the anchor's; kept inside the window. */
private class UnderAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = (anchorBounds.bottom + gap).coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height))
        return IntOffset(x, y)
    }
}

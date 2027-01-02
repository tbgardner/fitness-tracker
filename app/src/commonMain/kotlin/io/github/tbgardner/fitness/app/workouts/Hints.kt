package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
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
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.PopupPositionProvider
import io.github.tbgardner.fitness.app.LocalHintStore
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.AppPopup
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.app.ui.LocalScreenScroll
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.hint.Hint
import io.github.tbgardner.fitness.shared.hint.HintScreen
import io.github.tbgardner.fitness.shared.hint.hintToShow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The hints of the workout screen (ARCH-010 D-7, CP-010/US-6). The rule that picks the hint is the shared module's `hintToShow`; this
// file holds what is on the screen, shows the bubble over it, and stores a hint when it appears.

/** The hint state of the workout screen, for the sets that carry the anchor of a hint; `null` outside the workout screen. */
internal val LocalHintPlace = compositionLocalOf<HintPlace?> { null }

/** The words of a hint (ARCH-010 §3.2). */
private fun textOf(hint: Hint): String = when (hint) {
    Hint.Drop -> ScreenLabels.HINT_DROP
    Hint.NextField -> ScreenLabels.HINT_NEXT_FIELD
    Hint.AddSet -> ScreenLabels.HINT_ADD_SET
    Hint.Swipe -> ScreenLabels.HINT_SWIPE
    Hint.CloseKeyboard -> ScreenLabels.HINT_CLOSE_KEYBOARD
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

    /** The set whose link icon is the first on the screen. */
    var anchorSet by mutableStateOf<SetDraft?>(null)

    /** The set the hint about swiping stands at: the first set of the workout. */
    var swipeSet by mutableStateOf<SetDraft?>(null)

    /** The exercise with the cursor, whose plus below the sets the hint about adding a set points at when no keyboard bar is there. */
    var plusEntry by mutableStateOf<ExerciseDraft?>(null)

    /** The hint about adding a set stands at the add icon of the keyboard bar (else at the plus below the sets). */
    var addOnBar by mutableStateOf(false)

    /** Where the thing each hint points at stands in the window; a hint whose anchor isn't on the screen waits. */
    var anchors by mutableStateOf<Map<Hint, IntRect>>(emptyMap())
        private set

    fun anchorAt(hint: Hint, rect: IntRect) {
        if (anchors[hint] != rect) anchors = anchors + (hint to rect)
    }

    fun anchorGone(hint: Hint) {
        if (hint in anchors) anchors = anchors - hint
    }

    /** The bubble stands above its anchor, its arrow down: the icons of the keyboard bar. Else under it, the arrow up. */
    fun above(hint: Hint): Boolean = when (hint) {
        Hint.NextField, Hint.CloseKeyboard -> true
        Hint.AddSet -> addOnBar
        Hint.Drop, Hint.Swipe -> false
    }

    /** Where the rows of the sets stand; read only when a hint is about to appear, so no state. */
    val rows = HashMap<SetDraft, IntRect>()

    /** The set whose field has the cursor; when its row moves, the test whether a bubble covers it is made again. */
    var cursorSet: SetDraft? = null

    fun rowAt(set: SetDraft, rect: IntRect) {
        val before = rows.put(set, rect)
        if (before != rect && set === cursorSet && watching) layoutVersion++
    }

    /** A field of the screen has the cursor (and so the focus): then the scene's Escape handler hears the key. */
    var fieldHasCursor by mutableStateOf(false)

    /** A hint is on the screen or about to be: a moving row with the cursor is worth a new test whether it is covered. */
    var watching = false

    /** The hint on the screen covers the field with the cursor and can't be scrolled clear of it: it is not drawn until it can be. */
    var hidden by mutableStateOf(false)

    /** Counts the scrolls that the screen did to get a field out from under a bubble, so that the test is made again. */
    var layoutVersion by mutableIntStateOf(0)

    /** The height of the bubble as last drawn; an estimate until then. */
    var bubbleHeight by mutableStateOf(0)

    fun close() {
        active = null
    }
}

/**
 * Decides which hint is on the screen (ARCH-010 D-7): reads the store once, asks the rule when nothing is shown, and stores the hint as
 * it appears. [screen] holds the moments that the workout screen knows; the ones that come from the cursor, the keyboard and the first
 * set are added here. [cursor] is the field that has the cursor; a bubble that would cover its row waits, or the screen scrolls so that
 * the row stands above it. [firstSet] is the first set of the workout, in the phone layout (`null` in the wide one).
 */
@Composable
internal fun HintEffects(
    place: HintPlace,
    screen: HintScreen,
    anchorSet: SetDraft?,
    cursor: SetField?,
    anyCursor: Boolean,
    firstSet: SetDraft?,
    keyboardExpected: Boolean = true,
) {
    val store = LocalHintStore.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scroll = LocalScreenScroll.current
    val keyboardOpen = LocalKeyboardHeight.current() > 0.dp
    LaunchedEffect(store) { place.shown = store.read() }

    // The keyboard opens again (ARCH-010 D-7, "close keyboard"): an opening, after the hints about the next field and about adding a set
    // were shown, in this visit or an earlier one. It counts for that opening only.
    var wasOpen by remember { mutableStateOf(false) }
    var openingCounts by remember { mutableStateOf(false) }
    SideEffect {
        val shownNow = place.shown
        if (keyboardOpen && !wasOpen) openingCounts = shownNow != null && Hint.NextField in shownNow && Hint.AddSet in shownNow
        if (!keyboardOpen) openingCounts = false
        wasOpen = keyboardOpen
    }
    // The first set was filled in on this screen: a set that was filled when the screen opened (a saved workout) doesn't count.
    val filled = firstSet != null && firstSet.isComplete
    var seenEmpty by remember { mutableStateOf<SetDraft?>(null) }
    SideEffect {
        if (firstSet != null && !filled) seenEmpty = firstSet
    }
    val barShown = keyboardOpen && anyCursor
    SideEffect {
        place.anchorSet = anchorSet
        place.cursorSet = cursor?.set
        place.swipeSet = firstSet
        place.fieldHasCursor = anyCursor
        place.addOnBar = barShown && cursor != null
        place.plusEntry = cursor?.entry
    }
    // A phone's keyboard comes some frames after the cursor: the hint about adding a set, at the plus, waits for the bar, so that the
    // one about the next field comes first (CP-010/US-6.AC-7).
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(cursor?.set, barShown) {
        settled = barShown || !keyboardExpected
        if (!settled && cursor != null) {
            delay(KEYBOARD_SETTLES_MILLIS)
            settled = true
        }
    }
    val moments = screen.copy(
        fieldHasCursorWithBar = barShown && cursor != null,
        cursorInLastSet = cursor != null && (barShown || settled) && cursor.entry.sets.lastOrNull() === cursor.set,
        firstSetFilled = filled && seenEmpty === firstSet,
        keyboardOpenedAgain = barShown && openingCounts,
    )
    val shown = place.shown
    val candidate = if (shown == null || place.active != null) null else hintToShow(shown, moments)
    // It waits until the thing it points at is on the screen, and while it would cover the field with the cursor.
    val covered = candidate != null && covers(place, density.density, candidate, cursor?.set)
    val waiting = candidate != null && (place.anchors[candidate] == null || covered)
    // A bubble above the keyboard bar that would cover the field: the screen scrolls so that the field stands above it, where it can.
    // Also while it is on the screen: the keyboard and the screen's own scrolling move the field under it.
    val onScreen = place.active
    val coveredOnScreen = onScreen != null && covers(place, density.density, onScreen, cursor?.set)
    val toClear = onScreen ?: candidate
    SideEffect { place.watching = toClear != null }
    LaunchedEffect(toClear, covered || coveredOnScreen, place.layoutVersion) {
        if (toClear == null || !(covered || coveredOnScreen)) {
            place.hidden = false
            return@LaunchedEffect
        }
        var moved = 0f
        val row = cursor?.set?.let { place.rows[it] }
        val anchor = place.anchors[toClear]
        if (place.above(toClear) && scroll != null && row != null && anchor != null) {
            val bubbleTop = anchor.top - bubbleHeightOf(place, density.density)
            moved = scroll.scrollBy((row.bottom - bubbleTop).toFloat())
            if (moved != 0f) {
                // After the rows have been laid out again.
                withFrameNanos {}
                withFrameNanos {}
                place.layoutVersion++
            }
        }
        // A bubble on the screen that covers the field and can't be cleared of it waits (D-7): it is hidden, not closed.
        if (moved == 0f && coveredOnScreen) place.hidden = true
    }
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

private fun bubbleHeightOf(place: HintPlace, density: Float): Int =
    if (place.bubbleHeight > 0) place.bubbleHeight else (ESTIMATED_HEIGHT * density).toInt()

/** Whether the bubble of [hint] would cover the row of the set whose field has the cursor. */
private fun covers(place: HintPlace, density: Float, hint: Hint, cursorSet: SetDraft?): Boolean {
    val row = cursorSet?.let { place.rows[it] } ?: return false
    val anchor = place.anchors[hint] ?: return false
    val height = bubbleHeightOf(place, density)
    val width = (AppTheme.workoutScreenHintWidth.value * density).toInt()
    val left = maxOf(0, anchor.right - width)
    val bubble = if (place.above(hint)) {
        IntRect(left, anchor.top - height, left + width, anchor.top)
    } else {
        IntRect(left, anchor.bottom, left + width, anchor.bottom + height)
    }
    return bubble.overlaps(row)
}

private const val KEYBOARD_SETTLES_MILLIS = 600L

private val ESTIMATED_HEIGHT = 96.dp.value

/**
 * Reports where [hint]'s anchor stands, while this is in the composition: the box that this modifier is on is what the bubble points at.
 */
internal fun Modifier.hintAnchor(place: HintPlace?, hint: Hint): Modifier =
    if (place == null) this else this.onGloballyPositioned { place.anchorAt(hint, IntRect(it.positionInWindow().round(), it.size)) }

/** Takes the anchor of [hint] from the screen when the thing it points at leaves. */
@Composable
internal fun HintAnchorLifetime(place: HintPlace?, hint: Hint, key: Any?) {
    DisposableEffect(place, hint, key) { onDispose { place?.anchorGone(hint) } }
}

/**
 * The bubble of [hint] while it is the one on the screen, drawn over the screen at its anchor: place it inside the box of the thing it
 * points at. Under the anchor with the arrow up, or above it with the arrow down (see [HintPlace.above]).
 */
@Composable
internal fun HintBubble(place: HintPlace, hint: Hint = Hint.Drop) {
    if (place.active != hint || place.hidden) return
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
    val above = place.above(hint)
    val position = remember(above) { NearAnchor(above) }
    AppPopup(position, onDismissRequest = place::close) {
        Column(
            Modifier.width(AppTheme.workoutScreenHintWidth).onSizeChanged { place.bubbleHeight = it.height },
            horizontalAlignment = Alignment.End,
        ) {
            val arrowColour = AppTheme.workoutScreenHintFill
            // The arrow stands at the middle of the anchor, as far as the bubble reaches (it is kept inside the window).
            val arrow: @Composable () -> Unit = {
                Box(
                    Modifier.fillMaxWidth().height(AppTheme.workoutScreenHintArrow / 2).drawBehind {
                        val width = AppTheme.workoutScreenHintArrow.toPx()
                        val middle = position.arrowMiddle.intValue.toFloat().coerceIn(
                            width / 2 + 8.dp.toPx(),
                            size.width - width / 2 - 8.dp.toPx(),
                        )
                        val path = Path().apply {
                            if (above) {
                                moveTo(middle - width / 2, 0f)
                                lineTo(middle + width / 2, 0f)
                                lineTo(middle, size.height)
                            } else {
                                moveTo(middle - width / 2, size.height)
                                lineTo(middle, 0f)
                                lineTo(middle + width / 2, size.height)
                            }
                            close()
                        }
                        drawPath(path, arrowColour)
                    },
                )
            }
            if (!above) arrow()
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
            if (above) arrow()
        }
    }
}

/**
 * Under the anchor (or above it), its right edge in line with the anchor's; kept inside the window. [arrowMiddle] is where the anchor's
 * middle is in the bubble, for the arrow.
 */
private class NearAnchor(private val above: Boolean) : PopupPositionProvider {
    val arrowMiddle = mutableIntStateOf(0)

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val wanted = if (above) anchorBounds.top - popupContentSize.height else anchorBounds.bottom
        val y = wanted.coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height))
        val middle = anchorBounds.center.x - x
        if (arrowMiddle.intValue != middle) arrowMiddle.intValue = middle
        return IntOffset(x, y)
    }
}

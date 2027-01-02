@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.ui.AlignedToAnchor
import io.github.tbgardner.fitness.app.ui.AppPopup
import io.github.tbgardner.fitness.app.ui.rememberReducedMotion
import io.github.tbgardner.fitness.app.ui.theme.AppTextStyle
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.rest.Rest
import io.github.tbgardner.fitness.shared.rest.canAdd
import io.github.tbgardner.fitness.shared.rest.remainingSeconds
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The words of the rest row (ARCH-006 §3.2). */
internal object RestRowLabels {
    const val TIME_LEFT = "Rest, time left"
    const val REST_OVER = "Rest over"
    const val LESS = "15 seconds less"
    const val MORE = "15 seconds more"
    const val LESS_DRAWN = "−15"
    const val MORE_DRAWN = "+15"
    const val RESTART = "Restart"
    const val SKIP = "Skip"
}

/**
 * The place of the rest row under set [number] of an exercise (UXD-006 §5): it shows the row when the rest of the keeper follows
 * this set of this exercise, and, when that set was removed, under the last set. Its own scope reads the rest, so a rest that
 * starts or changes recomposes these small places and not the sets.
 */
@Composable
internal fun RestRowSlot(keeper: RestKeeper, sight: RestSight, workoutId: String, exerciseId: String, number: Int, setCount: Int) {
    val rest = keeper.rest ?: return
    if (rest.workoutId == workoutId &&
        rest.exerciseId == exerciseId &&
        number == rest.setNumber.coerceAtMost(setCount)
    ) {
        // While the row is out of sight the bar stands in for it: its place stays as tall as the row, so that it goes on being
        // measured and the sets don't move, but nothing of the row is composed: it is not drawn, takes no taps and is not in the
        // accessibility tree, not even the unmerged one (ARCH-006 §3.2).
        DisposableEffect(sight) {
            onDispose {
                sight.measured = false
                sight.visible = 1f
            }
        }
        val measure = Modifier.onGloballyPositioned {
            sight.visible = visibleShare(it)
            sight.measured = true
        }
        if (sight.rowOutOfSight) {
            Spacer(measure.fillMaxWidth().height(AppTheme.restTimerRowHeight))
        } else {
            RestRow(rest, keeper, measure)
        }
    }
}

/**
 * Whether the rest row of the workout is in sight (UXD-006 §3): the share of the row that is visible, once it was measured. Less
 * than half of it, or no row because its exercise was removed, puts the rest in the bar.
 */
internal class RestSight {
    var measured by mutableStateOf(false)
    var visible by mutableStateOf(1f)

    /** The row exists and less than half of it is visible. */
    val rowOutOfSight: Boolean get() = measured && visible < SIGHT_MIN

    /** The bar stands in for the row: [rowExists] says whether the workout has a place for the row at all. */
    fun outOfSight(rowExists: Boolean): Boolean = !rowExists || rowOutOfSight
}

/** The least share of the row that keeps it as the row (UXD-006 §3: "less than half of the row is visible"). */
private const val SIGHT_MIN = 0.5f

/** The share of the height of the row at [coordinates] that is inside what clips it: the scrolling area and the keyboard. */
private fun visibleShare(coordinates: LayoutCoordinates): Float {
    val height = coordinates.size.height
    if (height <= 0 || !coordinates.isAttached) return 1f
    return (coordinates.boundsInWindow().height / height).coerceIn(0f, 1f)
}

/**
 * The bar that stands for the rest row while it is out of sight (UXD-006 §3): the same row, above "Save workout" or directly above
 * the keyboard. Nothing is shown while the row is in sight, so that only one of the two is in the accessibility tree.
 */
@Composable
internal fun RestBar(keeper: RestKeeper, sight: RestSight, rowExists: Boolean, modifier: Modifier = Modifier) {
    val rest = keeper.rest ?: return
    if (sight.outOfSight(rowExists)) RestRow(rest, keeper, modifier, inCard = false)
}

/**
 * The bar of an over rest on the screens that are not the workout (UXD-006 §3, ARCH-006 §3.2): Calendar, PRs, Profile and the
 * exercise picker. While the rest runs, nothing is shown. Once it is over, one lime button "Rest over" flashes like the row does
 * and opens the workout through [onOpen]. It is announced once as an alert.
 */
@Composable
internal fun RestOverBar(keeper: RestKeeper, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val rest = keeper.rest ?: return
    val now = rememberNow(rest)
    if (rest.remainingSeconds(now) != 0) return
    RestOverRow(
        modifier.clickable(role = Role.Button, onClick = onOpen),
        inCard = false,
        flashFrom = keeper.reachedZeroAt(rest),
    ) {}
}

/**
 * The time of now, read from the app's clock again when the displayed second of [rest] changes, until it is over; the time left is
 * always the end moment minus now (ARCH-006 D-1), never counted down. Nothing runs once the rest is over.
 */
@Composable
private fun rememberNow(rest: Rest): Instant {
    val clock = LocalClock.current
    var tick by remember(rest) { mutableStateOf(clock.now()) }
    LaunchedEffect(clock, rest) {
        while (true) {
            val now = clock.now()
            tick = now
            val left = (rest.endsAt - now).inWholeMilliseconds
            if (left <= 0) break
            // Until the rounded-up second changes.
            delay(((left % 1000).let { if (it == 0L) 1000L else it } + 1).milliseconds)
        }
    }
    // Read at every composition, so that what is drawn is never older than the clock.
    return maxOf(tick, clock.now())
}

/** The part of the line that is left: the time left over the rest's length, between 0 and 1. */
internal fun lineLeft(rest: Rest, now: Instant): Float {
    val total = rest.lengthSeconds * 1000f
    if (total <= 0f) return 0f
    return ((rest.endsAt - now).inWholeMilliseconds / total).coerceIn(0f, 1f)
}

/**
 * The rest row (UXD-006 §3, ARCH-006 §3.2): a thin line at the top edge that shrinks to the left, the time left as "m:ss", rounded
 * up, and the four buttons, over the full width of its card. The group "Rest, time left" carries the time as its value. Once the
 * time is zero the row is lime and says "Rest over", with the restart button only (still without the flash).
 */
@Composable
internal fun RestRow(rest: Rest, keeper: RestKeeper, modifier: Modifier = Modifier, inCard: Boolean = true) {
    val clock = LocalClock.current
    val now = rememberNow(rest)
    val left = rest.remainingSeconds(now)
    if (left == 0) {
        RestOverRow(modifier, inCard, flashFrom = keeper.reachedZeroAt(rest)) {
            RestIconButton(RestRowLabels.RESTART, RestIcon.Restart) { keeper.restart(clock.now()) }
        }
        return
    }
    Box(
        modifier
            .acrossCard(inCard)
            .height(AppTheme.restTimerRowHeight)
            .background(AppTheme.restTimerRowFill),
    ) {
        Box(Modifier.fillMaxWidth().height(AppTheme.restTimerProgressHeight).background(AppTheme.restTimerProgressTrack)) {
            Box(Modifier.fillMaxWidth(lineLeft(rest, now)).fillMaxHeight().background(AppTheme.restTimerProgressFill))
        }
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTheme.restTimerButtonGap),
        ) {
            Box(
                Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                    contentDescription = RestRowLabels.TIME_LEFT
                    stateDescription = restTimeText(left)
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    restTimeText(left),
                    style = restTimeStyle().toTextStyle(AppTheme.text),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            RestStepButton(RestRowLabels.LESS_DRAWN, RestRowLabels.LESS, enabled = true) { keeper.takeOff(clock.now()) }
            RestStepButton(RestRowLabels.MORE_DRAWN, RestRowLabels.MORE, enabled = canAdd(rest, now)) { keeper.add(clock.now()) }
            RestIconButton(RestRowLabels.RESTART, RestIcon.Restart) { keeper.restart(clock.now()) }
            RestIconButton(RestRowLabels.SKIP, RestIcon.Skip) { keeper.skip() }
        }
    }
}

/** The padding of the card the row stands in; the row is drawn across it, over the full width of the card (UXD-006 §3). */
private val CardPadding = 16.dp

/** Measures the row [CardPadding] wider on each side than the space it is given, and places it across the card's full width. */
private fun Modifier.acrossCard(inCard: Boolean): Modifier {
    // The bar at the bottom stands in no card: it is as wide as the space it is given.
    if (!inCard) return fillMaxWidth()
    return layout { measurable, constraints ->
        val extra = CardPadding.roundToPx() * 2
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
    }
}

/** The row after the end (UXD-006 §3): lime, "Rest over" in the colour on lime, announced once as an alert, and [button]. */
@Composable
private fun RestOverRow(modifier: Modifier, inCard: Boolean, flashFrom: Instant?, button: @Composable () -> Unit) {
    // Only this row reads the flash: it alone redraws while it flashes (UXD-006 §3). The flash follows the moment the zero was
    // reached, not the row's own start, so that the row and the bar standing in for it never begin it again.
    val dark = flashIsDark(flashFrom)
    Row(
        modifier
            .acrossCard(inCard)
            .height(AppTheme.restTimerRowHeight)
            .background(if (dark) AppTheme.restTimerFlashFill else AppTheme.restTimerOverFill)
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.restTimerButtonGap),
    ) {
        BasicText(
            RestRowLabels.REST_OVER,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive },
            style = restTimeStyle().copy(
                size = AppTheme.restTimerOverSize,
                lineHeight = AppTheme.restTimerOverSize,
            ).toTextStyle(if (dark) AppTheme.restTimerFlashText else AppTheme.restTimerOverText),
            maxLines = 1,
            softWrap = false,
        )
        button()
    }
}

/** How long the flash lasts: [AppTheme.restTimerFlashCount] flashes, each a dark and a lime phase (UXD-006-theme `rest_timer.flash`). */
private val FlashPhase = (AppTheme.restTimerFlashOnMs + AppTheme.restTimerFlashOffMs)
private val FlashLength = FlashPhase * AppTheme.restTimerFlashCount

/** Whether the row is in the dark phase of its flash now; false without a flash, with reduced motion and after the flash. */
@Composable
private fun flashIsDark(from: Instant?): Boolean {
    val clock = LocalClock.current
    val reduced = rememberReducedMotion()
    if (from == null || reduced) return false
    var now by remember(from) { mutableStateOf(clock.now()) }
    LaunchedEffect(from, clock) {
        while (true) {
            val elapsed = (clock.now() - from).inWholeMilliseconds
            now = clock.now()
            if (elapsed >= FlashLength) break
            // Until the next change of phase.
            delay((AppTheme.restTimerFlashOnMs - elapsed % AppTheme.restTimerFlashOnMs).coerceAtLeast(1L).milliseconds)
        }
    }
    val elapsed = (maxOf(now, clock.now()) - from).inWholeMilliseconds
    return elapsed in 0 until FlashLength && elapsed % FlashPhase < AppTheme.restTimerFlashOnMs
}

private enum class RestIcon { Restart, Skip }

/** A round 48 dp button with the drawn text [drawn] ("−15", "+15") and the label [label] for screen readers. */
@Composable
private fun RestStepButton(drawn: String, label: String, enabled: Boolean, onTap: () -> Unit) {
    RestButton(label, enabled, onTap) {
        BasicText(
            drawn,
            style = AppTheme.bodyStrong.toTextStyle(if (enabled) AppTheme.text else AppTheme.textMuted).copy(
                fontSize = AppTheme.restTimerButtonStepLabel,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun RestIconButton(label: String, icon: RestIcon, onTap: () -> Unit) {
    val ink = AppTheme.text
    RestButton(label, enabled = true, onTap = onTap, tooltip = label) {
        Canvas(Modifier.size(AppTheme.restTimerButtonIcon)) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = w / 12f, cap = StrokeCap.Round)
            when (icon) {
                RestIcon.Restart -> {
                    // A round arrow: an open circle with a head at its end.
                    drawArc(
                        ink,
                        startAngle = -60f,
                        sweepAngle = 300f,
                        useCenter = false,
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(
                            w * 0.72f,
                            h * 0.72f,
                        ),
                        style = stroke,
                    )
                    val head = Path().apply {
                        moveTo(w * 0.5f, h * 0.0f)
                        lineTo(w * 0.78f, h * 0.2f)
                        lineTo(w * 0.46f, h * 0.34f)
                        close()
                    }
                    drawPath(head, ink)
                }
                // The "next track" sign: a triangle with a bar after it.
                RestIcon.Skip -> {
                    val tri = Path().apply {
                        moveTo(w * 0.14f, h * 0.18f)
                        lineTo(w * 0.70f, h * 0.5f)
                        lineTo(w * 0.14f, h * 0.82f)
                        close()
                    }
                    drawPath(tri, ink)
                    drawLine(ink, Offset(w * 0.84f, h * 0.18f), Offset(w * 0.84f, h * 0.82f), strokeWidth = w / 9f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

/**
 * A round button of the rest row in a 48 dp touch target. Like "Drop" and the rest time, it takes no focus from a field being
 * edited by a tap: leaving that field would add the next set. [tooltip] shows its name while the mouse rests on it (the web).
 */
@Composable
private fun RestButton(label: String, enabled: Boolean, onTap: () -> Unit, tooltip: String? = null, content: @Composable () -> Unit) {
    val latest by rememberUpdatedState(onTap)
    var hovered by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(AppTheme.restTimerButtonSize)
            .background(AppTheme.restTimerButtonFill, CircleShape)
            .onKeyEvent { event ->
                val taps = event.key == Key.Enter || event.key == Key.Spacebar
                if (enabled && taps && event.type == KeyEventType.KeyUp) latest()
                taps
            }
            .focusable()
            .pointerInput(enabled) { detectTapGestures { if (enabled) latest() } }
            .pointerInput(tooltip) {
                if (tooltip == null) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> hovered = false
                        }
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (enabled) latest()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (hovered && tooltip != null) {
            val lift = with(LocalDensity.current) { TOOLTIP_LIFT.roundToPx() }
            AppPopup(AlignedToAnchor(Alignment.TopCenter, IntOffset(0, -lift))) {
                BasicText(
                    tooltip,
                    modifier = Modifier.background(
                        AppTheme.surfaceRaised,
                        RoundedCornerShape(10.dp),
                    ).padding(horizontal = 8.dp, vertical = 4.dp),
                    style = AppTheme.small.toTextStyle(AppTheme.text),
                )
            }
        }
    }
}

private val TOOLTIP_LIFT = 56.dp

private fun restTimeStyle() = AppTextStyle(
    role = AppTheme.restTimerTimeFamily,
    size = AppTheme.restTimerTimeSize,
    weight = AppTheme.restTimerTimeWeight,
    lineHeight = (AppTheme.restTimerTimeSize.value * AppTheme.restTimerTimeLineHeight).sp,
    upperCase = false,
    tracking = 0.sp,
)

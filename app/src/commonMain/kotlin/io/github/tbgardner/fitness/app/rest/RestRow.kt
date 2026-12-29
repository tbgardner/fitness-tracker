@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.ui.theme.AppTextStyle
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.rest.Rest
import io.github.tbgardner.fitness.shared.rest.remainingSeconds
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The words of the rest row (ARCH-006 §3.2). */
internal object RestRowLabels {
    const val TIME_LEFT = "Rest, time left"
}

/**
 * The place of the rest row under set [number] of an exercise (UXD-006 §5): it shows the row when the rest of the keeper follows
 * this set of this exercise, and, when that set was removed, under the last set. Its own scope reads the rest, so a rest that
 * starts or changes recomposes these small places and not the sets.
 */
@Composable
internal fun RestRowSlot(keeper: RestKeeper, workoutId: String, exerciseId: String, number: Int, setCount: Int) {
    val rest = keeper.rest ?: return
    if (rest.workoutId == workoutId && rest.exerciseId == exerciseId && number == rest.setNumber.coerceAtMost(setCount)) RestRow(rest)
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
 * The rest row (UXD-006 §3, ARCH-006 §3.2): a thin line at the top edge that shrinks to the left, and the time left as "m:ss",
 * rounded up, over the full width of its card. The group "Rest, time left" carries the time as its value.
 */
@Composable
internal fun RestRow(rest: Rest, modifier: Modifier = Modifier) {
    val now = rememberNow(rest)
    val text = restTimeText(rest.remainingSeconds(now))
    Box(
        modifier
            .fillMaxWidth()
            .height(AppTheme.restTimerRowHeight)
            .background(AppTheme.restTimerRowFill)
            .semantics(mergeDescendants = true) {
                contentDescription = RestRowLabels.TIME_LEFT
                stateDescription = text
            },
    ) {
        Box(Modifier.fillMaxWidth().height(AppTheme.restTimerProgressHeight).background(AppTheme.restTimerProgressTrack)) {
            Box(Modifier.fillMaxWidth(lineLeft(rest, now)).fillMaxHeight().background(AppTheme.restTimerProgressFill))
        }
        BasicText(
            text,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            style = restTimeStyle().toTextStyle(AppTheme.text),
        )
    }
}

private fun restTimeStyle() = AppTextStyle(
    role = AppTheme.restTimerTimeFamily,
    size = AppTheme.restTimerTimeSize,
    weight = AppTheme.restTimerTimeWeight,
    lineHeight = (AppTheme.restTimerTimeSize.value * AppTheme.restTimerTimeLineHeight).sp,
    upperCase = false,
    tracking = 0.sp,
)

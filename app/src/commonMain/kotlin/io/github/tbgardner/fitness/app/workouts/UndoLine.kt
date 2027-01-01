@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.ui.screenReaderRunning
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.calculation.setText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The word of the button of the line (ARCH-010 §3.2). */
internal const val UNDO = "Undo"

/**
 * The last removal, kept in memory only (ARCH-010 D-5): [removed] is the set itself with its place and its drop marks, or, when an
 * exercise was removed, [exercise] is the exercise itself with its sets, its place and whether it was open; [restNumber] is
 * the set number the running rest had (with the start of that rest, so that only the same rest gets it back), and [at] is the moment of
 * the removal on the app's clock. Not a data class: each removal is a new one.
 */
internal class LastRemoval(
    val entry: ExerciseDraft,
    val removed: RemovedSet?,
    val text: String,
    val restStartedAt: Instant?,
    val restNumber: Int?,
    val at: Instant,
    val exercise: RemovedExercise? = null,
)

/**
 * "<exercise name> removed" (ARCH-010 §3.2).
 */
internal fun removedExerciseLine(entry: ExerciseDraft): String = "${entry.exercise.name} removed"

/**
 * "<reps> × <kg> removed", for example "8 × 92.5 removed" (ARCH-010 §3.2); for a half-filled set only what is there, "8 reps removed" or
 * "92.5 kg removed". Null for an empty set: it is removed without a line (CP-010/BR-1).
 */
internal fun removedLineOf(set: SetDraft): String? {
    if (set.isEmpty) return null
    val reps = repsOf(set.reps)
    val weight = weightOf(set.weight, set.bodyweight)
    val typedReps = set.reps.trim()
    val typedWeight = set.weight.trim()
    val text = when {
        reps != null && weight != null -> setText(reps, weight)
        typedReps.isNotEmpty() && typedWeight.isNotEmpty() -> "$typedReps × $typedWeight"
        typedReps.isNotEmpty() -> if (reps == 1) "1 rep" else "$typedReps reps"
        else -> "$typedWeight kg"
    }
    return "$text removed"
}

/**
 * How long the line stays, in the app's clock (ARCH-010 D-5, CP-010/BR-1): 10 seconds. With a screen reader: on Android the phone's
 * recommended time for messages ([LocalAccessibilityManager]); on iPhones, while VoiceOver runs, no time at all (null): the line stays
 * until it is used or something else ends it. The web can't know, so it keeps 10 seconds. It is asked once for each removal.
 */
@Composable
private fun rememberUndoMillis(removal: LastRemoval?): Long? {
    val manager = LocalAccessibilityManager.current
    val seconds = AppTheme.workoutScreenUndoSeconds * 1000L
    return remember(removal) {
        if (screenReaderRunning()) {
            null
        } else {
            manager?.calculateRecommendedTimeoutMillis(seconds, containsIcons = false, containsText = true, containsControls = true)
                ?: seconds
        }
    }
}

/**
 * Ends [removal] when its time is up (10 seconds of the app's clock), and as soon as "Undo" is impossible ([possible] false). On the web the
 * time is not up while the mouse or the keyboard focus is on the line ([held]).
 */
@Composable
internal fun UndoTimer(removal: LastRemoval?, possible: Boolean, held: () -> Boolean, onEnd: () -> Unit) {
    val clock = LocalClock.current
    val millis = rememberUndoMillis(removal)
    val end = rememberUpdatedState(onEnd)
    LaunchedEffect(removal, possible) {
        if (removal == null) return@LaunchedEffect
        if (!possible) {
            end.value()
            return@LaunchedEffect
        }
        // A running screen reader on iPhones: the line stays until it is used or something else ends it (ARCH-010 D-5).
        if (millis == null) return@LaunchedEffect
        while (true) {
            val left = millis - (clock.now() - removal.at).inWholeMilliseconds
            if (left <= 0) break
            delay(left.milliseconds)
        }
        // The mouse or the keyboard focus is on the line: it stays until they leave it.
        if (held()) snapshotFlow(held).first { !it }
        end.value()
    }
}

/**
 * The line after removing (UXD-010 §3): a light bar with what was removed and "Undo", 8 dp clear of what is below it. The text is
 * announced once; "Undo" is a button of at least 48 dp. [source] tells whether the mouse or the focus is on it.
 */
@Composable
internal fun UndoLine(text: String, source: MutableInteractionSource, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val margin = AppTheme.workoutScreenUndoMargin
    Row(
        modifier.fillMaxWidth().padding(horizontal = AppTheme.workoutScreenMargin, vertical = margin)
            .heightIn(min = AppTheme.workoutScreenUndoHeight)
            .background(AppTheme.workoutScreenUndoFill, RoundedCornerShape(AppTheme.workoutScreenUndoRadius))
            .hoverable(source).padding(start = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text,
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = AppTheme.body.toTextStyle(AppTheme.workoutScreenUndoText),
        )
        Row(
            Modifier.heightIn(min = AppTheme.touchTargetMin).clickable(interactionSource = source, indication = null, role = Role.Button) {
                onUndo()
            }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(UNDO, style = AppTheme.bodyStrong.toTextStyle(AppTheme.workoutScreenUndoText))
        }
    }
}

/** Whether the mouse or the keyboard focus is on the line of [source]. */
@Composable
internal fun rememberUndoHeld(): Pair<MutableInteractionSource, () -> Boolean> {
    val source = remember { MutableInteractionSource() }
    val hovered = source.collectIsHoveredAsState()
    val focused = source.collectIsFocusedAsState()
    return source to { hovered.value || focused.value }
}

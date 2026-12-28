package io.github.tbgardner.fitness.app.rest

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.rest.MAX_REST_SECONDS
import io.github.tbgardner.fitness.shared.rest.MIN_REST_SECONDS
import io.github.tbgardner.fitness.shared.rest.stepRestTime

/** Whole seconds as a rest time is drawn: 180 is "3:00", 15 is "0:15" (ARCH-006 §3.2). */
internal fun restTimeText(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** The words of the rest time of an exercise (ARCH-006 §3.2, UXD-006 §5). */
internal object RestTimeLabels {
    const val ROW = "Rest time"
    const val LESS = "15 seconds less"
    const val MORE = "15 seconds more"
    const val LESS_DRAWN = "−15"
    const val MORE_DRAWN = "+15"

    fun of(exercise: String) = "Rest time of $exercise"

    fun chip(exercise: String, seconds: Int) = "${of(exercise)}: ${restTimeText(seconds)}"

    fun kept(exercise: String) = "Kept for $exercise in your next workouts too."
}

/**
 * The rest time at the right of an exercise's name (UXD-006 §3): a round-cornered button in a 48 dp touch target. Like "Drop", it
 * takes no focus from a field being edited: leaving that field would add the next set.
 */
@Composable
internal fun RestTimeChip(exercise: String, seconds: Int, onClick: () -> Unit) {
    val latest by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(AppTheme.restTimerRestTimeChipRadius)
    Box(
        Modifier
            .heightIn(min = AppTheme.touchTargetMin)
            .widthIn(min = AppTheme.touchTargetMin)
            .onKeyEvent { event ->
                val taps = event.key == Key.Enter || event.key == Key.Spacebar
                if (taps && event.type == KeyEventType.KeyUp) latest()
                taps
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { latest() } }
            .clearAndSetSemantics {
                contentDescription = RestTimeLabels.chip(exercise, seconds)
                role = Role.Button
                onClick {
                    latest()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(
                min = AppTheme.restTimerRestTimeChipHeight,
            ).background(AppTheme.surfaceRaised, shape).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(restTimeText(seconds), style = AppTheme.bodyStrong.toTextStyle())
        }
    }
}

/**
 * The row under an exercise's name that changes its rest time (UXD-006 §3): minus, the time, plus, and the line that says it is
 * kept. Each tap is one step of 0:15 and counts at once; the minus is disabled at 0:15 and the plus at 10:00 (CP-006/BR-3).
 */
@Composable
internal fun RestTimeChangeRow(exercise: String, seconds: Int, onChange: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = RestTimeLabels.of(exercise) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(RestTimeLabels.ROW, style = AppTheme.label.toTextStyle(AppTheme.textMuted))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StepButton(RestTimeLabels.LESS_DRAWN, RestTimeLabels.LESS, seconds > MIN_REST_SECONDS) {
                onChange(stepRestTime(seconds, up = false))
            }
            BasicText(restTimeText(seconds), style = AppTheme.bodyStrong.toTextStyle())
            StepButton(RestTimeLabels.MORE_DRAWN, RestTimeLabels.MORE, seconds < MAX_REST_SECONDS) {
                onChange(stepRestTime(seconds, up = true))
            }
        }
        BasicText(RestTimeLabels.kept(exercise), style = AppTheme.small.toTextStyle(AppTheme.textMuted))
    }
}

@Composable
private fun StepButton(drawn: String, label: String, enabled: Boolean, onTap: () -> Unit) {
    val latest by rememberUpdatedState(onTap)
    Box(
        Modifier
            .size(AppTheme.restTimerButtonSize)
            .background(AppTheme.surfaceRaised, CircleShape) // the row stands on a card of `surface`, so the button needs the raised fill
            .onKeyEvent { event ->
                val taps = event.key == Key.Enter || event.key == Key.Spacebar
                if (enabled && taps && event.type == KeyEventType.KeyUp) latest()
                taps
            }
            .focusable()
            .pointerInput(enabled) { detectTapGestures { if (enabled) latest() } }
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
        BasicText(drawn, style = AppTheme.bodyStrong.toTextStyle(if (enabled) AppTheme.text else AppTheme.textMuted))
    }
}

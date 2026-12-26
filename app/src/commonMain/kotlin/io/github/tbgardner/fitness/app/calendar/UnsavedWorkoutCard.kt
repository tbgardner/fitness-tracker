package io.github.tbgardner.fitness.app.calendar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.rememberReducedMotion
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.app.workouts.UnsavedState
import io.github.tbgardner.fitness.app.workouts.UnsavedWorkout
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto

/**
 * What the calendar knows about the saves of the keeper (ARCH-005 D-6): the new workout that is being saved or is "Not saved",
 * the answer of the last save that was confirmed, how many were, and what "Try again" and "Open workout" do. [edit] is the saved
 * workout with unsaved changes, whose changes are being saved or were not saved, with its own "Try again" and "Open workout".
 */
internal class SaveView(
    val unsaved: UnsavedWorkout?,
    val answer: WorkoutDto?,
    val saved: Int,
    val onTryAgain: () -> Unit,
    val onOpen: () -> Unit,
    val edit: UnsavedWorkout? = null,
    val onTryAgainEdit: () -> Unit = {},
    val onOpenEdit: (String) -> Unit = {},
) {
    /** The workouts of the keeper that show a mark in their day's cell. */
    val marked: List<UnsavedWorkout> get() = listOfNotNull(unsaved, edit)
}

/** The listed workout of [this] answer: what the calendar shows for it before the month is loaded again. */
internal fun WorkoutDto.toSummary() = WorkoutSummaryDto(
    id = id,
    performedAt = performedAt,
    localDate = localDate,
    mainMuscleGroups = exercises.map { it.mainMuscleGroup }.distinct(),
    exerciseNames = exercises.map { it.exerciseName },
)

/**
 * The card of a workout that is being saved ("Saving workout…", then its time and exercises) or was not saved ("Not saved" on an
 * error border, with "Try again" and "Open workout"), UXD-005 §3 "Calendar, saving" and "Calendar, not saved". [card] puts it on
 * its own card (phones); the wide day panel is a card already.
 */
@Composable
internal fun UnsavedWorkoutCard(unsaved: UnsavedWorkout, onTryAgain: () -> Unit, onOpen: () -> Unit, card: Boolean) {
    val shape = RoundedCornerShape(AppTheme.cornerLarge)
    val failed = unsaved.state == UnsavedState.NotSaved
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (card) {
                    Modifier.background(AppTheme.surface, shape).then(
                        if (failed) Modifier.border(1.dp, AppTheme.error, shape) else Modifier,
                    ).padding(16.dp)
                } else {
                    if (failed) Modifier.border(1.dp, AppTheme.error, shape).padding(16.dp) else Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            if (failed) ScreenLabels.NOT_SAVED else ScreenLabels.SAVING_WORKOUT,
            style = AppTheme.title.toTextStyle(if (failed) AppTheme.error else AppTheme.text),
        )
        Line("${unsaved.time} · ${unsaved.exerciseNames.joinToString(", ")}")
        if (failed) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) { TextButton(ScreenLabels.TRY_AGAIN, onClick = onTryAgain) }
                Column(Modifier.weight(1f)) { TextButton(ScreenLabels.OPEN_WORKOUT, onClick = onOpen) }
            }
        }
    }
}

/**
 * The mark of a day cell for a workout that is being saved (a ring), was not saved (a warning sign) or has unsaved changes (a
 * pencil), drawn next to the dots.
 * Its words are the cell's label part (ARCH-005 §3.2), so the meaning never rests on colour alone (CP-005/US-3.AC-1).
 */
@Composable
internal fun SaveMark(state: UnsavedState, colour: Color) {
    // The ring turns; with reduced motion set on the device it stands still (UXD-005 §5).
    val turning = state == UnsavedState.Saving && !rememberReducedMotion()
    val angle = if (turning) {
        rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing))).value
    } else {
        0f
    }
    Canvas(Modifier.size(AppTheme.dot + 4.dp)) {
        val stroke = 1.5.dp.toPx()
        if (state == UnsavedState.Changes) {
            // A pencil: a slanted line with its tip.
            val tip = Offset(stroke, size.height - stroke)
            val end = Offset(size.width - stroke * 1.5f, stroke * 1.5f)
            drawLine(colour, tip, end, stroke * 2, StrokeCap.Round)
            drawLine(colour, tip, Offset(stroke, size.height - stroke * 4), stroke, StrokeCap.Round)
            drawLine(colour, tip, Offset(stroke * 4, size.height - stroke), stroke, StrokeCap.Round)
        } else if (state == UnsavedState.Saving) {
            // A ring with a gap: the ring of a save that is still running.
            drawArc(
                colour,
                startAngle = -60f + angle,
                sweepAngle = 280f,
                useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke, stroke),
                size = Size(size.width - 2 * stroke, size.height - 2 * stroke),
            )
        } else {
            // A triangle with an exclamation mark.
            val path = Path().apply {
                moveTo(size.width / 2, stroke)
                lineTo(size.width - stroke, size.height - stroke)
                lineTo(stroke, size.height - stroke)
                close()
            }
            drawPath(path, colour, style = Stroke(stroke, join = StrokeJoin.Round))
            drawLine(colour, Offset(size.width / 2, size.height * 0.4f), Offset(size.width / 2, size.height * 0.65f), stroke)
        }
    }
}

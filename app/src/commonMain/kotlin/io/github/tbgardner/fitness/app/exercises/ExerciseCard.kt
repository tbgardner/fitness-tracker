package io.github.tbgardner.fitness.app.exercises

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource

/**
 * An exercise of the picker as a card (CP-005/US-6): the muscle picture, the name and the muscle groups in words, and the details
 * button as an icon. Pressing the card chooses the exercise. The card reads its name and its groups, and nothing for the picture
 * (US-6.AC-4); the details button is outside it, so that the card is named by these two texts alone.
 */
@Composable
internal fun ExerciseCard(
    exercise: ExerciseDto,
    onChoose: () -> Unit,
    onDetails: () -> Unit,
    // 64 dp in the wide workout screen's exercise list (UXD-005 theme `muscle_picture`).
    pictureHeight: Dp = AppTheme.musclePictureHeight,
) {
    val corner = RoundedCornerShape(AppTheme.cornerLarge)
    Row(
        modifier = Modifier.fillMaxWidth().background(AppTheme.surface, corner).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = pictureHeight + 16.dp)
                .clickable(role = Role.Button, onClick = onChoose)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MusclePicture(exercise.mainMuscleGroup, exercise.secondaryMuscleGroup, pictureHeight)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(exercise.name, style = AppTheme.bodyStrong.toTextStyle(AppTheme.text))
                BasicText(
                    ScreenLabels.cardGroups(
                        exercise.mainMuscleGroup,
                        exercise.secondaryMuscleGroup,
                        custom = exercise.source == ExerciseSource.CUSTOM,
                    ),
                    style = AppTheme.small.toTextStyle(AppTheme.textMuted),
                )
            }
        }
        DetailsIconButton(ScreenLabels.detailsOf(exercise.name), onDetails)
    }
}

/** The details button: an "i" in a circle, named by [label] and at least as large as the touch target. */
@Composable
private fun DetailsIconButton(label: String, onClick: () -> Unit) {
    val colour = AppTheme.accent
    Box(
        modifier = Modifier
            .size(AppTheme.touchTargetMin)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = 2.dp.toPx()
            drawCircle(colour, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            drawLine(
                colour,
                Offset(size.width / 2, size.height * 0.46f),
                Offset(size.width / 2, size.height * 0.74f),
                stroke,
                StrokeCap.Round,
            )
            drawCircle(colour, radius = stroke * 0.7f, center = Offset(size.width / 2, size.height * 0.30f))
        }
    }
}

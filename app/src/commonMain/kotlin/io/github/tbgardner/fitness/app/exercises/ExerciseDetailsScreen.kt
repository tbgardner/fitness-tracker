package io.github.tbgardner.fitness.app.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.Dot
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.muscleGroupColour
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup

/** An exercise's main muscle group and, if set, its secondary one (SPEC-001/US-6.AC-3, the lines of DES-001 §3.2). */
@Composable
internal fun ExerciseDetailsScreen(exercise: ExerciseDto, onBack: () -> Unit) {
    TextButton(ScreenLabels.BACK, onClick = onBack)
    Title(exercise.name)
    // The two lines on a card (UXD-002 §3), each after its group's dot.
    Card {
        GroupLine(ScreenLabels.MAIN_MUSCLE_GROUP, exercise.mainMuscleGroup)
        exercise.secondaryMuscleGroup?.let { GroupLine(ScreenLabels.SECONDARY_MUSCLE_GROUP, it) }
    }
}

@Composable
private fun GroupLine(label: String, group: MuscleGroup) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing[1])) {
        Dot(muscleGroupColour(group))
        Line("$label: ${ScreenLabels.muscleGroup(group)}")
    }
}

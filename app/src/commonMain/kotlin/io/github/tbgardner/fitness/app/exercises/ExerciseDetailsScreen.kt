package io.github.tbgardner.fitness.app.exercises

import androidx.compose.runtime.Composable
import io.github.tbgardner.fitness.app.ui.BackLevel
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.ClosesOnBack
import io.github.tbgardner.fitness.app.ui.CoversTopBar
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.shared.api.ExerciseDto

/** An exercise's main muscle group and, if set, its secondary one (SPEC-001/US-6.AC-3, the lines of DES-001 §3.2). */
@Composable
internal fun ExerciseDetailsScreen(exercise: ExerciseDto, onBack: () -> Unit) {
    // Under the top bar the name is its title and "Back" is its icon, which the order of going back calls (ARCH-010 D-8).
    val inBar = CoversTopBar(exercise.name)
    ClosesOnBack(BackLevel.ExerciseScreen, true, onBack)
    if (!inBar) {
        TextButton(ScreenLabels.BACK, onClick = onBack)
        Title(exercise.name)
    }
    Card {
        Line("${ScreenLabels.MAIN_MUSCLE_GROUP}: ${ScreenLabels.muscleGroup(exercise.mainMuscleGroup)}")
        exercise.secondaryMuscleGroup?.let { Line("${ScreenLabels.SECONDARY_MUSCLE_GROUP}: ${ScreenLabels.muscleGroup(it)}") }
    }
}

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.app.exercises.ExercisePicker
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient

/**
 * Only the way into the exercise picker (DES-001 §3.2: "Log workout", then "Add exercise") and the names of the exercises
 * chosen. PLAN-001/TASK-41 builds the log-workout screen: date and time, sets and saving.
 */
@Composable
internal fun LogWorkoutScreen(apiClient: FitnessApiClient) {
    var chosen by remember { mutableStateOf(emptyList<ExerciseDto>()) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        ExercisePicker(
            apiClient,
            onChoose = { exercise ->
                if (chosen.none { it.id == exercise.id }) chosen = chosen + exercise
                picking = false
            },
            onClose = { picking = false },
        )
    } else {
        chosen.forEach { Line(it.name) }
        PrimaryButton(ScreenLabels.ADD_EXERCISE, enabled = true) { picking = true }
    }
}

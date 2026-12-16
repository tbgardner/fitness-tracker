package io.github.tbgardner.fitness.app.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.FilterChip
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.ListRow
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SecondaryButton
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.muscleGroupColour
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

/** What the picker shows. */
private sealed interface PickerPage {
    data object Search : PickerPage

    data class Details(val exercise: ExerciseDto) : PickerPage

    data object Create : PickerPage
}

/**
 * The exercise picker (SPEC-001/US-6): the catalogue and the user's own exercises as listExercises answers them, with the
 * search text and the muscle group filter (US-6.AC-2), an exercise's details (US-6.AC-3) and the create-exercise form
 * (US-7). The list is read once each time the picker opens; an exercise created here is added to it at once (US-7.AC-1).
 * The search text and the filter stay while the details or the form are shown.
 */
@Composable
internal fun ExercisePicker(apiClient: FitnessApiClient, onChoose: (ExerciseDto) -> Unit, onClose: () -> Unit) {
    var exercises by remember { mutableStateOf<List<ExerciseDto>?>(null) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var page by remember { mutableStateOf<PickerPage>(PickerPage.Search) }
    var text by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    // Raised to read the list again.
    var reads by remember { mutableStateOf(0) }

    LaunchedEffect(apiClient, reads) {
        failure = null
        try {
            exercises = apiClient.listExercises()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            failure = Res.string.auth_error_unexpected
        } catch (e: Throwable) {
            // Not only exceptions: the web's engine reports a failed request as an Error.
            failure = Res.string.auth_error_network
        }
    }

    when (val shown = page) {
        is PickerPage.Details -> ExerciseDetailsScreen(shown.exercise, onBack = { page = PickerPage.Search })
        PickerPage.Create ->
            CreateExerciseScreen(
                apiClient,
                existingNames = exercises.orEmpty().map { it.name },
                onCreated = { created ->
                    val listed = exercises
                    // Without a list to add it to (it could not be read), the list is read again.
                    if (listed == null) reads++ else exercises = listed + created
                    page = PickerPage.Search
                },
                onCancel = { page = PickerPage.Search },
            )
        PickerPage.Search -> {
            TextButton(ScreenLabels.CANCEL, onClick = onClose)
            LabelledField(ScreenLabels.SEARCH_EXERCISES, text, { text = it }, KeyboardType.Text)
            MuscleGroupFilters(group) { group = it }
            failure?.let { Message(it, isError = true) }
            filterExercises(exercises.orEmpty(), text, group).forEach { exercise ->
                ListRow(
                    title = exercise.name,
                    detail = ScreenLabels.muscleGroup(exercise.mainMuscleGroup),
                    onClick = { onChoose(exercise) },
                    actionText = ScreenLabels.DETAILS,
                    actionLabel = ScreenLabels.detailsOf(exercise.name),
                    onAction = { page = PickerPage.Details(exercise) },
                    dot = muscleGroupColour(exercise.mainMuscleGroup),
                )
            }
            // After the rows, as UXD-002 §3 lays the picker out.
            SecondaryButton(ScreenLabels.CREATE_EXERCISE) { page = PickerPage.Create }
        }
    }
}

/**
 * One filter per muscle group, as chips that wrap onto as many lines as the width needs (UXD-002 §3); at most one is on,
 * and pressing it again turns it off.
 */
@Composable
internal fun MuscleGroupFilters(selected: MuscleGroup?, onSelect: (MuscleGroup?) -> Unit) {
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing[1])) {
        MuscleGroup.entries.forEach { group ->
            FilterChip(
                text = ScreenLabels.muscleGroup(group),
                label = ScreenLabels.filter(group),
                selected = group == selected,
            ) { onSelect(group.takeUnless { it == selected }) }
        }
    }
}

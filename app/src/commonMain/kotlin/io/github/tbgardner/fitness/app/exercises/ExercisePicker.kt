package io.github.tbgardner.fitness.app.exercises

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.CardTitle
import io.github.tbgardner.fitness.app.ui.ChipRow
import io.github.tbgardner.fitness.app.ui.CoversTopBar
import io.github.tbgardner.fitness.app.ui.FilterChip
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.TopBarAction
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
internal fun ExercisePicker(
    apiClient: FitnessApiClient,
    onChoose: (ExerciseDto) -> Unit,
    // Null in the wide workout screen, where the list is a column that is always open (ARCH-005 D-9): nothing to close.
    onClose: (() -> Unit)?,
    compact: Boolean = false,
    // The title of the wide layout's list, with the plus "Create exercise" next to it (UXD-010 §3); null where a top bar has them.
    listTitle: String? = null,
    // False while the workout can't be changed (a save runs, or it is opened read-only): nothing can be chosen or created.
    enabled: Boolean = true,
) {
    var exercises by remember { mutableStateOf<List<ExerciseDto>?>(null) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var page by remember { mutableStateOf<PickerPage>(PickerPage.Search) }
    var text by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    // Raised to read the list again.
    var reads by remember { mutableStateOf(0) }

    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(apiClient, reads) {
        failure = null
        try {
            exercises = apiClient.listExercises()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            noticeRequired(e)
            failure = Res.string.auth_error_unexpected
        } catch (e: Throwable) {
            // Not only exceptions: the web's engine reports a failed request as an Error.
            failure = Res.string.auth_error_network
        }
    }

    if (listTitle != null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { CardTitle(listTitle) }
            if (page == PickerPage.Search) {
                IconButton(AppIcon.Plus, ScreenLabels.CREATE_EXERCISE, { page = PickerPage.Create }, enabled = enabled)
            }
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
            // Under the top bar: "Back" and the plus replace "Cancel" and the button (ARCH-010 §3.2); elsewhere they stay.
            val inBar = CoversTopBar(
                ScreenLabels.ADD_EXERCISE,
                TopBarAction(AppIcon.Plus, ScreenLabels.CREATE_EXERCISE, { page = PickerPage.Create }, enabled = enabled),
            )
            if (onClose != null && !inBar) TextButton(ScreenLabels.CANCEL, onClick = onClose)
            LabelledField(ScreenLabels.SEARCH_EXERCISES, text, { text = it }, KeyboardType.Text)
            MuscleGroupFilters(group) { group = it }
            if (!inBar && listTitle == null) PrimaryButton(ScreenLabels.CREATE_EXERCISE, enabled = enabled) { page = PickerPage.Create }
            failure?.let { Message(it, isError = true) }
            filterExercises(exercises.orEmpty(), text, group).forEach { exercise ->
                ExerciseCard(
                    exercise,
                    onChoose = { if (enabled) onChoose(exercise) },
                    onDetails = { page = PickerPage.Details(exercise) },
                    pictureHeight = if (compact) 64.dp else AppTheme.musclePictureHeight,
                )
            }
        }
    }
}

/** One filter per muscle group, wrapping onto more lines when the width needs it; at most one is on, and pressing it again turns it off. */
@Composable
internal fun MuscleGroupFilters(selected: MuscleGroup?, onSelect: (MuscleGroup?) -> Unit) {
    ChipRow {
        MuscleGroup.entries.forEach { group ->
            FilterChip(
                text = ScreenLabels.muscleGroup(group),
                label = ScreenLabels.filter(group),
                selected = group == selected,
            ) { onSelect(group.takeUnless { it == selected }) }
        }
    }
}

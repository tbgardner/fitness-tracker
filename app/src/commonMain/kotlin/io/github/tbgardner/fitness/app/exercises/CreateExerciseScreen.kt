package io.github.tbgardner.fitness.app.exercises

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.exercise_error_duplicate_name
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.BackLevel
import io.github.tbgardner.fitness.app.ui.BottomBar
import io.github.tbgardner.fitness.app.ui.ClosesOnBack
import io.github.tbgardner.fitness.app.ui.CoversTopBar
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SelectField
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.TopBarAction
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.validation.exerciseNameToSave
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * The create-exercise form (SPEC-001/US-7): a name, a main muscle group and an optional secondary one. [onCreated] gets
 * the exercise as the API saved it.
 */
@Composable
internal fun CreateExerciseScreen(
    apiClient: FitnessApiClient,
    existingNames: List<String>,
    onCreated: (ExerciseDto) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var main by remember { mutableStateOf<MuscleGroup?>(null) }
    var secondary by remember { mutableStateOf<MuscleGroup?>(null) }
    var problems by remember { mutableStateOf(emptyList<StringResource>()) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val noticeRequired = rememberNoticeReport()

    fun save() {
        problems = newExerciseProblems(name, main, secondary, existingNames)
        val chosenMain = main
        if (problems.isNotEmpty() || chosenMain == null) return
        saving = true
        val input = ExerciseInputDto(exerciseNameToSave(name), chosenMain, secondary)
        scope.launch {
            try {
                onCreated(apiClient.createExercise(input))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                noticeRequired(e)
                problems =
                    listOf(
                        if (e.error?.code == ErrorCode.DUPLICATE_NAME) {
                            Res.string.exercise_error_duplicate_name
                        } else {
                            Res.string.auth_error_unexpected
                        },
                    )
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                problems = listOf(Res.string.auth_error_network)
            }
            saving = false
        }
    }

    // Under the top bar: "Back" and the check mark "Save" replace "Cancel" and the button. Leaving drops the form, as "Cancel" did.
    val inBar = CoversTopBar(
        ScreenLabels.CREATE_EXERCISE,
        TopBarAction(AppIcon.Check, ScreenLabels.SAVE, ::save, enabled = !saving, main = true),
    )
    // Not while saving: leaving would drop the answer, and the list would miss the exercise.
    ClosesOnBack(BackLevel.ExerciseScreen, true) { if (!saving) onCancel() }
    if (!inBar) TextButton(ScreenLabels.CANCEL, enabled = !saving, onClick = onCancel)
    LabelledField(ScreenLabels.NAME, name, { name = it }, KeyboardType.Text)
    SelectField(ScreenLabels.MAIN_MUSCLE_GROUP, main, MuscleGroup.entries, ::groupText) { main = it }
    SelectField(ScreenLabels.SECONDARY_MUSCLE_GROUP, secondary, listOf(null) + MuscleGroup.entries, ::groupText) { secondary = it }
    problems.forEach { Message(it, isError = true) }
    if (!inBar) BottomBar { PrimaryButton(ScreenLabels.SAVE, enabled = !saving, onClick = ::save) }
}

private fun groupText(group: MuscleGroup?): String = group?.let(ScreenLabels::muscleGroup) ?: ScreenLabels.NO_MUSCLE_GROUP

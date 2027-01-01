package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.workout_delete_warning
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * The confirmation of deleting [workout] (SPEC-001/US-11.AC-2): it names the workout's date as "<day> <month> <yyyy>"
 * (DES-001 §3.2) and nothing is deleted until "Confirm deletion" is pressed. [onDeleted] is called once deleteWorkout is done.
 * Like the account deletion's, it is shown in place of the screen and not as a Compose `Dialog`, which the web's accessibility
 * tree keeps after it is closed.
 */
@Composable
internal fun DeleteWorkoutConfirmation(apiClient: FitnessApiClient, workout: WorkoutDto, onDeleted: () -> Unit, onCancel: () -> Unit) {
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val date = workout.performedAt.dateTime.date
    val dateText = "${date.day} ${MONTH_NAMES[date.month.ordinal]} ${date.year}"

    val noticeRequired = rememberNoticeReport()

    fun delete() {
        failure = null
        deleting = true
        scope.launch {
            try {
                apiClient.deleteWorkout(workout.id)
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                noticeRequired(e)
                // SA-2: DES-001 maps no message to this failure, so its catch-all.
                failure = Res.string.auth_error_unexpected
                deleting = false
            } catch (e: Throwable) {
                failure = Res.string.auth_error_network
                deleting = false
            }
        }
    }

    Title(ScreenLabels.DELETE_THIS_WORKOUT)
    Line(dateText)
    Message(Res.string.workout_delete_warning, isError = false)
    PrimaryButton(ScreenLabels.CONFIRM_DELETION, enabled = !deleting, onClick = ::delete)
    TextButton(ScreenLabels.CANCEL, enabled = !deleting, onClick = onCancel)
    failure?.let { Message(it, isError = true) }
}

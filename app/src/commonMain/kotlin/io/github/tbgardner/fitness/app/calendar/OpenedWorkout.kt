package io.github.tbgardner.fitness.app.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.workouts.LogWorkoutScreen
import io.github.tbgardner.fitness.app.workouts.WorkoutKeeper
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlinx.datetime.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/**
 * A workout opened from the calendar for viewing or editing (SPEC-001/US-8.AC-4): getWorkout, then the log-workout screen
 * with the workout's saved sets. [onSaved] is called once it is saved.
 */
@Composable
internal fun OpenedWorkout(
    apiClient: FitnessApiClient,
    workoutId: String,
    onSaved: () -> Unit,
    onDeleted: () -> Unit = onSaved,
    onCoversNavigation: (Boolean) -> Unit = {},
    cache: DayWorkoutCache = DayWorkoutCache(),
    // The keeper holds the changes to the workout, and runs the save (ARCH-005 D-6); without it the screen saves by itself.
    keeper: WorkoutKeeper? = null,
    onDiscarded: () -> Unit = {},
    onSaving: (LocalDate) -> Unit = { onSaved() },
    wide: Boolean = false,
) {
    var workout by remember(workoutId) { mutableStateOf<WorkoutDto?>(null) }
    var failed by remember(workoutId) { mutableStateOf(false) }
    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(workoutId) {
        try {
            workout = apiClient.getWorkout(workoutId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            noticeRequired(e)
            // DES-001 maps no message to this failure: its catch-all (standing answer SA-2).
            failed = true
        }
    }
    workout?.let {
        LogWorkoutScreen(
            apiClient,
            onSaved,
            existing = it,
            onDeleted = onDeleted,
            onCoversNavigation = onCoversNavigation,
            keeper = keeper,
            onDiscarded = onDiscarded,
            onSaving = onSaving,
            wide = wide,
        )
    }
    if (failed) {
        // The sets can't be loaded: the workout still opens, read-only, with what the calendar listed, and editing it would lose its sets.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cache.summary(workoutId)?.let { summary ->
                val at = summary.performedAt.dateTime
                fun Int.pad() = toString().padStart(2, '0')
                Line(ScreenLabels.DATE_AND_TIME)
                Line("${summary.localDate} ${at.hour.pad()}:${at.minute.pad()}")
                summary.exerciseNames.forEach { Line(it) }
            }
            Message(Res.string.auth_error_unexpected, isError = true)
        }
    }
}

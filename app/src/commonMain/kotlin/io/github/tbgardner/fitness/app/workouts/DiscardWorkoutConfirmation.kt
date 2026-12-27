package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.workout_error_not_saved
import io.github.tbgardner.fitness.app.ui.DestructiveTextButton
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title
import kotlinx.datetime.LocalDate

/**
 * The question before an unfinished new workout is discarded (CP-005/US-1.AC-4, UXD-005 §3): what is lost, the workout's date and
 * exercises, "Discard workout" and "Cancel". Like the deletion's, it is shown in place of the screen, not as a `Dialog`.
 * Nothing is removed until "Discard workout" is chosen.
 */
@Composable
internal fun DiscardWorkoutConfirmation(draft: WorkoutDraft, onDiscard: () -> Unit, onCancel: () -> Unit) {
    Title(ScreenLabels.DISCARD_THIS_WORKOUT)
    Line(ScreenLabels.DISCARD_WARNING)
    Line(draft.dateTime)
    draft.exercises.forEach { Line(it.exercise.name) }
    DestructiveTextButton(ScreenLabels.DISCARD_WORKOUT, onClick = onDiscard)
    TextButton(ScreenLabels.CANCEL, onClick = onCancel)
}

/**
 * The question before the unsaved changes to a saved workout are discarded (CP-005/US-1.AC-5, UXD-005 §3): the same layout as
 * [DiscardWorkoutConfirmation], with "Discard changes" and "Cancel". Nothing is removed until "Discard changes" is chosen.
 */
@Composable
internal fun DiscardChangesConfirmation(draft: WorkoutDraft, onDiscard: () -> Unit, onCancel: () -> Unit) {
    Title(ScreenLabels.DISCARD_YOUR_CHANGES)
    Line(ScreenLabels.DISCARD_CHANGES_WARNING)
    Line(draft.dateTime)
    draft.exercises.forEach { Line(it.exercise.name) }
    DestructiveTextButton(ScreenLabels.DISCARD_CHANGES, onClick = onDiscard)
    TextButton(ScreenLabels.CANCEL, onClick = onCancel)
}

/**
 * The question before "Log out" with an unfinished workout or unsaved changes (CP-005/US-1.AC-6, UXD-005 §3): the same layout,
 * with "Log out and discard" and "Cancel". Nothing is removed until "Log out and discard" is chosen.
 */
@Composable
internal fun LogOutConfirmation(onLogOut: () -> Unit, onCancel: () -> Unit) {
    Title(ScreenLabels.LOG_OUT_AND_DISCARD_HEADING)
    Line(ScreenLabels.LOG_OUT_WARNING)
    DestructiveTextButton(ScreenLabels.LOG_OUT_AND_DISCARD, onClick = onLogOut)
    TextButton(ScreenLabels.CANCEL, onClick = onCancel)
}

/**
 * The question of a first change in a second saved workout (CP-005/US-1.AC-10, UXD-005 §3): "Save changes" saves the other
 * workout's changes and lets the change through, "Discard changes" removes them and lets it through, "Cancel" leaves both as
 * they are. [otherDay] is the day of the other workout. With [failed] the save of the other changes did not work, and the
 * question stays with the error.
 */
@Composable
internal fun OtherChangesQuestion(otherDay: LocalDate?, failed: Boolean, onSave: () -> Unit, onDiscard: () -> Unit, onCancel: () -> Unit) {
    Title(ScreenLabels.SAVE_OTHER_CHANGES_FIRST)
    if (otherDay != null) Line(ScreenLabels.otherChangesIn(otherDay.day, MONTH_NAMES[otherDay.month.ordinal]))
    if (failed) Message(Res.string.workout_error_not_saved, isError = true)
    TextButton(ScreenLabels.SAVE_CHANGES, onClick = onSave)
    DestructiveTextButton(ScreenLabels.DISCARD_CHANGES, onClick = onDiscard)
    TextButton(ScreenLabels.CANCEL, onClick = onCancel)
}

/**
 * Calls [action] when the app goes to the background or its window is closed (ARCH-005 D-5): the pause comes before the stop on
 * every platform, so the write starts as early as it can. `LocalLifecycleOwner` is in compose.ui for now; moving to
 * lifecycle-runtime-compose would add a dependency.
 */
@Suppress("DEPRECATION")
@Composable
internal fun OnAppBackground(action: () -> Unit) {
    val latest = rememberUpdatedState(action)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) latest.value() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

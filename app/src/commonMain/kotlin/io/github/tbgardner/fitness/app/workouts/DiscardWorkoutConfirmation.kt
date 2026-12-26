package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.tbgardner.fitness.app.ui.DestructiveTextButton
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.Title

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

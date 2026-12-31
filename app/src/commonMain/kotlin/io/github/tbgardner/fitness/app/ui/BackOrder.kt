package io.github.tbgardner.fitness.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** What can be open on the workout screen and is closed by going back, from the first to close to the last (ARCH-010 D-8). */
enum class BackLevel {
    /** A menu. */
    Menu,

    /** An alert or a question, such as the one before discarding or deleting. */
    Question,

    /** The bins of "Remove sets". */
    Bins,

    /** The exercise's details or the create form. */
    ExerciseScreen,

    /** The exercise picker. */
    Picker,
}

/**
 * The one order of going back (ARCH-010 D-8). The bar's back, Android's back and the iPhone's swipe from the edge all call [goBack]:
 * it closes the first open thing in the order of [BackLevel], and when nothing is open it leaves the workout.
 */
class BackOrder {
    private class Entry(val level: BackLevel, val close: () -> Unit)

    private val open = mutableListOf<Entry>()

    /** True once going back has started to leave the workout: leaving a field then adds no next set (the workout is going). */
    var leaving = false
        private set

    /** Tells that [level] is open and that [close] closes it; the result takes the registration back once it is closed. */
    fun register(level: BackLevel, close: () -> Unit): () -> Unit {
        val entry = Entry(level, close)
        open += entry
        return { open.remove(entry) }
    }

    /** Closes the first open thing; with nothing open, calls [leave]. */
    fun goBack(leave: () -> Unit) {
        // Of two things at the same level the one opened last closes first.
        val first = open.withIndex().minWithOrNull(compareBy({ it.value.level.ordinal }, { -it.index }))
        if (first != null) {
            first.value.close()
        } else {
            leaving = true
            leave()
        }
    }
}

/** The order of the screen being shown; a screen outside the workout has none and registers nothing. */
val LocalBackOrder = compositionLocalOf<BackOrder?> { null }

/** Registers [onClose] as what going back does while [open] is true. */
@Composable
fun ClosesOnBack(level: BackLevel, open: Boolean, onClose: () -> Unit) {
    val order = LocalBackOrder.current ?: return
    val close by rememberUpdatedState(onClose)
    DisposableEffect(order, level, open) {
        val unregister = if (open) order.register(level) { close() } else null
        onDispose { unregister?.invoke() }
    }
}

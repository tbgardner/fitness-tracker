package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.hint.Hint

/** The field of a set that has the cursor: [reps] tells which of its two. */
internal data class SetField(val entry: ExerciseDraft, val set: SetDraft, val reps: Boolean)

/**
 * Where the cursor is on the workout screen, for the keyboard bar (ARCH-010 D-3): in a field of a set, or in "Date and time". Each
 * field reports when it gets the cursor and when it loses it; a field that loses it after another one got it changes nothing.
 */
internal class CursorWatch {
    var inSet by mutableStateOf<SetField?>(null)
        private set
    var inDate by mutableStateOf(false)
        private set

    fun entered(field: SetField) {
        inSet = field
    }

    fun left(field: SetField) {
        if (inSet == field) inSet = null
    }

    fun dateEntered(has: Boolean) {
        inDate = has
    }

    /** A field has the cursor. */
    val anywhere: Boolean get() = inSet != null || inDate
}

/**
 * The bar on the keyboard (ARCH-010 D-3, UXD-010 §3): shown only while the on-screen keyboard is open and a field of the screen has
 * the cursor. "Add set" stands at the left, "Close keyboard" at the right edge; in "Date and time" only the latter. Its icons never
 * take the cursor from the field. [onAddSet] gets the field that has the cursor; [onClose] takes the cursor out of it, as "Done" on
 * Android's keyboard does. "Next field" stands before it and is
 * dimmed when [nextEnabled] is false (no further field); [onNext] gets the field that has the cursor.
 */
@Composable
internal fun KeyboardBar(
    watch: CursorWatch,
    onAddSet: (SetField) -> Unit,
    onClose: () -> Unit,
    onNext: (SetField) -> Unit = {},
    nextEnabled: (SetField) -> Boolean = { true },
    hints: HintPlace? = null,
) {
    val keyboardOpen = LocalKeyboardHeight.current() > 0.dp
    if (!keyboardOpen || !watch.anywhere) return
    val field = watch.inSet
    Box(
        // A group of its own in the accessibility tree: the bar, as one thing, with its icons in it.
        Modifier.semantics { isTraversalGroup = true }.fillMaxWidth().heightIn(min = AppTheme.workoutScreenKeyboardBarHeight)
            .background(AppTheme.workoutScreenKeyboardBarFill)
            .border(1.dp, AppTheme.workoutScreenKeyboardBarBorder)
            .padding(horizontal = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTheme.workoutScreenKeyboardBarGap, Alignment.End),
        ) {
            if (field != null) {
                Box(Modifier.weight(1f)) {
                    HintedIcon(hints, Hint.AddSet) {
                        KeyboardBarIcon(AppIcon.Plus, ScreenLabels.KEYBOARD_ADD_SET) { onAddSet(field) }
                    }
                }
            }
            if (field != null) {
                HintedIcon(hints, Hint.NextField) {
                    KeyboardBarIcon(AppIcon.NextField, ScreenLabels.KEYBOARD_NEXT_FIELD, enabled = nextEnabled(field)) { onNext(field) }
                }
            }
            HintedIcon(hints, Hint.CloseKeyboard) {
                KeyboardBarIcon(AppIcon.CloseKeyboard, ScreenLabels.KEYBOARD_CLOSE, onClick = onClose)
            }
        }
    }
}

/** An icon of the bar that a hint points at (ARCH-010 D-7): the bubble is drawn above it. */
@Composable
private fun HintedIcon(hints: HintPlace?, hint: Hint, icon: @Composable () -> Unit) {
    if (hints == null) {
        icon()
        return
    }
    HintAnchorLifetime(hints, hint, null)
    Box(Modifier.hintAnchor(hints, hint)) {
        icon()
        HintBubble(hints, hint)
    }
}

@Composable
private fun KeyboardBarIcon(icon: AppIcon, name: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(
        icon,
        name,
        onClick,
        enabled = enabled,
        iconSize = AppTheme.workoutScreenIconKeyboard,
        // A press never takes the cursor from the field being edited (ARCH-010 D-3); the keyboard still reaches the icon.
        takesCursor = false,
        keyboardReachable = true,
    )
}

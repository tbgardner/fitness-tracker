package io.github.tbgardner.fitness.app.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView

/**
 * Keeps the keyboard closed until the user goes to a field (CP-010/US-2, ARCH-010 D-3), also after a key of a hardware keyboard. After
 * such a key Android is out of touch mode, and then it gives the focus to a view by itself when none has it: when a field is left, and
 * when the app comes to the front. That was the app's own view, which put the cursor in a field, and the keyboard opened. Now the frame
 * around the app's view takes that focus. A tap, Tab and the arrow keys go to the app's view from there.
 */
@Composable
internal fun KeepKeyboardClosed() {
    val app = LocalView.current
    LaunchedEffect(app) {
        val frame = app.rootView.findViewById<ViewGroup>(android.R.id.content) ?: return@LaunchedEffect
        if (app.id == View.NO_ID) app.id = View.generateViewId()
        frame.isFocusable = true
        frame.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        // Only a place for the focus: nothing is drawn around it, and a screen reader doesn't stop at it.
        frame.defaultFocusHighlightEnabled = false
        frame.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // Android looks for the next view beside the frame, not in it, so the arrow keys are told where to go.
        frame.nextFocusDownId = app.id
        frame.nextFocusUpId = app.id
        frame.nextFocusLeftId = app.id
        frame.nextFocusRightId = app.id
    }
}

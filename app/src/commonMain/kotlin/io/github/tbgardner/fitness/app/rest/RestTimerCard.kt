package io.github.tbgardner.fitness.app.rest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.switchLabel
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle

/**
 * The "Rest timer" card of a current workout (UXD-006 §3, ARCH-006 §3.2): the words and the switch, which is on or off in the
 * accessibility tree as well. Pressing it takes no focus from a field being edited, as with the set's "Drop": leaving that field
 * would add the next set.
 */
@Composable
internal fun RestTimerCard(
    on: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    alertState: RestAlertState? = null,
    onOpenSettings: () -> Unit = {},
) {
    Card(modifier) {
        RestTimerSwitch(on, onToggle)
        // One line at a time (ARCH-006 D-3): the late one only comes when notifications are allowed.
        if (on) {
            when (alertState) {
                RestAlertState.Refused -> AlertLine(ScreenLabels.NOTIFICATIONS_OFF, ScreenLabels.OPEN_PHONE_SETTINGS, onOpenSettings)
                RestAlertState.AllowedMaybeLate -> AlertLine(ScreenLabels.ALERTS_LATE, ScreenLabels.ALLOW_ALERTS_ON_TIME, onOpenSettings)
                else -> Unit
            }
        }
    }
}

/** A line under the switch with a link that opens the phone's settings (UXD-006 §3). */
@Composable
private fun AlertLine(line: String, link: String, onOpen: () -> Unit) {
    Message(line, isError = false)
    BasicText(
        link,
        modifier = Modifier
            .heightIn(min = AppTheme.touchTargetMin)
            .clickable(role = Role.Button, onClick = onOpen)
            .wrapContentHeight(Alignment.CenterVertically),
        style = AppTheme.bodyStrong.toTextStyle(AppTheme.accent),
    )
}

/** The screen of its own before the phone's question (UXD-006 §3): what the notifications are for, and "Continue". */
@Composable
internal fun NotificationsExplanation(onContinue: () -> Unit) {
    Title(ScreenLabels.EXPLANATION_HEADING)
    Line(ScreenLabels.EXPLANATION_TEXT)
    PrimaryButton(ScreenLabels.CONTINUE, enabled = true, onClick = onContinue)
}

@Composable
private fun RestTimerSwitch(on: Boolean, onToggle: () -> Unit) {
    val latest by rememberUpdatedState(onToggle)
    val track = RoundedCornerShape(TRACK_HEIGHT / 2)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.touchTargetMin)
            .onKeyEvent { event ->
                val toggles = event.key == Key.Enter || event.key == Key.Spacebar
                if (toggles && event.type == KeyEventType.KeyUp) latest()
                toggles
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { latest() } }
            .clearAndSetSemantics {
                switchLabel(ScreenLabels.REST_TIMER, on)
                role = Role.Switch
                toggleableState = if (on) ToggleableState.On else ToggleableState.Off
                onClick {
                    latest()
                    true
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(ScreenLabels.REST_TIMER, style = AppTheme.bodyStrong.toTextStyle())
        Box(
            Modifier
                .size(TRACK_WIDTH, TRACK_HEIGHT)
                .background(if (on) AppTheme.accent else AppTheme.surfaceRaised, track)
                .border(1.dp, if (on) AppTheme.accent else AppTheme.border, track),
        ) {
            Box(
                Modifier
                    .padding(THUMB_GAP)
                    .offset(x = if (on) TRACK_WIDTH - TRACK_HEIGHT else 0.dp)
                    .size(TRACK_HEIGHT - THUMB_GAP * 2)
                    .background(if (on) AppTheme.onAccent else AppTheme.textMuted, CircleShape),
            )
        }
    }
}

private val TRACK_WIDTH = 52.dp
private val TRACK_HEIGHT = 32.dp
private val THUMB_GAP = 4.dp

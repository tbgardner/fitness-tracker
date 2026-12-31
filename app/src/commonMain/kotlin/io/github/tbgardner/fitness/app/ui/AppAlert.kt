package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.alert_ok
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import org.jetbrains.compose.resources.stringResource

// The alert of ARCH-010 §3.1 and D-9: a text and "OK", drawn by the app, or the iPhone's own, handed in when the app starts.

/** What an alert says: [messages] stand below each other. [extra] is a second button with words ("Delete workout instead"). */
class AlertSpec(val messages: List<String>, val onOk: () -> Unit, val extra: AlertExtra? = null)

/** The second button of an alert, to the left of "OK". */
class AlertExtra(val text: String, val onClick: () -> Unit)

/** Shows an alert while [Show] is in the composition. */
interface AlertPresenter {
    @Composable
    fun Show(spec: AlertSpec)
}

/** The alert the app draws itself, in the middle of the screen (theme `workout_screen.alert`). */
object DrawnAlert : AlertPresenter {
    @Composable
    override fun Show(spec: AlertSpec) {
        val shape = RoundedCornerShape(AppTheme.workoutScreenAlertRadius)
        Dialog(onDismissRequest = spec.onOk) {
            Column(
                modifier = Modifier.width(
                    AppTheme.workoutScreenAlertWidth,
                ).background(AppTheme.workoutScreenAlertFill, shape).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (message in spec.messages) {
                    BasicText(
                        message,
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = message
                            liveRegion = LiveRegionMode.Assertive
                        },
                        style = AppTheme.body.toTextStyle(AppTheme.text).copy(textAlign = TextAlign.Start),
                    )
                }
                spec.extra?.let { AlertButton(it.text, it.onClick) }
                AlertButton(stringResource(Res.string.alert_ok), spec.onOk)
            }
        }
    }
}

@Composable
private fun AlertButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.workoutScreenAlertButtonHeight)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterEnd,
    ) {
        BasicText(text, style = AppTheme.bodyStrong.toTextStyle(AppTheme.workoutScreenAlertButton))
    }
}

/** The alert of the app: [DrawnAlert] unless the platform handed in its own (D-9). */
val LocalAlertPresenter = compositionLocalOf<AlertPresenter> { DrawnAlert }

/** An alert described by [spec], shown by the app's presenter. */
@Composable
fun AppAlert(spec: AlertSpec) {
    LocalAlertPresenter.current.Show(spec)
}

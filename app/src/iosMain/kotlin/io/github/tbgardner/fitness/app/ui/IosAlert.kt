package io.github.tbgardner.fitness.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.tintColor

// ARCH-010 D-9: on iPhones the alert is iOS's own `UIAlertController`, described by an [AlertSpec].

/** A button of the alert: its words and what it calls when pressed. */
internal class IosAlertButton(val title: String, val press: () -> Unit)

/** The buttons of [spec] in the order iOS shows them: "Delete workout instead" where the spec has it, then "OK". */
internal fun iosAlertButtons(spec: () -> AlertSpec): List<IosAlertButton> = buildList {
    spec().extra?.let { extra -> add(IosAlertButton(extra.text) { spec().extra?.onClick?.invoke() }) }
    add(IosAlertButton(ScreenLabels.OK) { spec().onOk() })
}

/**
 * Builds the alert for [spec]: the messages below each other as its message, and the buttons of [iosAlertButtons]. "OK" is the
 * preferred action. Every button tells [onClosed], then calls the callback of the newest spec when it is pressed.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun iosAlertController(onClosed: () -> Unit = {}, spec: () -> AlertSpec): UIAlertController {
    val controller = UIAlertController.alertControllerWithTitle(
        title = null,
        message = spec().messages.joinToString("\n"),
        preferredStyle = UIAlertControllerStyleAlert,
    )
    controller.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
    controller.view.tintColor = AppTheme.workoutScreenAlertButton.toUIColor()
    for (button in iosAlertButtons(spec)) {
        val action = UIAlertAction.actionWithTitle(button.title, UIAlertActionStyleDefault) { _ ->
            onClosed()
            button.press()
        }
        controller.addAction(action)
        controller.preferredAction = action
    }
    return controller
}

/** The view controller an alert is shown from: the one on top of the foreground window's stack. */
@OptIn(ExperimentalForeignApi::class)
internal fun topViewController(): UIViewController? {
    val scene = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
    var top = scene?.keyWindow?.rootViewController ?: UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

/**
 * The one place an alert is shown from. A second [show] while an alert is up does nothing and returns `false`: a second alert never
 * opens over the first (CP-010/US-3.AC-4).
 */
internal class IosAlertSlot(private val host: () -> UIViewController? = ::topViewController) {
    private var shown: UIAlertController? = null

    /** True from the moment an alert is shown until one of its buttons is pressed or [dismiss] takes it down. */
    val isShowing: Boolean get() = shown != null

    fun show(spec: () -> AlertSpec): Boolean {
        if (isShowing) return false
        val from = host() ?: return false
        val controller = iosAlertController(onClosed = { shown = null }, spec = spec)
        shown = controller
        from.presentViewController(controller, animated = true, completion = null)
        return true
    }

    /** Takes the alert down, when it is still up. */
    fun dismiss() {
        val controller = shown ?: return
        shown = null
        if (controller.presentingViewController != null && !controller.isBeingDismissed()) {
            controller.dismissViewControllerAnimated(false, completion = null)
        }
    }
}

/** The alert the iPhone hands to the app: shown while [Show] is in the composition, taken down when it leaves. */
class IosAlertPresenter : AlertPresenter {
    private val slot = IosAlertSlot()

    @Composable
    override fun Show(spec: AlertSpec) {
        val current by rememberUpdatedState(spec)
        DisposableEffect(Unit) {
            slot.show { current }
            onDispose { slot.dismiss() }
        }
    }
}

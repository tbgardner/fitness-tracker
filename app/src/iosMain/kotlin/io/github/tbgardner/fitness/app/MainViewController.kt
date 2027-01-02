package io.github.tbgardner.fitness.app

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import io.github.tbgardner.fitness.app.rest.RestAlertHost
import io.github.tbgardner.fitness.app.ui.IosAlertPresenter
import io.github.tbgardner.fitness.app.ui.IosTopBar
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import platform.UIKit.UIColor
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.overrideUserInterfaceStyle

/**
 * Entry point for the iOS host app: `MainViewControllerKt.MainViewController()` from Swift.
 * DES-002 D-3: the hosting view has the theme's background before Compose draws, and the controller is dark, so that the
 * status bar icons are light.
 */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(): UIViewController = ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) {
    MobileApp(
        remember {
            WebAuthenticationSheet()
        },
        RestAlertHost.alert,
        RestAlertHost.openWorkout,
        remember { IosTopBar() },
        remember { IosAlertPresenter() },
    )
}.apply {
    overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
    view.backgroundColor = AppTheme.background.toUIColor()
}

private fun Color.toUIColor(): UIColor =
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())

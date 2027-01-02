package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.app.auth.MOBILE_REDIRECT_ADDRESS
import io.github.tbgardner.fitness.app.auth.ProviderSignInLauncher
import io.github.tbgardner.fitness.app.auth.mobileProviderSignInLauncher
import io.github.tbgardner.fitness.app.auth.signInStartPage
import io.github.tbgardner.fitness.app.rest.OpenWorkoutRequest
import io.github.tbgardner.fitness.app.rest.RestAlert
import io.github.tbgardner.fitness.app.rest.UnavailableRestAlert
import io.github.tbgardner.fitness.app.ui.AlertPresenter
import io.github.tbgardner.fitness.app.ui.DrawnAlert
import io.github.tbgardner.fitness.app.ui.DrawnTopBar
import io.github.tbgardner.fitness.app.ui.TopBar
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.InMemoryPendingProviderSignInStorage
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSignIn
import io.github.tbgardner.fitness.shared.auth.ProviderSignInConfig
import io.github.tbgardner.fitness.shared.auth.SignInProvider

/**
 * The app on Android and iOS (PLAN-004/TASK-33): [App] with the provider sign-in that opens the platform's [sheet], Custom Tabs or
 * `ASWebAuthenticationSession` (ARCH-004 D-7). The sheet is passed to the provider sign-in client as its `ProviderSheet`, and the same
 * sheet opens the first address, so one event has one result (ARCH-004 §3.1). A build without `fitness.authDomain` (local builds)
 * keeps the buttons as they were: a press ends as a failed sign-in. [restAlert] is the platform's rest alert (PLAN-006/TASK-31); [topBar]
 * is the bar the platform hands in (ARCH-010 D-1), the iPhone's own; [alert] is the alert the platform hands in (ARCH-010 D-9), the iPhone's own.
 */
@Composable
fun MobileApp(
    sheet: ProviderSheet,
    restAlert: RestAlert = UnavailableRestAlert,
    openWorkoutRequest: OpenWorkoutRequest? = null,
    topBar: TopBar = DrawnTopBar,
    alert: AlertPresenter = DrawnAlert,
) {
    val tokenStorage = rememberSecureTokenStorage()
    val cognito =
        remember(tokenStorage) {
            CognitoClient(
                CognitoConfig(
                    region = BuildConfigurationValues.REGION,
                    userPoolId = BuildConfigurationValues.USER_POOL_ID,
                    appClientId = BuildConfigurationValues.APP_CLIENT_ID,
                ),
                tokenStorage,
            )
        }
    val launcher =
        remember(cognito, sheet) {
            if (BuildConfigurationValues.AUTH_DOMAIN.isEmpty()) {
                ProviderSignInLauncher.Unavailable
            } else {
                val providerSignIn =
                    ProviderSignIn(
                        cognito,
                        ProviderSignInConfig(
                            authDomain = BuildConfigurationValues.AUTH_DOMAIN,
                            clientId = BuildConfigurationValues.APP_CLIENT_ID,
                            redirectUri = BuildConfigurationValues.REDIRECT_URL.ifEmpty { MOBILE_REDIRECT_ADDRESS },
                            identityProviderNames = mobileIdentityProviderNames(),
                            startPage = signInStartPage(BuildConfigurationValues.AUTH_DOMAIN),
                        ),
                        InMemoryPendingProviderSignInStorage(),
                        sheet,
                    )
                mobileProviderSignInLauncher(providerSignIn, sheet)
            }
        }
    App(
        cognitoClient = cognito,
        providerSignIn = launcher,
        restAlert = restAlert,
        openWorkoutRequest = openWorkoutRequest,
        topBar = topBar,
        alert = alert,
    )
}

/** Cognito's names of the providers; a dev build with `testProviders` uses the stand-in's (ARCH-004 §3.1, D-8). */
private fun mobileIdentityProviderNames(): Map<SignInProvider, String> = if (testProviders) {
    mapOf(SignInProvider.Apple to "TestApple", SignInProvider.Google to "TestGoogle")
} else {
    ProviderSignInConfig("", "", "").identityProviderNames
}

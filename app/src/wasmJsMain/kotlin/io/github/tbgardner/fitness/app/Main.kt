package io.github.tbgardner.fitness.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.github.tbgardner.fitness.app.auth.WebProviderSignIn

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val web = WebProviderSignIn.create()
    ComposeViewport {
        App(
            cognitoClient = web.cognito,
            allowWide = true,
            providerSignIn = web.launcher,
            providerCallback = web.callback,
            onProviderStart = WebProviderSignIn.Companion::rememberStart,
        )
    }
}

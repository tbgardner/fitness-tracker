package io.github.tbgardner.fitness.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.github.tbgardner.fitness.app.auth.WebProviderSignIn
import io.github.tbgardner.fitness.app.auth.reloadPage
import io.github.tbgardner.fitness.app.auth.storageChanges
import io.github.tbgardner.fitness.app.ui.PopupsInTheScene
import io.github.tbgardner.fitness.app.ui.rememberBrowserKeyboardHeight

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val web = WebProviderSignIn.create()
    val storageChanges = storageChanges()
    ComposeViewport {
        PopupsInTheScene {
            App(
                keyboardHeight = rememberBrowserKeyboardHeight(),
                cognitoClient = web.cognito,
                allowWide = true,
                providerSignIn = web.launcher,
                providerCallback = web.callback,
                onProviderStart = WebProviderSignIn.Companion::rememberStart,
                storageChanges = storageChanges,
                onOtherUserLogin = ::reloadPage,
            )
        }
    }
}

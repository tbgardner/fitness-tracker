package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.AfterTest
import kotlin.test.Test

/**
 * PLAN-001/TASK-29 DoD: App()'s default Cognito client keeps the tokens in SecureTokenStorage, not InMemoryTokenStorage.
 * On the web SecureTokenStorage reads the tab's session storage (D-11): a session left there is signed in when App() starts,
 * which no in-memory storage would give. The values are made up and nothing is sent anywhere.
 */
@OptIn(ExperimentalTestApi::class)
class DefaultTokenStorageTest {
    @AfterTest
    fun removeTheSession() {
        keys.forEach(::sessionRemove)
    }

    @Test
    fun aSessionInSecureTokenStorageIsSignedInWhenAppStarts() = runComposeUiTest {
        keys.forEach { sessionSet(it, "made-up") }

        setContent { App() }

        onNodeWithText("Log out").assertExists()
        onNodeWithText("Sign up").assertDoesNotExist()
    }

    @Test
    fun withoutASessionInSecureTokenStorageAppStartsSignedOut() = runComposeUiTest {
        setContent { App() }

        onNodeWithText("Sign up").assertExists()
        onNodeWithText("Log out").assertDoesNotExist()
    }
}

/** The session storage keys of the web's SecureTokenStorage (shared module). */
private val keys = listOf("fitness.auth.refreshToken", "fitness.auth.userId", "fitness.auth.email")

private fun sessionSet(key: String, value: String): Unit = js("globalThis.sessionStorage.setItem(key, value)")

private fun sessionRemove(key: String): Unit = js("globalThis.sessionStorage.removeItem(key)")

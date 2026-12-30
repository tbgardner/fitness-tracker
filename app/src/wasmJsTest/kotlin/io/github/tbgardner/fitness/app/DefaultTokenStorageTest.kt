package io.github.tbgardner.fitness.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * PLAN-001/TASK-29 DoD: App()'s default Cognito client keeps the tokens in SecureTokenStorage, not InMemoryTokenStorage.
 * On the web SecureTokenStorage keeps the refresh token in the browser's local storage (D-3), which no in-memory storage
 * touches: a sign-in through App() leaves it there, and a session left there is signed in when App() starts. The values are
 * made up, and `fetch` answers for Cognito, so nothing is sent anywhere.
 */
@OptIn(ExperimentalTestApi::class)
class DefaultTokenStorageTest {
    @AfterTest
    fun removeTheSessionAndTheFakedCognito() {
        keys.forEach(::localRemove)
        restoreFetch()
    }

    @Test
    fun theTokensOfASignInThroughAppAreStoredInSecureTokenStorage() = runComposeUiTest {
        fakeCognito()
        setContent { App() }

        press("Sign up")
        enter("Email", "new.user@example.com")
        enter("Password", "Lift2026")
        onNodeWithText("privacy notice", substring = true).performClick()
        press("Sign up")
        awaitThat { onAllNodes(hasSetTextAction() and hasText("Code")).fetchSemanticsNodes().isNotEmpty() }
        enter("Code", "123456")
        press("Verify")
        awaitThat { localGet(keys.first()) != null }

        assertEquals("made-up-refresh-token", localGet(keys.first()))
    }

    @Test
    fun aSessionInSecureTokenStorageIsSignedInWhenAppStarts() = runComposeUiTest {
        keys.forEach { localSet(it, "made-up") }
        localSet("fitness.auth.endsAt", "4000000000000")
        fakeCognito()

        setContent { App() }

        // The stored login is checked with a refresh before the signed-in screens are drawn.
        awaitThat { onAllNodesWithText("Profile").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Profile").assertExists()
        onNodeWithText("Sign up").assertDoesNotExist()
    }

    @Test
    fun withoutASessionInSecureTokenStorageAppStartsSignedOut() = runComposeUiTest {
        setContent { App() }

        onNodeWithText("Sign up").assertExists()
        onNodeWithText("Profile").assertDoesNotExist()
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.press(text: String) {
    onNode(hasText(text) and hasClickAction()).performClick()
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.enter(label: String, value: String) {
    onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
}

/** Waits in real time, giving the browser's event loop the turns that `fetch` needs to answer. */
@OptIn(ExperimentalTestApi::class)
private suspend fun ComposeUiTest.awaitThat(condition: () -> Boolean) {
    repeat(200) {
        waitForIdle()
        if (condition()) return
        withContext(Dispatchers.Default) { delay(50) }
    }
    error("the app did not get there within 10 seconds")
}

/** Answers the Cognito calls of a sign-up, its confirmation and the SRP sign-in that follows. */
private fun fakeCognito(): Unit = js(
    """{
    const token = (claims) => 'x.' + btoa(JSON.stringify(claims)).replace(/=+$/, '') + '.x';
    const refreshed = { AuthenticationResult: { AccessToken: token({ exp: 4000000000 }), IdToken: token({ sub: 'user-1', email: 'new.user@example.com' }) } };
    const answers = {
        InitiateAuth: { ChallengeName: 'PASSWORD_VERIFIER', ChallengeParameters: {
            SRP_B: 'ab'.repeat(384), SALT: 'cd'.repeat(16), SECRET_BLOCK: btoa('block'), USER_ID_FOR_SRP: 'user-1' } },
        RespondToAuthChallenge: { AuthenticationResult: {
            AccessToken: token({ exp: 4000000000 }), IdToken: token({ sub: 'user-1', email: 'new.user@example.com' }),
            RefreshToken: 'made-up-refresh-token' } }
    };
    globalThis.realFetch = globalThis.fetch;
    globalThis.fetch = async (url, init) => {
        const request = new Request(url, init);
        // The app's own files, such as its string resources, are fetched as ever.
        if (!request.url.startsWith('https://cognito-idp.')) return globalThis.realFetch(url, init);
        const operation = request.headers.get('X-Amz-Target').split('.')[1];
        const body = JSON.parse(await request.text());
        if (operation === 'InitiateAuth' && body.AuthFlow === 'REFRESH_TOKEN_AUTH') {
            return new Response(JSON.stringify(refreshed), { status: 200 });
        }
        return Promise.resolve(new Response(JSON.stringify(answers[operation] || {}), { status: 200 }));
    };
    }""",
)

private fun restoreFetch(): Unit = js("{ if (globalThis.realFetch) globalThis.fetch = globalThis.realFetch; }")

private fun localGet(key: String): String? = js("globalThis.localStorage.getItem(key)")

/** The local storage keys of the web's SecureTokenStorage (shared module). */
private val keys = listOf("fitness.auth.refreshToken", "fitness.auth.userId", "fitness.auth.email", "fitness.auth.endsAt")

private fun localSet(key: String, value: String): Unit = js("globalThis.localStorage.setItem(key, value)")

private fun localRemove(key: String): Unit = js("globalThis.localStorage.removeItem(key)")

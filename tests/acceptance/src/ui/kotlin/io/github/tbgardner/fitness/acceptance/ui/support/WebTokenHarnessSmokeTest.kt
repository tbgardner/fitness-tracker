@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Harness smoke test (PLAN-007/TASK-4; no case id): logs in on the real web token storage with the faked Cognito answers, closes
 * the app, starts it again on the same browser storage and finds the calendar, then does it again with a refresh that is refused.
 */
class WebTokenHarnessSmokeTest {
    @Test
    fun `harness smoke test the web token storage across two starts, a refresh that works and one that is refused`() = runComposeUiTest {
        BrowserTokens.clear()
        CognitoAnswers.install()
        try {
            assertTrue(BrowserTokens.all().isEmpty(), "each test starts with an empty storage")
            val app = WebApp(this)

            // First start: log in; the storage keeps the login
            app.open()
            assertNotSignedIn()
            logInAs(FakedTokens.EMAIL, "Lift2026")
            app.await("the sign-in") { isSignedInShown() }
            assertEquals(FakedTokens.REFRESH_TOKEN, BrowserTokens.get(TokenKeys.REFRESH_TOKEN))
            assertEquals(FakedTokens.EMAIL, BrowserTokens.get(TokenKeys.EMAIL))

            // Second start on the same storage: the faked refresh works and the calendar is shown
            app.close()
            assertTrue(!app.isOpen)
            assertEquals(FakedTokens.REFRESH_TOKEN, BrowserTokens.get(TokenKeys.REFRESH_TOKEN), "closing the app keeps the storage")
            app.open()
            app.await("the calendar after a refresh") { isSignedInShown() }
            app.await("the refresh") { CognitoAnswers.refreshes() == 1 }
            assertShownText("Calendar")
            assertEquals(1, CognitoAnswers.refreshes())

            // Third start with a refresh that is refused: the app is not signed in
            app.close()
            CognitoAnswers.refuseRefresh(true)
            app.open()
            app.await("the refused refresh") { CognitoAnswers.refreshes() == 2 }
            app.await("the log-in screen") { !isSignedInShown() }
            assertNotSignedIn()
        } finally {
            CognitoAnswers.restore()
            BrowserTokens.clear()
        }
    }
}

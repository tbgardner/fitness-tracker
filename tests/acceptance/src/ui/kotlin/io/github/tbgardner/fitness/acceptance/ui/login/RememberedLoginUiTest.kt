@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.login

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AccountTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.BrowserTokens
import io.github.tbgardner.fitness.acceptance.ui.support.CognitoAnswers
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.FakedTokens
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.TokenKeys
import io.github.tbgardner.fitness.acceptance.ui.support.WebApp
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.isSignedInShown
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.navigationEntrySelected
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.privacyCheckbox
import io.github.tbgardner.fitness.acceptance.ui.support.setAppContent
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startAccountDeletion
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_info_session_expired
import io.ktor.http.HttpStatusCode
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The remembered login on the web and the privacy notice (CP-007/US-4.AC-3, AC-5, AC-7), on the shared screens in a browser with
 * the API and Cognito's answers faked and the real web token storage (TST-007 strategy ui, harness: PLAN-007/TASK-4).
 *
 * "Opens https://fiare.app in a new tab" is a new start of the app on the same browser storage ([WebApp.close], [WebApp.open]).
 * What the strategy has these cases prove here is the storage: with nothing left in it the root shows the home page (proven in
 * the full site by TST-007_TC-4.3.1), and the app address shows the login screen.
 */
class RememberedLoginUiTest {
    @Test
    fun `tc_4_3_2 after an account deletion the browser forgets the login, the app address shows the login screen`() = runComposeUiTest {
        BrowserTokens.clear()
        CognitoAnswers.install(email = DELETED_EMAIL)
        try {
            // Given a user with the throwaway account delete.me@example.com, logged in on a browser
            val app = WebApp(this)
            app.open()
            logInAs(DELETED_EMAIL, PASSWORD)
            app.await("the sign-in") { isSignedInShown() }
            assertEquals(DELETED_EMAIL, BrowserTokens.get(TokenKeys.EMAIL), "the browser remembers the login")

            // When they delete their account and confirm it by typing DELETE
            openScreen(AccountTexts.PROFILE)
            startAccountDeletion()
            enter(AccountTexts.CONFIRM_FIELD, "DELETE")
            click(AccountTexts.CONFIRM_DELETION)
            app.await("the deletion reached the API") { app.api.deletions.isNotEmpty() }
            app.await("the login screen") { !isSignedInShown() }

            // And open fiare.app in a new tab: the browser remembers nothing, so the root shows the home page
            app.close()
            assertEquals(emptyMap(), BrowserTokens.all(), "the browser no longer remembers the login")

            // And then the app address in a new tab: the login screen
            val refreshesBefore = CognitoAnswers.refreshes()
            app.open()
            assertNotSignedIn()
            assertEquals(refreshesBefore, CognitoAnswers.refreshes(), "nothing is refreshed: there is no login to refresh")
            assertEquals(emptyMap(), BrowserTokens.all(), "the login screen leaves nothing in the browser")
        } finally {
            CognitoAnswers.restore()
            BrowserTokens.clear()
        }
    }

    @Test
    fun `tst_007_tc_4_5_1 a remembered login of a deleted account shows no data, says the session has ended and is forgotten`() =
        runComposeUiTest {
            BrowserTokens.clear()
            // Given a browser that remembers the login of delete.me@example.com, which has a workout on 2027-01-04
            CognitoAnswers.install(refreshRefused = true, email = DELETED_EMAIL)
            try {
                BrowserTokens.set(TokenKeys.REFRESH_TOKEN, FakedTokens.REFRESH_TOKEN)
                BrowserTokens.set(TokenKeys.USER_ID, FakedTokens.USER_ID)
                BrowserTokens.set(TokenKeys.EMAIL, DELETED_EMAIL)
                BrowserTokens.set(TokenKeys.ENDS_AT, LOGIN_ENDS_AT)
                val app = WebApp(this)
                app.api.workouts += workoutOn(1, "2027-01-04", BENCH)

                // When someone opens https://fiare.app on this browser (the account was deleted: Cognito refuses the refresh)
                app.open()
                app.await("the refused refresh", seconds = 4) { CognitoAnswers.refreshes() == 1 }
                app.await("the login screen", seconds = 4) { !isSignedInShown() && shown(AuthTexts.LOG_IN) }

                // Then the login screen says that the session has ended
                val sessionEnded = getString(Res.string.auth_info_session_expired)
                onNode(hasText(sessionEnded), useUnmergedTree = true).assertExists("the login screen says the session has ended")
                onNode(hasContentDescription(sessionEnded), useUnmergedTree = true).assertExists("the message has its accessibility label")

                // And no data of the account is shown at any moment: no request for data was made, and no day, workout or
                // exercise of the account was drawn
                assertEquals(emptyList(), app.api.requests, "the API was not asked for anything")
                assertTrue(!shown("Calendar day 2027-01-04"), "the day of the workout is not shown")
                assertTrue(!shown(BENCH.second), "the workout's exercise is not shown")
                assertTrue(!shown(DELETED_EMAIL), "the account's email is not shown")
                assertEquals(emptyMap(), BrowserTokens.all(), "the browser no longer remembers the login")

                // And when https://fiare.app is opened again in a new tab: nothing is remembered, so the home page is shown
                app.close()
                assertEquals(emptyMap(), BrowserTokens.all(), "the browser remembers nothing, so the root shows the home page")
                app.open()
                assertEquals(1, CognitoAnswers.refreshes(), "no second refresh: there is no login to refresh")
                assertEquals(emptyList(), app.api.requests, "the API was still not asked for anything")
            } finally {
                CognitoAnswers.restore()
                BrowserTokens.clear()
            }
        }

    @Test
    fun `tc_4_7_2 an account that accepted the notice before this change gets the calendar and keeps its version date`() =
        runComposeUiTest {
            // Given Ana accepted the privacy notice in the version before this change
            val cognito = FakeCognitoClient()
            cognito.setStoredPrivacyNoticeVersion(ANA_EMAIL, VERSION_BEFORE_THIS_CHANGE)
            val api = DraftApi()
            setAppContent(cognito, api.client())

            // When she logs in after the change
            logInAs(ANA_EMAIL, PASSWORD)

            // Then the calendar is shown
            assertSignedIn()
            assertTrue(navigationEntrySelected(NavigationTexts.CALENDAR), "the calendar is shown")

            // And she is not asked to accept the notice again
            assertTrue(
                onAllNodes(
                    hasText(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true) or
                        hasContentDescription(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true),
                ).fetchSemanticsNodes().isEmpty(),
                "no request to accept the privacy notice is shown",
            )
            assertEquals(
                emptyList(),
                api.requests.filter { it.path.contains("privacy") },
                "no request to accept the privacy notice was sent",
            )

            // And her account keeps the version date she accepted
            assertEquals(VERSION_BEFORE_THIS_CHANGE, cognito.storedPrivacyNoticeVersion(ANA_EMAIL), "the stored version")
        }

    /** Not a case: ARCH-007 D-5. Any request of the signed-in screens answered 403 PRIVACY_NOTICE_REQUIRED puts the notice step in their place. */
    @Test
    fun `tst_007_arch_007_d_5 a request answered with PRIVACY_NOTICE_REQUIRED puts the notice step in place of the signed-in screens`() =
        runComposeUiTest {
            // Given a signed-in user whose requests are all answered 403 PRIVACY_NOTICE_REQUIRED (the notice was left unaccepted)
            val cognito = FakeCognitoClient()
            val api = DraftApi()
            api.behaviour = ApiBehaviour.Fails(HttpStatusCode.Forbidden, "PRIVACY_NOTICE_REQUIRED")
            setAppContent(cognito, api.client())

            // When they log in and the calendar asks for its workouts
            logInAs(ANA_EMAIL, PASSWORD)

            // Then the notice step is shown in place of the signed-in screens
            waitUntil("the notice step is shown", 5_000) { shown("I accept the privacy notice") }
            privacyCheckbox().assertExists("the notice step's checkbox is shown")
            assertTrue(shown("Continue"), "\"Continue\" is shown")
            assertTrue(!isSignedInShown(), "no navigation entry of the signed-in screens is shown")
        }

    private companion object {
        const val DELETED_EMAIL = "delete.me@example.com"
        const val ANA_EMAIL = "ana@example.com"
        const val PASSWORD = "Lift2026"

        /** The notice's version date before this change: the date `PRIVACY_NOTICE_VERSION` has today (TST-003's constant moved on). */
        const val VERSION_BEFORE_THIS_CHANGE = "2026-12-26"

        /** A login that has not ended: milliseconds since 1970 of the year 2100 (ARCH-007 §3.1 `fitness.auth.endsAt`). */
        const val LOGIN_ENDS_AT = "4102444800000"
    }
}

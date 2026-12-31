@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.navigation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AppHost
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ScriptedCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertBarAtBottom
import io.github.tbgardner.fitness.acceptance.ui.support.assertBarAtLeft
import io.github.tbgardner.fitness.acceptance.ui.support.assertEntriesAtLeast48dp
import io.github.tbgardner.fitness.acceptance.ui.support.assertExercisePickerShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertMarkedEntry
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoSignedInScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertPrDashboardShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertThreeEntries
import io.github.tbgardner.fitness.acceptance.ui.support.button
import io.github.tbgardner.fitness.acceptance.ui.support.chooseVerifyYourEmail
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.navigationBarShown
import io.github.tbgardner.fitness.acceptance.ui.support.navigationEntry
import io.github.tbgardner.fitness.acceptance.ui.support.pressLeaveExercisePicker
import io.github.tbgardner.fitness.acceptance.ui.support.privacyCheckbox
import io.github.tbgardner.fitness.acceptance.ui.support.scanAccessibility
import io.github.tbgardner.fitness.acceptance.ui.support.seedPersonalRecord
import io.github.tbgardner.fitness.acceptance.ui.support.signOut
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.wideWorkoutLayoutShown
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/** The navigation bar of the signed-in shell (SPEC-002/US-2), on the shared screens with the clients faked (TST-002 ui). */
class NavigationBarUiTest {
    private fun androidx.compose.ui.test.ComposeUiTest.choose(entry: String) {
        navigationEntry(entry).performClick()
        waitForIdle()
        scanAccessibility()
    }

    @Test
    fun `tst_002_tc_2_1_1 the bar is at the bottom of a phone with three entries, Calendar marked, each at least 48 dp`() =
        runComposeUiTest {
            // Given a logged-in user on a phone, on Calendar
            startSignedIn(WindowWidth.PHONE)
            assertShownText(HistoryTexts.CALENDAR)

            // Then the bar is at the bottom with the entries, "Calendar" is marked, every entry is at least 48 dp
            assertBarAtBottom()
            assertThreeEntries()
            assertMarkedEntry(NavigationTexts.CALENDAR)
            assertEntriesAtLeast48dp()
            scanAccessibility()
        }

    @Test
    fun `tc_2_1_2 the bar is at the bottom on PRs and on Profile and marks the current screen`() = runComposeUiTest {
        // Given a logged-in user on a phone
        startSignedIn(WindowWidth.PHONE)

        // When PRs is shown
        choose(NavigationTexts.PRS)
        // Then the bar is at the bottom and "PRs" is marked
        assertBarAtBottom()
        assertMarkedEntry(NavigationTexts.PRS)

        // When Profile is shown
        choose(NavigationTexts.PROFILE)
        // Then the bar is at the bottom and "Profile" is marked
        assertBarAtBottom()
        assertMarkedEntry(NavigationTexts.PROFILE)
    }

    @Test
    fun `tst_002_tc_2_2_1 choosing PRs in the bar shows the PR dashboard with PRs marked`() = runComposeUiTest {
        // Given a logged-in user on a phone, on Calendar
        val api = FakeHistoryApi()
        seedPersonalRecord(api)
        startSignedIn(WindowWidth.PHONE, api = api)
        assertMarkedEntry(NavigationTexts.CALENDAR)

        // When they choose "PRs" in the navigation bar
        assertTrue(navigationBarShown(), "the navigation bar is shown")
        choose(NavigationTexts.PRS)

        // Then the PR dashboard is shown (its record and its filter; no month header any more) and "PRs" is the marked entry
        assertPrDashboardShown()
        assertNotShownText(HistoryTexts.PREVIOUS_MONTH)
        assertMarkedEntry(NavigationTexts.PRS)
    }

    @Test
    fun `tst_002_tc_2_3_1 choosing Log out on Profile ends the session and Calendar can't be opened`() = runComposeUiTest {
        // Given a logged-in user on Profile (reached through the navigation bar, D-5)
        val cognito = startSignedIn(WindowWidth.PHONE)
        assertTrue(navigationBarShown(), "the navigation bar is shown")
        choose(NavigationTexts.PROFILE)

        // When they choose "Log out" and then try to open Calendar
        signOut()

        // Then the session has ended and the login screen is shown instead of Calendar
        assertEquals(SessionState.SignedOut, cognito.session.value, "the session has ended")
        assertNotSignedIn()
        assertTrue(
            onAllNodes(hasText(NavigationTexts.CALENDAR) and hasClickAction()).fetchSemanticsNodes().isEmpty(),
            "there is no entry \"${NavigationTexts.CALENDAR}\" to open Calendar with",
        )
    }

    @Test
    fun `tst_002_tc_2_4_1 no Log out control on Calendar or on PRs`() = runComposeUiTest {
        // Given a logged-in user
        val api = FakeHistoryApi()
        seedPersonalRecord(api)
        startSignedIn(WindowWidth.PHONE, api = api)

        // When Calendar is shown, then PRs is shown
        assertShownText(HistoryTexts.CALENDAR)
        // Then no "Log out" control is shown on Calendar
        assertNotShownText(AuthTexts.LOG_OUT)
        choose(NavigationTexts.PRS)
        assertPrDashboardShown()
        // and none on PRs
        assertNotShownText(AuthTexts.LOG_OUT)
    }

    @Test
    fun `tst_002_tc_2_5_1 sign-up, login, Verify your email and password reset show no navigation bar`() = runComposeUiTest {
        val host = AppHost(this)
        fun freshLogin() {
            loadedHost(host)
        }

        // Given a visitor who is not logged in: each screen is opened from a fresh login screen, one after the other
        // When login is shown
        freshLogin()
        assertNotSignedIn()
        // Then no navigation bar
        assertNoBar()

        // When sign-up is shown
        click(AuthTexts.SIGN_UP)
        privacyCheckbox().assertExists("the sign-up form is shown")
        assertNoBar()

        // When "Verify your email" is shown
        freshLogin()
        chooseVerifyYourEmail()
        assertShownText(AuthTexts.VERIFY_YOUR_EMAIL)
        assertNoBar()

        // When password reset is shown
        freshLogin()
        click(AuthTexts.FORGOT_PASSWORD)
        button(AuthTexts.SEND_RESET_CODE).assertExists("password reset is shown")
        assertNoBar()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.assertNoBar() {
        assertTrue(!navigationBarShown(), "no navigation bar is shown")
        assertNoSignedInScreen()
    }

    private fun loadedHost(host: AppHost) {
        host.start(ScriptedCognitoClient())
    }

    @Test
    fun `tst_002_tc_2_6_1 at 1280 px the bar is on the left with Calendar marked`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1280 px wide (the web entry point allows the wide layout), on Calendar
        startSignedIn(WindowWidth.WIDER, allowWide = true)
        // Then the bar is on the left, not at the bottom, with the three entries and "Calendar" marked
        assertBarAtLeft()
        assertThreeEntries()
        assertMarkedEntry(NavigationTexts.CALENDAR)
    }

    @Test
    fun `tc_2_6_2 at exactly 1024 px the bar is on the left on PRs`() = runComposeUiTest {
        // Given a logged-in user in a browser window exactly 1024 px wide, on PRs
        startSignedIn(WindowWidth.WIDE, allowWide = true)
        choose(NavigationTexts.PRS)
        // Then the bar is on the left side, not at the bottom, and "PRs" is marked
        assertBarAtLeft()
        assertMarkedEntry(NavigationTexts.PRS)
    }

    @Test
    fun `tc_2_6_3 at 1280 px the bar is on the left on Profile with Profile marked`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1280 px wide, on Profile
        startSignedIn(WindowWidth.WIDER, allowWide = true)
        choose(NavigationTexts.PROFILE)
        // Then the bar is on the left side and "Profile" is marked
        assertBarAtLeft()
        assertMarkedEntry(NavigationTexts.PROFILE)
    }

    @Test
    fun `tst_002_tc_2_7_1 at 400 px the bar is at the bottom with Calendar marked`() = runComposeUiTest {
        // Given a logged-in user in a browser window 400 px wide, on Calendar
        startSignedIn(WindowWidth.PHONE, allowWide = true)
        // Then the bar is at the bottom of the screen, with "Calendar" marked
        assertBarAtBottom()
        assertMarkedEntry(NavigationTexts.CALENDAR)
    }

    @Test
    fun `tst_002_tc_2_7_2 at 1023 px the bar is at the bottom, not on the left`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1023 px wide, on Calendar
        startSignedIn(WindowWidth.JUST_BELOW_WIDE, allowWide = true)
        // Then the bar is at the bottom of the screen, not on the left
        assertBarAtBottom()
    }

    @Test
    fun `tst_002_tc_2_8_1 at 400 px the exercise picker shows no bar and Cancel brings it back`() = runComposeUiTest {
        // Given a logged-in user in a window 400 px wide on Log workout
        startSignedIn(WindowWidth.PHONE)
        startNewWorkout()
        assertBarAtBottom()

        // When they choose "Add exercise"
        click(WorkoutTexts.ADD_EXERCISE)
        // Then the exercise picker is shown with no navigation bar
        assertExercisePickerShown()
        assertTrue(!navigationBarShown(), "no navigation bar is shown on the exercise picker")

        // When they choose "Cancel"
        pressLeaveExercisePicker()
        // Then Log workout is shown with the navigation bar at the bottom
        assertShownText(WorkoutTexts.ADD_EXERCISE)
        assertBarAtBottom()
    }

    @Test
    fun `tst_002_tc_2_8_2 at 1280 px the exercise picker keeps the rail on the left`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1280 px wide (allowWide), on Log workout
        startSignedIn(WindowWidth.WIDER, allowWide = true)
        startNewWorkout()

        // When the workout is shown (the exercise picker is open at the right, UXD-005 layout A)
        // Until PLAN-005/TASK-34 builds that layout, "Add exercise" opens the picker (FLC-091)
        if (!wideWorkoutLayoutShown()) click(WorkoutTexts.ADD_EXERCISE)
        // Then the exercise picker is shown and the bar stays on the left side
        assertTrue(wideWorkoutLayoutShown(), "the exercise picker is shown")
        assertBarAtLeft()
    }
}

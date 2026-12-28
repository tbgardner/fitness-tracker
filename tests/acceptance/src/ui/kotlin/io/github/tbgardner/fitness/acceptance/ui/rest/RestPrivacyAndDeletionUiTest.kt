@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AccountTexts
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.FakeRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.assertNothingKept
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestAlertGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.navigationEntrySelected
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.signOut
import io.github.tbgardner.fitness.acceptance.ui.support.startAccountDeletion
import io.github.tbgardner.fitness.acceptance.ui.support.startProdApp
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeOf
import io.github.tbgardner.fitness.app.rest.RestAlertState
import io.github.tbgardner.fitness.shared.rest.UserTimer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/**
 * The notice that an account accepted, log-out and account deletion with rest settings (CP-006/US-8.AC-2, AC-3, NFR-4; TST-006
 * TC-8.2.1, TC-8.3.2, TC-8.3.3, level ui), on the shared screens with a faked API that keeps rest settings per account, a set clock
 * (2026-12-28 18:00, UTC+2), a faked rest alert and in-memory stores that outlive the app's composition. The words are those of
 * ARCH-006 §3.2 and of the earlier Architectures. Until the implementing tasks of PLAN-006 are merged, the cases of the device fail
 * because the behaviour is missing.
 */
class RestPrivacyAndDeletionUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT

    @Test
    fun `tst_006_tc_8_2_1 an account that accepted the notice of 2026-12-26 sees the calendar and is not asked to accept again`() =
        runComposeUiTest {
            // Given an account that accepted the notice of 2026-12-26
            val cognito = FakeCognitoClient()
            cognito.setStoredPrivacyNoticeVersion("verified.user@example.com", "2026-12-26")
            val (api, _) = startProdApp(cognito)

            // When its user opens the app after this change
            logInAs("verified.user@example.com", "Lift2026")

            // Then the calendar is shown, and they are not asked to accept again
            assertSignedIn()
            assertTrue(navigationEntrySelected(NavigationTexts.CALENDAR), "the calendar is shown")
            assertEquals(
                0,
                onAllNodes(
                    hasText(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true) or
                        hasContentDescription(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true),
                ).fetchSemanticsNodes().size,
                "no request to accept the privacy notice is shown",
            )
            assertEquals("2026-12-26", cognito.storedPrivacyNoticeVersion("verified.user@example.com"), "the account keeps its version")
            api.close()
        }

    @Test
    fun `tst_006_tc_8_3_2 deleting the account leaves nothing of the rest settings, the set times or the rest on the device`() =
        runComposeUiTest {
            // Given a phone with an own rest time of 2:00 for Back Squat, the rest timer on, an unfinished workout with set times
            // and a rest running
            val api = DraftApi()
            api.rest.seed(account, timerOn = true, own = mapOf("back-squat" to 120))
            val clock = SetClock(RestNow.AT)
            val app = RestartableApp(this)
            app.switchTo(Device(alert = FakeRestAlert(RestAlertState.Allowed)))
            app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)
            assertEquals("2:00", waitForRestTimeLeft(), "the rest of set 1 starts at the own rest time of 2:00")
            leaveWorkout()
            val before: UserTimer = app.timers.read(DraftUsers.FIRST_ID)
            assertNotNull(before.rest, "the device keeps the running rest")
            assertNotNull(before.settings, "the device keeps the rest settings")
            assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "the device keeps the unfinished workout with its set times")
            assertNotNull(app.alert.scheduled, "a rest alert is scheduled")

            // When the user deletes their account
            openScreen(AccountTexts.PROFILE)
            startAccountDeletion()
            enter(AccountTexts.CONFIRM_FIELD, "DELETE")
            click(AccountTexts.CONFIRM_DELETION)
            waitUntil("the deletion reached the faked API", 5_000) { api.deletions.isNotEmpty() }
            waitForIdle()

            // Then nothing of the rest settings, the set times or the rest is left in the stores of the device
            val after: UserTimer = app.timers.read(DraftUsers.FIRST_ID)
            assertNull(after.settings, "no rest settings are kept")
            assertEquals(emptyMap(), after.pending.times, "no own rest time is kept as a pending change")
            assertNull(after.pending.timer, "no change of the rest timer is kept as pending")
            assertNull(after.rest, "no rest is kept")
            assertEquals(UserTimer(), after, "the timer store holds nothing of the account")
            app.assertNothingKept(DraftUsers.FIRST_ID)

            // And no rest alert comes: none is scheduled, and none is shown when the rest would have ended
            moveClock(clock, 3.minutes)
            assertRestAlertGone(app.alert, clock.now())
        }

    @Test
    fun `tst_006_tc_8_3_3 logging out leaves no copy of the rest settings on the device and logging in brings back 2-00 for Back Squat`() =
        runComposeUiTest {
            // Given a phone with an own rest time of 2:00 for Back Squat that the account has too
            val api = DraftApi()
            api.rest.seed(account, timerOn = true, own = mapOf("back-squat" to 120))
            val app = RestartableApp(this)
            app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = SetClock(RestNow.AT))
            val before = app.timers.read(DraftUsers.FIRST_ID).settings
            assertNotNull(before, "the device keeps a copy of the rest settings")
            assertEquals(120, before.own["back-squat"], "the copy has the own rest time of 2:00 for Back Squat")

            // When the user logs out, and logs in again
            signOut()
            waitUntil("the user is logged out", 5_000) { shown(AuthTexts.LOG_IN) && !shown(NavigationTexts.PROFILE) }

            // Then after logging out the device has no copy of the rest settings
            assertEquals(UserTimer(), app.timers.read(DraftUsers.FIRST_ID), "the timer store holds nothing of the account")
            assertEquals(120, api.rest.settings(account).own["back-squat"], "the account keeps the rest settings")

            // And after logging in, Back Squat has 2:00
            logInAs(DraftUsers.FIRST_EMAIL, DraftUsers.PASSWORD)
            assertSignedIn()
            startWorkoutWith(squat, sets = 1)
            assertEquals("2:00", waitForRestTimeOf(squat.name), "the rest time of Back Squat")
        }
}

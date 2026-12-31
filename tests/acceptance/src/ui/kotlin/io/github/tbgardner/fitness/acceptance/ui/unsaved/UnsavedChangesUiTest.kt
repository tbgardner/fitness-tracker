@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.unsaved

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AccountTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SaveTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnsavedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertDiscardChangesOffered
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoDaySaysUnsavedChanges
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertNothingKept
import io.github.tbgardner.fitness.acceptance.ui.support.assertSaysUnsavedChanges
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertUnfinishedWorkoutOpen
import io.github.tbgardner.fitness.acceptance.ui.support.calendarStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.cellStateParts
import io.github.tbgardner.fitness.acceptance.ui.support.changeSavedSetAndLeave
import io.github.tbgardner.fitness.acceptance.ui.support.chooseLogOut
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.continueWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.enterUnfinishedWorkoutAndLeave
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openSavedWorkoutOf
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressDeleteWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.pressDialogButton
import io.github.tbgardner.fitness.acceptance.ui.support.pressDiscardChanges
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedBackSquat
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.signOut
import io.github.tbgardner.fitness.acceptance.ui.support.startAccountDeletion
import io.github.tbgardner.fitness.acceptance.ui.support.textCount
import io.github.tbgardner.fitness.acceptance.ui.support.waitForCellState
import io.github.tbgardner.fitness.acceptance.ui.support.waitForText
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Unsaved changes to a saved workout, "Log out", two users on one device and account deletion (CP-005/US-1.AC-5 to AC-10,
 * US-3.AC-8; TST-005 TC-1.5.1, TC-1.5.2, TC-1.5.3, TC-1.5.4, TC-1.6.1, TC-1.6.2, TC-1.7.1, TC-1.7.2, TC-1.8.1, TC-1.9.1, TC-1.10.1, TC-3.8.1,
 * TC-3.8.2, level ui), on the shared screens with the API faked, the draft store kept between starts of the app and the clock at
 * 2026-12-25 18:05. The words are those of ARCH-005 §3.2. Until the implementing tasks of PLAN-005 are merged these tests fail
 * because the behaviour is missing. As in every ui test of US-1, no request that saves a workout is sent (NFR-4), except in the
 * cases of US-3 that save.
 */
class UnsavedChangesUiTest {
    private val lift = Lift.BACK_SQUAT
    private val day = "2026-12-08"
    private val savedAt = "17:00"
    private val savedId = "00000000-0000-4000-8000-000000000108"
    private val otherId = "00000000-0000-4000-8000-000000000110"

    private fun apiWithSavedWorkout() = DraftApi().also { it.workouts += savedBackSquat(savedId, day, savedAt, 5, 100.0) }

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        app: RestartableApp = RestartableApp(this),
        email: String = DraftUsers.FIRST_EMAIL,
    ): RestartableApp {
        app.openAndLogIn(DraftUsers.cognito(), api.client(), email)
        return app
    }

    /** The unsaved change of TC-1.5.1: 5 × 100 changed to 5 × 105 and left without saving. */
    private suspend fun ComposeUiTest.givenUnsavedChange(api: DraftApi = apiWithSavedWorkout()): Pair<DraftApi, RestartableApp> {
        val app = openApp(api)
        changeSavedSetAndLeave(day, savedAt, "5", "105")
        return api to app
    }

    private fun ComposeUiTest.assertDayShowsSavedSet() {
        openDay(day)
        assertShownText(UnsavedTexts.SAVED_SET)
        assertEquals(0, textCount(UnsavedTexts.CHANGED_SET), "the day does not show ${UnsavedTexts.CHANGED_SET}")
    }

    // ---- US-1.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_5_1 leaving a changed saved workout keeps the day at 5 × 100 and says it has unsaved changes`() = runComposeUiTest {
        // Given a saved workout of 2026-12-08 with 5 × 100, changed to 5 × 105 without saving
        // When the user leaves it and selects 2026-12-08 on the calendar
        val (api, _) = givenUnsavedChange()
        openDay(day)

        // Then the day shows 5 × 100 and says that the workout has unsaved changes
        assertShownText(UnsavedTexts.SAVED_SET)
        assertEquals(0, textCount(UnsavedTexts.CHANGED_SET), "the day does not show ${UnsavedTexts.CHANGED_SET}")
        assertSaysUnsavedChanges(day)
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    @Test
    fun `tst_005_tc_1_5_2 opening the workout with unsaved changes shows 5 × 105 with Save workout and Discard changes`() =
        runComposeUiTest {
            // Given the unsaved change of TC-1.5.1
            val (api, _) = givenUnsavedChange()

            // When the user opens the workout of 2026-12-08
            openSavedWorkoutOf(day, savedAt)

            // Then it shows 5 × 105, with "Save workout" and "Discard changes"
            assertEquals("5", repsOf(lift, 1), "reps of set 1")
            assertEquals("105", weightOf(lift, 1), "weight of set 1")
            assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
            assertDiscardChangesOffered()
            assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
        }

    @Test
    fun `tst_005_tc_1_5_3 Discard changes brings the day back to 5 × 100 without the unsaved changes mark`() = runComposeUiTest {
        // Given the unsaved change of TC-1.5.1, with the workout open
        val api = apiWithSavedWorkout()
        val app = openApp(api)
        openSavedWorkoutOf(day, savedAt)
        fill(lift, 1, "5", "105")

        // When the user chooses "Discard changes", confirms if asked, and selects 2026-12-08 on the calendar
        pressDiscardChanges()
        if (shown(UnsavedTexts.DISCARD_CHANGES_HEADING)) pressDialogButton(UnsavedTexts.DISCARD_CHANGES)
        openScreen(HistoryTexts.CALENDAR)
        assertDayShowsSavedSet()

        // Then the day shows 5 × 100 and no longer says that there are unsaved changes
        assertTrue(!cellStateParts(day).orEmpty().contains(UnsavedTexts.UNSAVED_CHANGES), "the cell of $day has no unsaved changes")
        assertNoDaySaysUnsavedChanges()
        assertNull(app.store.read(DraftUsers.FIRST_ID).edit, "the unsaved changes are gone from the device")
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    @Test
    fun `tst_005_tc_1_5_4 deleting a workout with unsaved changes removes it and its changes from the device`() = runComposeUiTest {
        // Given the unsaved change of TC-1.5.1
        val (api, app) = givenUnsavedChange()
        assertNotNull(app.store.read(DraftUsers.FIRST_ID).edit, "the unsaved changes are kept before the deletion")

        // When the user deletes the workout of 2026-12-08
        openSavedWorkoutOf(day, savedAt)
        pressDeleteWorkout()
        pressControl(UnsavedTexts.CONFIRM_DELETION)
        openScreen(HistoryTexts.CALENDAR)

        // Then the workout is gone from the calendar and its changes are gone from the device
        waitUntil("the workout is deleted", 5_000) { api.workouts.isEmpty() }
        openDay(day)
        assertNotShownText(UnsavedTexts.SAVED_SET)
        assertNotShownText(UnsavedTexts.CHANGED_SET)
        assertEquals(
            emptyList(),
            cellStateParts(day).orEmpty().filter { it != CalendarTexts.TODAY },
            "the cell of $day has no workout and no unsaved changes",
        )
        assertNoDaySaysUnsavedChanges()
        app.assertNothingKept(DraftUsers.FIRST_ID)
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    // ---- US-1.AC-6 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.logOutAndBackIn(app: RestartableApp, api: DraftApi) {
        chooseLogOut()
        // Then they are asked to confirm that it will be discarded
        assertShownText(UnsavedTexts.LOG_OUT_HEADING)
        pressDialogButton(UnsavedTexts.LOG_OUT_AND_DISCARD)
        // They are logged out
        waitUntil("the user is logged out", 5_000) { shown(AuthTexts.LOG_IN) && !shown(NavigationTexts.PROFILE) }
        app.assertNothingKept(DraftUsers.FIRST_ID)
        // After logging in again on the same device, nothing of the entries is there
        logInAs(DraftUsers.FIRST_EMAIL, DraftUsers.PASSWORD)
        assertSignedIn()
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    @Test
    fun `tst_005_tc_1_6_1 logging out with an unfinished workout discards it and the calendar says Log workout`() = runComposeUiTest {
        // Given a logged-in user with an unfinished workout
        val api = apiWithSavedWorkout()
        val app = openApp(api)
        enterUnfinishedWorkoutAndLeave()

        // When they choose "Log out" and confirm that it will be discarded
        logOutAndBackIn(app, api)

        // Then the calendar says "Log workout"
        calendarStartButton().assertExists("the calendar says \"${WorkoutTexts.LOG_WORKOUT}\"")
        assertEquals(0, textCount(SaveTexts.CONTINUE_WORKOUT), "the calendar does not say \"${SaveTexts.CONTINUE_WORKOUT}\"")
    }

    @Test
    fun `tst_005_tc_1_6_1 logging out with unsaved changes discards them and 2026-12-08 shows the saved sets`() = runComposeUiTest {
        // Given a logged-in user with unsaved changes to the workout of 2026-12-08
        val (api, app) = givenUnsavedChange()

        // When they choose "Log out" and confirm that it will be discarded
        logOutAndBackIn(app, api)

        // Then 2026-12-08 shows the saved sets, without unsaved changes
        assertDayShowsSavedSet()
        assertNoDaySaysUnsavedChanges()
    }

    @Test
    fun `tst_005_tc_1_6_2 cancelling Log out keeps the user logged in and Continue workout opens the workout as entered`() =
        runComposeUiTest {
            // Given a logged-in user with an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05
            val api = apiWithSavedWorkout()
            val app = openApp(api)
            enterUnfinishedWorkoutAndLeave()

            // When they choose "Log out" and cancel
            chooseLogOut()
            assertShownText(UnsavedTexts.LOG_OUT_HEADING)
            pressDialogButton(UnsavedTexts.CANCEL)

            // Then they are still logged in, and "Continue workout" opens the workout as entered
            assertSignedIn()
            assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "the unfinished workout is kept")
            openScreen(HistoryTexts.CALENDAR)
            continueWorkout()
            assertUnfinishedWorkoutOpen()
            assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
        }

    // ---- US-1.AC-7 -------------------------------------------------------------------------------------------------------------

    /** User A's unfinished workout, their session ended without "Log out" (the app is closed), and user B logged in on the device. */
    private suspend fun ComposeUiTest.userBOnTheDeviceOfUserA(api: DraftApi): RestartableApp {
        val app = openApp(api)
        enterUnfinishedWorkoutAndLeave()
        assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "user A's unfinished workout is kept")
        app.close()
        app.openAndLogIn(DraftUsers.cognito(), api.client(), email = DraftUsers.SECOND_EMAIL)
        return app
    }

    @Test
    fun `tst_005_tc_1_7_1 user B logging in on the device of user A sees Log workout and nothing of user A's workout`() = runComposeUiTest {
        // Given user A has an unfinished workout, and user A's session ended without "Log out"
        // When user B logs in on the same device
        val api = DraftApi()
        val app = userBOnTheDeviceOfUserA(api)

        // Then user B's calendar says "Log workout", and user A's workout is shown nowhere
        calendarStartButton().assertExists("the calendar says \"${WorkoutTexts.LOG_WORKOUT}\"")
        assertEquals(0, textCount(SaveTexts.CONTINUE_WORKOUT), "the calendar does not say \"${SaveTexts.CONTINUE_WORKOUT}\"")
        assertNotShownText(FakeExercises.BACK_SQUAT)
        assertNotShownText("5 × 105")
        assertNull(app.store.read(DraftUsers.SECOND_ID).new, "no workout is kept for user B")
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    @Test
    fun `tst_005_tc_1_7_2 user A logging in again finds the unfinished workout as left`() = runComposeUiTest {
        // Given the device of TC-1.7.1, after user B logged out
        val api = DraftApi()
        val app = userBOnTheDeviceOfUserA(api)
        signOut()
        waitUntil("user B is logged out", 5_000) { shown(AuthTexts.LOG_IN) && !shown(NavigationTexts.PROFILE) }

        // When user A logs in there again and chooses "Continue workout"
        logInAs(DraftUsers.FIRST_EMAIL, DraftUsers.PASSWORD)
        assertSignedIn()
        continueWorkout()

        // Then the workout opens with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05
        assertUnfinishedWorkoutOpen()
        assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "user A's workout is kept")
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    // ---- US-1.AC-8 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_8_1 deleting the account removes the unfinished workout and the unsaved changes from the device`() =
        runComposeUiTest {
            // Given a user with an unfinished workout and unsaved changes to the workout of 2026-12-08; the API is faked
            val api = apiWithSavedWorkout()
            val app = openApp(api)
            enterUnfinishedWorkoutAndLeave()
            changeSavedSetAndLeave(day, savedAt, "5", "105")
            assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "the unfinished workout is kept before the deletion")
            assertNotNull(app.store.read(DraftUsers.FIRST_ID).edit, "the unsaved changes are kept before the deletion")

            // When they delete their account on that device
            openScreen(AccountTexts.PROFILE)
            startAccountDeletion()
            enter(AccountTexts.CONFIRM_FIELD, "DELETE")
            click(AccountTexts.CONFIRM_DELETION)
            waitUntil("the deletion reached the faked API", 5_000) { api.deletions.isNotEmpty() }
            waitForIdle()

            // Then neither the unfinished workout nor the unsaved changes are on the device any more
            app.assertNothingKept(DraftUsers.FIRST_ID)
            assertEquals(1, api.deletions.size, "the faked API got the one request to delete the account")
            assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
        }

    // ---- US-1.AC-9 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_9_1 an unfinished workout and unsaved changes to a saved one are both kept`() = runComposeUiTest {
        // Given an unfinished workout, and a saved workout of 2026-12-08 with 5 × 100
        val api = apiWithSavedWorkout()
        openApp(api)
        enterUnfinishedWorkoutAndLeave()

        // When the user changes the set of 2026-12-08 to 5 × 105 and leaves it without saving
        changeSavedSetAndLeave(day, savedAt, "5", "105")

        // Then "Continue workout" opens the unfinished workout with 5 × 100 and 5 × 105, and 2026-12-08 says that its workout has
        // unsaved changes
        continueWorkout()
        assertUnfinishedWorkoutOpen()
        leaveWorkout()
        openDay(day)
        assertSaysUnsavedChanges(day)
        assertEquals(0, api.saveCalls, "nothing was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
    }

    // ---- US-1.AC-10 ------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_10_1 a first change in another saved workout asks to save or discard the other changes first`() = runComposeUiTest {
        // Given unsaved changes to the workout of 2026-12-08 (5 × 100 changed to 5 × 105), and a saved workout of 2026-12-10 with 8 × 60
        val api = apiWithSavedWorkout().also { it.workouts += savedBackSquat(otherId, "2026-12-10", "17:00", 8, 60.0) }
        val app = openApp(api)
        changeSavedSetAndLeave(day, savedAt, "5", "105")

        // When the user changes the set of 2026-12-10 to 8 × 65
        openSavedWorkoutOf("2026-12-10", "17:00")
        fill(lift, 1, "8", "65")

        // Then they are asked to save or discard the changes to the workout of 2026-12-08 first
        waitForText(UnsavedTexts.OTHER_CHANGES_HEADING)
        assertButtonShown(UnsavedTexts.SAVE_CHANGES)
        assertButtonShown(UnsavedTexts.DISCARD_CHANGES)
        assertButtonShown(UnsavedTexts.CANCEL)
        // Until they choose, 2026-12-08 keeps its unsaved 5 × 105 and 2026-12-10 is still 8 × 60
        val kept = assertNotNull(app.store.read(DraftUsers.FIRST_ID).edit, "the changes to the workout of $day are kept")
        assertEquals(savedId, kept.workoutId, "the kept changes are those of the workout of $day")
        assertEquals(listOf("5" to "105"), kept.exercises.single().sets.map { it.reps to it.weight }, "the kept set of $day")
        assertEquals(0, api.saveCalls, "nothing was saved")
        pressDialogButton(UnsavedTexts.CANCEL)
        openScreen(HistoryTexts.PRS)
        openScreen(HistoryTexts.CALENDAR)
        openDay(day)
        assertSaysUnsavedChanges(day)
        openDay("2026-12-10")
        assertShownText("8 × 60")
        assertEquals(0, textCount("8 × 65"), "2026-12-10 does not show 8 × 65")
    }

    // ---- US-3.AC-8 -------------------------------------------------------------------------------------------------------------

    /** A saved workout of 2026-12-08 with 5 × 100, changed to 5 × 105, and saved without a connection. */
    private suspend fun ComposeUiTest.changedAndSavedWithoutConnection(): DraftApi {
        val api = apiWithSavedWorkout()
        openApp(api)
        openSavedWorkoutOf(day, savedAt)
        fill(lift, 1, "5", "105")
        api.saveBehaviour = ApiBehaviour.NoConnection
        saveWorkout()
        waitForCellState(day, SaveTexts.NOT_SAVED)
        return api
    }

    @Test
    fun `tst_005_tc_3_8_1 saving changes without a connection leaves the day at 5 × 100 marked Not saved`() = runComposeUiTest {
        // Given a saved workout of 2026-12-08 with 5 × 100, changed to 5 × 105; the device has no connection
        // When the user saves the changes
        changedAndSavedWithoutConnection()

        // Then 2026-12-08 still shows 5 × 100, marked "Not saved", with "Try again" and "Open workout"
        openDay(day)
        assertShownText(UnsavedTexts.SAVED_SET)
        assertEquals(0, textCount(UnsavedTexts.CHANGED_SET), "the day does not show ${UnsavedTexts.CHANGED_SET}")
        assertTrue(cellStateParts(day).orEmpty().contains(SaveTexts.NOT_SAVED), "the cell of $day says \"${SaveTexts.NOT_SAVED}\"")
        assertButtonShown(SaveTexts.TRY_AGAIN)
        assertButtonShown(SaveTexts.OPEN_WORKOUT)
    }

    @Test
    fun `tst_005_tc_3_8_2 Try again saves the changes and the day shows 5 × 105 without the Not saved mark`() = runComposeUiTest {
        // Given the workout of TC-3.8.1; the connection is back
        val api = changedAndSavedWithoutConnection()
        api.saveBehaviour = ApiBehaviour.Succeeds

        // When the user chooses "Try again"
        pressControl(SaveTexts.TRY_AGAIN)

        // Then 2026-12-08 shows 5 × 105, without the "Not saved" mark
        waitUntil("the day shows the saved 5 × 105", 5_000) {
            cellStateParts(day)?.none { it == SaveTexts.SAVING || it == SaveTexts.NOT_SAVED } == true && shown(UnsavedTexts.CHANGED_SET)
        }
        assertEquals(0, textCount(SaveTexts.NOT_SAVED), "no \"${SaveTexts.NOT_SAVED}\" is shown")
        assertTrue(!hasNodeWithText(SaveTexts.TRY_AGAIN), "\"${SaveTexts.TRY_AGAIN}\" is gone")
        assertEquals(1, api.updated.size, "the changes were stored")
    }

    private fun ComposeUiTest.hasNodeWithText(text: String) =
        onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
}

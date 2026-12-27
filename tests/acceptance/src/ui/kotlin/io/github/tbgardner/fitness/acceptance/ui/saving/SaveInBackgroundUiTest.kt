@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.saving

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SaveTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertBackSquatSet1
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertOnWorkoutScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertOrderedLeftToRight
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.calendarStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.cellStateParts
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellParts
import io.github.tbgardner.fitness.acceptance.ui.support.enterAndSaveNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.enterNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.fieldShowsError
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.selectedDays
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.storedBySave
import io.github.tbgardner.fitness.acceptance.ui.support.textCount
import io.github.tbgardner.fitness.acceptance.ui.support.waitForCellState
import io.github.tbgardner.fitness.acceptance.ui.support.waitForMonth
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import io.github.tbgardner.fitness.app.resources.workout_error_not_saved
import io.ktor.http.HttpStatusCode
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.TimeSource

/**
 * Saving in the background (CP-005/US-3; TST-005 TC-3.1.1, TC-3.3.1 to TC-3.3.3, TC-3.4.1, TC-3.6.1, TC-3.7.1, TC-3.7.2,
 * TC-3.9.2, level ui), on the shared screens with the API faked and the clock at 2026-12-25 18:05. The words are those of
 * ARCH-005 §3.2. The implementing tasks of PLAN-005 that add the keeper (D-6) and the calendar's states are not merged yet: until
 * then these tests fail because the behaviour is missing. A case with examples is one test per example row, each with the case
 * ID in its name.
 */
class SaveInBackgroundUiTest {
    private val today = "2026-12-25"

    private suspend fun ComposeUiTest.openApp(api: DraftApi, store: RestartableApp? = null): RestartableApp {
        val app = store ?: RestartableApp(this)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    // ---- US-3.AC-1, NFR-2, NFR-5 -----------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_3_1_1 saving a workout dated today shows the calendar within 1 second with today saving`() = runComposeUiTest {
        // Given a valid workout dated today, and a server that does not answer
        val api = DraftApi().also { it.saveBehaviour = ApiBehaviour.NeverAnswers }
        openApp(api)
        enterNewWorkout(dateTime = "$today 18:05")

        // When the user chooses "Save workout"
        val started = TimeSource.Monotonic.markNow()
        saveWorkout()
        waitUntil("the calendar is shown, with the state of today's cell", 1_000) { cellStateParts(today) != null }
        val took = started.elapsedNow()

        // Then within 1 second the calendar is shown
        assertTrue(took < 1.seconds, "the calendar was shown after $took, within 1 second, with the server not answering")
        assertCalendarShown()
        // and today's cell shows that a workout is being saved, with words and not by colour alone
        assertTrue(
            cellStateParts(today).orEmpty().contains(SaveTexts.SAVING),
            "today's cell says \"${SaveTexts.SAVING}\": ${cellStateParts(today)}",
        )
        assertEquals(1, api.saveCalls, "the save was sent, and the server never answered")
    }

    // ---- US-3.AC-3 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.assertNotSavedAfter(fault: ApiBehaviour) {
        // Given a new workout of 2026-12-25 with Back Squat, 5 × 100, and the fault shown
        val api = DraftApi().also { it.saveBehaviour = fault }
        openApp(api)
        enterNewWorkout(dateTime = "$today 18:05")

        // When the user saves it
        saveWorkout()

        // Then 2026-12-25 shows "Not saved", with "Try again" and "Open workout"
        waitForCellState(today, SaveTexts.NOT_SAVED)
        assertButtonShown(SaveTexts.TRY_AGAIN)
        assertButtonShown(SaveTexts.OPEN_WORKOUT)
        // and "Open workout" shows Back Squat, 5 × 100, with a message that it was not saved
        pressControl(SaveTexts.OPEN_WORKOUT)
        assertOnWorkoutScreen()
        assertShownText(Lift.BACK_SQUAT.name)
        assertBackSquatSet1("5", "100")
        assertShownText(getString(Res.string.workout_error_not_saved))
    }

    @Test
    fun `tst_005_tc_3_3_1 the device has no connection - the day shows Not saved with Try again and Open workout`() = runComposeUiTest {
        assertNotSavedAfter(ApiBehaviour.NoConnection)
    }

    @Test
    fun `tst_005_tc_3_3_1 the server answers with an error - the day shows Not saved with Try again and Open workout`() = runComposeUiTest {
        assertNotSavedAfter(ApiBehaviour.Fails(HttpStatusCode.InternalServerError, "INTERNAL_ERROR"))
    }

    @Test
    fun `tst_005_tc_3_3_2 a date only the server refuses leaves the day Not saved and opens with the date message`() = runComposeUiTest {
        // TST-005 TC-3.3.2
        // Given a workout that passes the checks on the device, but whose date the server refuses as in the future
        val api = DraftApi().also { it.saveBehaviour = ApiBehaviour.Fails(HttpStatusCode.UnprocessableEntity, "FUTURE_DATE") }
        openApp(api)
        enterNewWorkout(dateTime = "$today 18:05")

        // When the user saves it, and then chooses "Open workout"
        saveWorkout()
        waitForCellState(today, SaveTexts.NOT_SAVED)
        // Then the day shows "Not saved"
        assertTrue(cellStateParts(today).orEmpty().contains(SaveTexts.NOT_SAVED), "the day shows \"${SaveTexts.NOT_SAVED}\"")
        pressControl(SaveTexts.OPEN_WORKOUT)
        // and the workout opens with the message about the date and everything entered
        assertOnWorkoutScreen()
        assertShownText(getString(Res.string.workout_error_future_date))
        assertShownText(Lift.BACK_SQUAT.name)
        assertBackSquatSet1("5", "100")
    }

    // ---- US-3.AC-3, edge case: found before the calendar is shown ---------------------------------------------------------------

    private fun ComposeUiTest.assertStaysOnWorkoutScreen(api: DraftApi, errorShown: () -> Boolean, what: String) {
        // When the user chooses "Save workout"
        saveWorkout()

        // Then the workout screen stays open with the error, and the calendar is not shown
        assertOnWorkoutScreen()
        assertTrue(errorShown(), what)
        assertTrue(dayCellParts().isEmpty(), "the calendar is not shown: no day cell is there")
        assertEquals(0, api.saveCalls, "nothing was sent")
    }

    @Test
    fun `tst_005_tc_3_3_3 reps 0 with weight 100 keeps the workout screen open with an error`() = runComposeUiTest {
        // Given a new workout with Back Squat, reps 0, weight 100
        val api = DraftApi()
        openApp(api)
        enterNewWorkout(reps = "0", weight = "100")

        assertStaysOnWorkoutScreen(api, { fieldShowsError(Lift.BACK_SQUAT.reps(1)) }, "the reps field shows an error")
    }

    @Test
    fun `tst_005_tc_3_3_3 a date and time of tomorrow keeps the workout screen open with an error`() = runComposeUiTest {
        // Given a new workout with a date and time of tomorrow (today is 2026-12-25 18:05)
        val api = DraftApi()
        openApp(api)
        enterNewWorkout(dateTime = "2026-12-26 18:05")

        val message = getString(Res.string.workout_error_future_date)
        assertStaysOnWorkoutScreen(api, { shown(message) }, "the error about the date is shown")
    }

    // ---- US-3.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_3_4_1 Try again shows the workout being saved and then saved with 5 × 100`() = runComposeUiTest {
        // Given a workout of 2026-12-25 with 5 × 100 that is "Not saved"
        val api = DraftApi().also { it.saveBehaviour = ApiBehaviour.NoConnection }
        openApp(api)
        enterAndSaveNewWorkout(dateTime = "$today 18:05")
        waitForCellState(today, SaveTexts.NOT_SAVED)
        // and the connection is back; the answer is held for a moment, so that the state in between can be seen
        val held = ApiBehaviour.Held()
        api.saveBehaviour = held

        // When the user chooses "Try again"
        pressControl(SaveTexts.TRY_AGAIN)

        // Then 2026-12-25 shows that the workout is being saved
        waitForCellState(today, SaveTexts.SAVING)
        assertTrue(!cellStateParts(today).orEmpty().contains(SaveTexts.NOT_SAVED), "the day is no longer \"${SaveTexts.NOT_SAVED}\"")
        // and then the saved workout with 5 × 100
        held.release()
        waitUntil("the day shows the saved workout with 5 × 100", 5_000) {
            cellStateParts(today)?.none { it == SaveTexts.SAVING || it == SaveTexts.NOT_SAVED } == true && shown(SaveTexts.SAVED_SET)
        }
        assertEquals(1, api.created.size, "the workout was stored")
    }

    // ---- US-3.AC-6 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.closeDuringSaveAndReopen(serverStoredIt: Boolean): DraftApi {
        // Given a workout of 2026-12-25 with 5 × 100 that is being saved
        val first = DraftApi().also { it.saveBehaviour = ApiBehaviour.NeverAnswers }
        val app = openApp(first)
        enterAndSaveNewWorkout(dateTime = "$today 18:05")
        waitUntil("the save reached the server", 5_000) { first.saveCalls == 1 }
        waitForCellState(today, SaveTexts.SAVING)

        // and the app is closed before the answer: the server stored it, or the request never reached it
        val second = DraftApi()
        if (serverStoredIt) second.workouts += storedBySave(first)
        app.close()

        // When the user opens the app again
        app.openAndLogIn(DraftUsers.cognito(), second.client())
        waitForMonth("December 2026", "2026-12")
        return second
    }

    @Test
    fun `tst_005_tc_3_6_1 closing the app during a save the server stored shows the workout once as saved`() = runComposeUiTest {
        closeDuringSaveAndReopen(serverStoredIt = true)

        // Then the workout is there, exactly once, saved, with 5 × 100
        waitUntil("the workout is shown as saved", 5_000) {
            cellStateParts(today)?.none { it == SaveTexts.SAVING || it == SaveTexts.NOT_SAVED } == true && shown(SaveTexts.SAVED_SET)
        }
        openDay(today)
        assertEquals(1, textCount(SaveTexts.SAVED_SET), "the workout's set 5 × 100 is shown once")
        assertEquals(0, textCount(SaveTexts.NOT_SAVED), "the workout is not \"${SaveTexts.NOT_SAVED}\"")
    }

    @Test
    fun `tst_005_tc_3_6_1 closing the app during a save that never arrived shows the workout once as Not saved`() = runComposeUiTest {
        closeDuringSaveAndReopen(serverStoredIt = false)

        // Then the workout is there, exactly once, as "Not saved", with 5 × 100
        waitForCellState(today, SaveTexts.NOT_SAVED)
        openDay(today)
        assertEquals(1, textCount(SaveTexts.OPEN_WORKOUT), "one workout is offered to open")
        assertEquals(1, textCount(SaveTexts.NOT_SAVED), "one workout is \"${SaveTexts.NOT_SAVED}\"")
        pressControl(SaveTexts.OPEN_WORKOUT)
        assertBackSquatSet1("5", "100")
    }

    // ---- US-3.AC-7 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_3_7_1 while a workout is being saved Log workout is disabled and opens no workout`() = runComposeUiTest {
        // Given a new workout that is being saved, while the server does not answer
        val api = DraftApi().also { it.saveBehaviour = ApiBehaviour.NeverAnswers }
        openApp(api)
        enterAndSaveNewWorkout(dateTime = "$today 18:05")
        waitForCellState(today, SaveTexts.SAVING)

        // When the user looks at the "Log workout" button and chooses it
        calendarStartButton().assertIsNotEnabled()
        calendarStartButton().performClick()
        waitForIdle()

        // Then the button is disabled, and no workout opens
        calendarStartButton().assertIsNotEnabled()
        assertNotShownText(WorkoutTexts.SAVE_WORKOUT)
        assertCalendarShown()
    }

    @Test
    fun `tst_005_tc_3_7_2 after a failed save the button says Continue workout and opens the Not saved workout`() = runComposeUiTest {
        // Given a new workout with 5 × 100 whose save failed
        val api = DraftApi().also { it.saveBehaviour = ApiBehaviour.NoConnection }
        openApp(api)
        enterAndSaveNewWorkout(dateTime = "$today 18:05")
        waitForCellState(today, SaveTexts.NOT_SAVED)

        // When the user chooses the button at the bottom right
        assertEquals(0, textCount(WorkoutTexts.LOG_WORKOUT), "the button no longer says \"${WorkoutTexts.LOG_WORKOUT}\"")
        assertButtonShown(SaveTexts.CONTINUE_WORKOUT)
        onNode(hasText(SaveTexts.CONTINUE_WORKOUT) and hasClickAction()).performClick()
        waitForIdle()

        // Then it says "Continue workout" and opens the workout that is "Not saved", with 5 × 100
        assertOnWorkoutScreen()
        assertBackSquatSet1("5", "100")
        assertShownText(getString(Res.string.workout_error_not_saved))
    }

    // ---- US-3.AC-9 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_3_9_2 saving a workout of 2026-11-20 shows November 2026 with that day selected and its state`() = runComposeUiTest {
        // Given a valid workout dated 2026-11-20; today is 2026-12-25
        val held = ApiBehaviour.Held()
        val api = DraftApi().also { it.saveBehaviour = held }
        openApp(api)
        enterNewWorkout(dateTime = "2026-11-20 18:00")

        // When the user saves it
        saveWorkout()

        // Then the calendar shows November 2026 with 2026-11-20 selected and the state of the save on that day
        waitForMonth("November 2026", "2026-11")
        assertEquals(listOf("2026-11-20"), selectedDays(), "the selected day")
        assertTrue(cellStateParts("2026-11-20").orEmpty().contains(SaveTexts.SAVING), "2026-11-20 says \"${SaveTexts.SAVING}\"")
        // weeks start on Monday, with controls for the previous and the next month and a colour legend
        assertOrderedLeftToRight(HistoryTexts.WEEKDAYS)
        assertButtonShown(HistoryTexts.PREVIOUS_MONTH)
        assertButtonShown(HistoryTexts.NEXT_MONTH)
        assertShownText(HistoryTexts.LEGEND)
        held.release()
    }
}

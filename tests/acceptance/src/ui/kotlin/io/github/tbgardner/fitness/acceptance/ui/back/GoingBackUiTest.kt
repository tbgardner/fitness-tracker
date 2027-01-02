@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.back

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.GoingBackTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnsavedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutControlTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertBackSquatWorkoutUnchanged
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShownAtOnce
import io.github.tbgardner.fitness.acceptance.ui.support.assertDiscardQuestionShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertEntryCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertPickerAsLeft
import io.github.tbgardner.fitness.acceptance.ui.support.assertPrsShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertSet105
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertWorkoutScreenGone
import io.github.tbgardner.fitness.acceptance.ui.support.chooseRestOver
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasBackIcon
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openDetailsOf
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseMenu
import io.github.tbgardner.fitness.acceptance.ui.support.openSavedWorkoutOf
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutMenu
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressDeleteWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.pressDiscardWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.pressMenuEntry
import io.github.tbgardner.fitness.acceptance.ui.support.pressPhoneBack
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.pressTopBarBack
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedBackSquat
import io.github.tbgardner.fitness.acceptance.ui.support.search
import io.github.tbgardner.fitness.acceptance.ui.support.selectFilter
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.textCount
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForExplanation
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestOverButton
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.waitForText
import io.github.tbgardner.fitness.app.rest.RestAlertState
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Go back (CP-010/US-2; TST-010 TC-2.1.1, TC-2.1.2, TC-2.1.3, TC-2.1.4, TC-2.2.2, TC-2.3.1, TC-2.3.2, TC-2.4.1 and TC-2.5.1, level ui), on the shared
 * screens on a phone of 360 × 800 dp, with the API faked, a set clock, in-memory stores that outlive the app's composition, and every
 * hint shown. The back button of the top bar is found by its name "Back", the phone's own way back is sent through the back dispatcher
 * ([pressPhoneBack]); the words are those of ARCH-010 §3.2. The order of going back is ARCH-010 D-8. Until the implementing tasks of
 * PLAN-010 are merged these tests fail because the behaviour is missing. A case with examples is one test per example row, each with
 * the case ID in its name.
 *
 * TC-2.3.2: "the workout was opened by tapping a rest alert" is the platform's tap (`Phone.openWorkout`) while the user is on PRs, so
 * that Calendar after going back is not simply the screen the user came from.
 */
class GoingBackUiTest {
    private val squat = Lift.BACK_SQUAT
    private val day = "2026-12-08"
    private val savedAt = "17:00"
    private val savedId = "00000000-0000-4000-8000-000000000108"
    private val account = RestNow.ACCOUNT

    private fun apiWithSavedWorkout() = DraftApi().also { it.workouts += savedBackSquat(savedId, day, savedAt, 5, 100.0) }

    private fun ComposeUiTest.phoneApp() = RestartableApp(this, widthDp = PhoneScreen.SMALL_WIDTH, heightDp = PhoneScreen.SMALL_HEIGHT)

    private suspend fun ComposeUiTest.openApp(api: DraftApi, app: RestartableApp = phoneApp(), clock: SetClock? = null): RestartableApp {
        if (clock == null) {
            app.openAndLogIn(DraftUsers.cognito(), api.client(account))
        } else {
            app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        }
        return app
    }

    /** From Calendar: a new workout with Back Squat and the set 5 × 100. */
    private fun ComposeUiTest.newWorkoutWithSquat() {
        startWorkoutWith(squat, sets = 1)
        fill(squat, 1, "5", "100")
    }

    /** Calendar says "Continue workout", and choosing it opens the workout as it was left. */
    private fun ComposeUiTest.assertContinuesWithTheSameWorkout(dateAndTime: String) {
        assertCalendarShownAtOnce(UnfinishedTexts.CONTINUE_WORKOUT)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        assertEquals(dateAndTime, valueOf(WorkoutTexts.DATE_TIME), "the workout opens with the same date and time")
        assertShownText(FakeExercises.BACK_SQUAT)
        assertBackSquatWorkoutUnchanged()
    }

    // ---- US-2.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_2_1_1 the back button shows Calendar at once and Continue workout opens the same workout`() = runComposeUiTest {
        // Given a new workout opened from Calendar, with Back Squat and the set 5 × 100
        openApp(DraftApi())
        newWorkoutWithSquat()
        val dateAndTime = valueOf(WorkoutTexts.DATE_TIME)

        // When the user chooses the back button in the top bar, and then "Continue workout"
        pressTopBarBack()

        // Then Calendar is shown at once, without a question; the workout opens with the same date and time, Back Squat and 5 × 100
        assertContinuesWithTheSameWorkout(dateAndTime)
    }

    @Test
    fun `tst_010_tc_2_1_2 the back button from a new workout with nothing entered leaves Log workout on Calendar`() = runComposeUiTest {
        // Given a new workout in which nothing was entered
        openApp(DraftApi())
        startNewWorkout()

        // When the user chooses the back button
        pressTopBarBack()

        // Then Calendar says "Log workout", not "Continue workout"
        assertWorkoutScreenGone()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        assertEquals(0, textCount(UnfinishedTexts.CONTINUE_WORKOUT), "Calendar does not say \"${UnfinishedTexts.CONTINUE_WORKOUT}\"")
    }

    @Test
    fun `tst_010_tc_2_1_3 back keeps a changed saved workout as unsaved changes, the server keeps 5 × 100`() = runComposeUiTest {
        // Given a saved workout in which the user changed 5 × 100 to 5 × 105
        val api = apiWithSavedWorkout()
        openApp(api)
        openSavedWorkoutOf(day, savedAt)
        fill(squat, 1, "5", "105")

        // When they choose the back button and open the workout again
        pressTopBarBack()
        assertWorkoutScreenGone()
        if (onAllNodes(hasText(savedAt, substring = true) and hasClickAction()).fetchSemanticsNodes().isEmpty()) openDay(day)
        openWorkoutAt(savedAt)
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)

        // Then it shows 5 × 105 and says that it has unsaved changes; the server still has 5 × 100
        assertSet105()
        assertShownText(GoingBackTexts.WORKOUT_HAS_UNSAVED_CHANGES)
        assertEquals(0, api.saveCalls, "nothing was sent to the server")
        val set = api.workouts.single().exercises.single().sets.single()
        assertEquals(5, set.reps, "the server has 5 reps")
        assertEquals(100.0, set.weightKg, "the server has 100 kg")
    }

    // ---- US-2.AC-1, what stands in the workout's place -------------------------------------------------------------------------

    private fun ComposeUiTest.assertNothingSavedRemovedOrAllowed(api: DraftApi, app: RestartableApp, before: List<Any>) {
        assertEquals(0, api.saveCalls, "nothing was saved")
        assertTrue(api.requests.none { it.method == HttpMethod.Delete }, "nothing was removed: no request to delete")
        assertEquals(before, api.workouts.toList(), "the user's workouts are as they were")
        assertEquals(0, app.alert.asked, "nothing was allowed: the phone was not asked for permission")
    }

    private suspend fun ComposeUiTest.backFromSavedWorkout(behaviour: ApiBehaviour) {
        // Given a user on a phone who opened a saved workout from Calendar, with the screen shown in its place
        val api = apiWithSavedWorkout()
        val app = openApp(api)
        openDay(day)
        val before = api.workouts.toList()
        api.behaviour = behaviour
        openWorkoutAt(savedAt)
        assertTrue(
            api.requests.any { it.method == HttpMethod.Get && it.path == "/workouts/$savedId" },
            "the app asked for the saved workout",
        )
        assertTrue(hasBackIcon(), "the screen in the workout's place has the icon \"Back\"")

        // When they choose the back button in the top bar
        pressTopBarBack()

        // Then Calendar is shown, and nothing was saved, removed or allowed
        assertCalendarShownAtOnce()
        assertNothingSavedRemovedOrAllowed(api, app, before)
    }

    @Test
    fun `tst_010_tc_2_1_4 back from a saved workout that is still loading shows Calendar and changes nothing`() = runComposeUiTest {
        backFromSavedWorkout(ApiBehaviour.NeverAnswers)
    }

    @Test
    fun `tst_010_tc_2_1_4 back from a saved workout that can't be loaded shows Calendar and changes nothing`() = runComposeUiTest {
        backFromSavedWorkout(ApiBehaviour.Fails(HttpStatusCode.InternalServerError, "INTERNAL_ERROR"))
    }

    @Test
    fun `tst_010_tc_2_1_4 back from the explanation of the notifications shows Calendar and changes nothing`() = runComposeUiTest {
        // Given a user on a phone who opened a workout from Calendar, with the explanation of the notifications shown in its place
        val api = DraftApi().also { it.rest.seed(account, timerOn = true) }
        val app = phoneApp()
        app.switchTo(Device(alert = FakeRestAlert(RestAlertState.NotAsked)))
        openApp(api, app)
        startNewWorkout()
        waitForExplanation()
        assertTrue(hasBackIcon(), "the explanation has the icon \"Back\"")

        // When they choose the back button in the top bar
        pressTopBarBack()

        // Then Calendar is shown, and nothing was saved, removed or allowed
        assertCalendarShownAtOnce()
        assertNothingSavedRemovedOrAllowed(api, app, emptyList())
        assertEquals(RestAlertState.NotAsked, app.alert.state, "the notifications are still not allowed")
    }

    // ---- US-2.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_2_2_2 the phone's own way back does what the back button does`() = runComposeUiTest {
        // Given a workout with the set 5 × 100
        val app = openApp(DraftApi())
        newWorkoutWithSquat()
        val dateAndTime = valueOf(WorkoutTexts.DATE_TIME)

        // When the phone reports its own way back
        pressPhoneBack(app.phone)

        // Then the same happens as with the back button in the top bar
        assertContinuesWithTheSameWorkout(dateAndTime)
    }

    // ---- US-2.AC-3 -------------------------------------------------------------------------------------------------------------

    private fun restApi() = DraftApi().also { it.rest.seed(account, timerOn = true) }

    @Test
    fun `tst_010_tc_2_3_1 Rest over opened from PRs and then back shows PRs`() = runComposeUiTest {
        // Given a user on PRs while a rest of the current workout is over
        val clock = SetClock(RestNow.AT)
        openApp(restApi(), clock = clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        openScreen(NavigationTexts.PRS)
        moveClock(clock, 180.seconds)
        waitForRestOverButton()

        // When they choose "Rest over" and then go back
        chooseRestOver()
        assertSetShown(squat, 2)
        pressTopBarBack()

        // Then PRs is shown
        assertPrsShown()
    }

    @Test
    fun `tst_010_tc_2_3_2 a workout opened by tapping a rest alert leads back to Calendar`() = runComposeUiTest {
        // Given a workout opened by tapping a rest alert, while the user was on PRs
        val clock = SetClock(RestNow.AT)
        val app = openApp(restApi(), clock = clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        openScreen(NavigationTexts.PRS)
        assertPrsShown()
        app.phone.openWorkout.request()
        waitForIdle()
        assertSetShown(squat, 2)

        // When the user goes back
        pressTopBarBack()

        // Then Calendar is shown
        assertCalendarShownAtOnce()
    }

    // ---- US-2.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_2_4_1 back from an exercise's details shows the picker as it was, back again shows the workout`() = runComposeUiTest {
        // Given a workout with Back Squat. In the exercise picker the user typed "row", chose the filter Back and opened the details
        // of an exercise
        openApp(DraftApi())
        startWorkoutWith(squat, sets = 1)
        pressControl(WorkoutTexts.ADD_EXERCISE)
        search("row")
        selectFilter(MuscleGroup.BACK)
        openDetailsOf(FakeExercises.BARBELL_ROW)
        assertShownText(FakeExercises.BARBELL_ROW)

        // When they go back twice
        pressTopBarBack()

        // Then first the picker is shown with "row" and the filter Back
        assertPickerAsLeft("row", MuscleGroup.BACK)
        assertEntryCountOf(FakeExercises.BARBELL_ROW, 0)

        // then the workout, still with Back Squat only
        pressTopBarBack()
        assertBackSquatWorkoutUnchangedWithoutFill()
        assertEntryCountOf(FakeExercises.BARBELL_ROW, 0)
        assertNotShownText(WorkoutTexts.SEARCH_EXERCISES)
    }

    /** The workout is on the screen with Back Squat and one empty set, nothing else (the user typed no numbers in TC-2.4.1). */
    private fun ComposeUiTest.assertBackSquatWorkoutUnchangedWithoutFill() {
        assertShownText(WorkoutTexts.SAVE_WORKOUT)
        assertSetShown(squat, 1)
        assertSetShown(squat, 2, shown = false)
        assertEquals("", repsOf(squat, 1), "set 1 is as it was")
    }

    // ---- US-2.AC-5 -------------------------------------------------------------------------------------------------------------

    /** A workout with Back Squat 5 × 100, with [open] showing the thing; the phone's way back closes only that. */
    private suspend fun ComposeUiTest.backClosesOnly(
        saved: Boolean = false,
        open: ComposeUiTest.() -> Unit,
        assertClosed: ComposeUiTest.() -> Unit,
    ) {
        // Given a workout with Back Squat 5 × 100, with the thing shown open
        val app: RestartableApp
        if (saved) {
            app = openApp(apiWithSavedWorkout())
            openSavedWorkoutOf(day, savedAt)
        } else {
            app = openApp(DraftApi())
            newWorkoutWithSquat()
        }
        open()

        // When the user goes back
        pressPhoneBack(app.phone)

        // Then only that closes; the workout is on the screen, unchanged
        assertClosed()
        assertBackSquatWorkoutUnchanged()
    }

    @Test
    fun `tst_010_tc_2_5_1 back closes only the menu of the top bar`() = runComposeUiTest {
        backClosesOnly(
            open = { assertTrue(openWorkoutMenu(), "the top bar has the icon \"${WorkoutControlTexts.MORE}\"") },
            assertClosed = {
                assertTrue(!hasControl(UnfinishedTexts.DISCARD_WORKOUT), "the menu of the top bar is closed")
                assertTrue(hasControl(WorkoutControlTexts.MORE), "the icon \"${WorkoutControlTexts.MORE}\" is still on the screen")
            },
        )
    }

    @Test
    fun `tst_010_tc_2_5_1 back closes only the menu of Back Squat`() = runComposeUiTest {
        backClosesOnly(
            open = {
                assertTrue(openExerciseMenu(squat.name), "Back Squat has the icon \"${WorkoutControlTexts.moreFor(squat.name)}\"")
                assertTrue(hasControl(WorkoutControlTexts.REMOVE_EXERCISE), "the menu of Back Squat is open")
            },
            assertClosed = { assertTrue(!hasControl(WorkoutControlTexts.REMOVE_EXERCISE), "the menu of Back Squat is closed") },
        )
    }

    @Test
    fun `tst_010_tc_2_5_1 back closes only the question before discarding`() = runComposeUiTest {
        backClosesOnly(
            open = {
                pressDiscardWorkout()
                assertDiscardQuestionShown()
            },
            assertClosed = { assertNotShownText(UnfinishedTexts.DISCARD_HEADING) },
        )
    }

    @Test
    fun `tst_010_tc_2_5_1 back closes only the question before deleting, in a saved workout`() = runComposeUiTest {
        backClosesOnly(
            saved = true,
            open = {
                pressDeleteWorkout()
                waitForText(UnsavedTexts.CONFIRM_DELETION)
            },
            assertClosed = { assertNotShownText(UnsavedTexts.CONFIRM_DELETION) },
        )
    }

    @Test
    fun `tst_010_tc_2_5_1 back closes only the bins of Remove sets`() = runComposeUiTest {
        backClosesOnly(
            open = {
                assertTrue(openExerciseMenu(squat.name), "Back Squat has the icon \"${WorkoutControlTexts.moreFor(squat.name)}\"")
                pressMenuEntry(WorkoutControlTexts.REMOVE_SETS)
                assertTrue(hasControl(WorkoutControlTexts.DONE), "the bins are open: \"${WorkoutControlTexts.DONE}\" is shown")
            },
            assertClosed = {
                assertTrue(!hasControl(WorkoutControlTexts.DONE), "the bins are closed: \"${WorkoutControlTexts.DONE}\" is gone")
                assertTrue(
                    hasControl(WorkoutControlTexts.moreFor(squat.name)),
                    "the menu icon \"${WorkoutControlTexts.moreFor(squat.name)}\" is back in the place of the check mark",
                )
            },
        )
    }
}

@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.drafts

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertDiscardQuestionShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoExercises
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoWorkoutRequest
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.buttonCount
import io.github.tbgardner.fitness.acceptance.ui.support.dayCellParts
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.personalRecord
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressInQuestion
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.pressWorkoutButton
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForDot
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * A workout that is not saved yet (CP-005/US-1 and US-8.AC-5; TST-005 TC-1.1.2 to TC-1.4.2 and TC-8.5.2, level ui), on the shared
 * screens with the API faked, an in-memory draft store that outlives the app's composition and the clock at 2026-12-25 18:05. The
 * words are those of ARCH-005 §3.2. The implementing tasks keep the workout on the device and change the calendar's button (PLAN-005
 * TASK-4 and the tasks after it); until they are merged these tests fail because the behaviour is missing.
 *
 * The workout is built with the screen's own buttons, as a user does. "Leaves it for the calendar" is a choice in the navigation
 * (UXD-005 §5: leaving needs no question). Every test ends with the check that no request with the workout was sent (CP-005/NFR-4).
 */
class UnfinishedWorkoutUiTest {
    private val squat = Lift.BACK_SQUAT
    private val squatId = Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS)

    private suspend fun ComposeUiTest.openApp(api: DraftApi, app: RestartableApp = RestartableApp(this)): RestartableApp {
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    /** From Calendar: a new workout with Back Squat, 5 × 100 and 5 × 105, which is not saved. */
    private fun ComposeUiTest.logBackSquat() {
        startWorkoutWith(squat, sets = 2)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
    }

    private fun ComposeUiTest.assertBackSquat() {
        assertSetShown(squat, 1)
        assertSetShown(squat, 2)
        assertEquals("5", repsOf(squat, 1), "set 1 has 5 reps")
        assertEquals("100", weightOf(squat, 1), "set 1 has 100 kg")
        assertEquals("5", repsOf(squat, 2), "set 2 has 5 reps")
        assertEquals("105", weightOf(squat, 2), "set 2 has 105 kg")
    }

    private fun ComposeUiTest.dateOfWorkout() = valueOf(WorkoutTexts.DATE_TIME)

    // ---- US-1.AC-1: the workout is kept -------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_1_2 a new workout with reps 5 and an empty weight is still there after PRs`() = runComposeUiTest {
        // Given a new workout with Back Squat, whose set 1 has reps 5 and an empty weight, not saved
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(squat, sets = 1)
        fill(squat, 1, "5", null)

        // When the user opens PRs, returns to the calendar and chooses "Continue workout"
        openScreen(HistoryTexts.PRS)
        openScreen(HistoryTexts.CALENDAR)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then the workout opens with Back Squat and set 1 with reps 5 and an empty weight
        assertShownText(FakeExercises.BACK_SQUAT)
        assertSetShown(squat, 1)
        assertEquals("5", repsOf(squat, 1), "set 1 has reps 5")
        assertEquals("", weightOf(squat, 1), "set 1 has an empty weight")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_1_3 a workout entered without a connection is there when the app is opened again`() = runComposeUiTest {
        // Given a new workout on a device that loses its connection (Back Squat is added while the exercises can still be listed)
        val offline = DraftApi()
        val app = openApp(offline)
        startNewWorkoutWithSquat()
        offline.behaviour = ApiBehaviour.NoConnection

        // The user then enters Back Squat, 5 × 100
        fill(squat, 1, "5", "100")

        // When they close the app and open it again on the same device, and choose "Continue workout"
        app.close()
        val back = DraftApi()
        openApp(back, app)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then the workout opens with Back Squat, 5 × 100: keeping it needed no connection
        assertShownText(FakeExercises.BACK_SQUAT)
        assertSetShown(squat, 1)
        assertEquals("5", repsOf(squat, 1), "set 1 has 5 reps")
        assertEquals("100", weightOf(squat, 1), "set 1 has 100 kg")
        assertNoWorkoutRequest(offline)
        assertNoWorkoutRequest(back)
    }

    private fun ComposeUiTest.startNewWorkoutWithSquat() {
        startWorkoutWith(squat, sets = 1)
    }

    @Test
    fun `tst_005_tc_1_1_4 an unfinished workout counts in no dots, no PR and no previous performance`() = runComposeUiTest {
        // Given an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05, and a saved workout of
        // 2026-12-22 with Back Squat, 5 × 95. No other workouts.
        val saved =
            savedWorkout("00000000-0000-4000-8000-000000000122", "2026-12-22T08:00:00+02:00", squatId, sets = listOf(SetDto(5, 95.0)))
        val api = DraftApi(
            workouts = mutableListOf(saved),
            records = mutableListOf(personalRecord("Back Squat", MuscleGroup.LEGS, 5, 95.0, saved.id, "2026-12-22T08:00:00+02:00")),
        )
        api.derivePrevious = true
        openApp(api)
        waitForDot("2026-12-22", MuscleGroup.LEGS)
        startWorkoutWith(squat, sets = 2)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        openScreen(HistoryTexts.CALENDAR)
        waitForStartButton(UnfinishedTexts.CONTINUE_WORKOUT)

        // When they look at the calendar, at the PRs and at the previous performance of Back Squat
        // Then the day 2026-12-25 has no dots
        waitForDot("2026-12-22", MuscleGroup.LEGS)
        val parts = dayCellParts().getValue(FixedTime.DRAFT_TODAY.toString())
        assertTrue(parts.none { it.endsWith(" dot") }, "the day 2026-12-25 has no dots, but its cell says $parts")

        // the Back Squat PR is 5 × 95
        openScreen(HistoryTexts.PRS)
        waitUntil("the PRs list Back Squat", 5_000) { shown(FakeExercises.BACK_SQUAT) }
        assertShownText("5 × 95")
        assertTrue(!shown("5 × 100") && !shown("5 × 105"), "no set of the unfinished workout is a PR")

        // and the previous performance is that of 2026-12-22
        openScreen(HistoryTexts.CALENDAR)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        waitUntil("the previous performance is shown", 5_000) { shown("22 December") }
        assertEquals("5 × 95", textOfLabelled(ExerciseTexts.previousOfSet(1)).removeSuffix(" kg"), "previous performance of set 1")
        assertNoWorkoutRequest(api)
    }

    // ---- US-1.AC-2: the date and time of the workout ------------------------------------------------------------------------------

    private fun ComposeUiTest.newWorkoutOnSelectedDay(selected: String): String {
        openDay(selected)
        pressStart(UnfinishedTexts.LOG_WORKOUT)
        return dateOfWorkout()
    }

    @Test
    fun `tst_005_tc_1_2_1 with 2026-12-08 selected a new workout opens with 2026-12-08 18-05`() = runComposeUiTest {
        // Given a logged-in user without an unfinished workout on Calendar. Now is 2026-12-25 18:05, and the calendar shows December
        val api = DraftApi()
        openApp(api)

        // When 2026-12-08 is selected and they choose "Log workout"
        val shown = newWorkoutOnSelectedDay("2026-12-08")

        // Then a new workout opens with the date and time shown in the table
        assertEquals("2026-12-08 18:05", shown, "the date and time of the new workout")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_2_1 with 2026-12-25 today selected a new workout opens with 2026-12-25 18-05`() = runComposeUiTest {
        // Given a logged-in user without an unfinished workout on Calendar. Now is 2026-12-25 18:05, and the calendar shows December
        val api = DraftApi()
        openApp(api)

        // When 2026-12-25 (today) is selected and they choose "Log workout"
        val shown = newWorkoutOnSelectedDay("2026-12-25")

        // Then a new workout opens with the date and time shown in the table
        assertEquals("2026-12-25 18:05", shown, "the date and time of the new workout")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_2_1 with 2026-12-31 a future day selected a new workout opens with 2026-12-25 18-05`() = runComposeUiTest {
        // Given a logged-in user without an unfinished workout on Calendar. Now is 2026-12-25 18:05, and the calendar shows December
        val api = DraftApi()
        openApp(api)

        // When 2026-12-31 (a future day) is selected and they choose "Log workout"
        val shown = newWorkoutOnSelectedDay("2026-12-31")

        // Then a new workout opens with the date and time shown in the table
        assertEquals("2026-12-25 18:05", shown, "the date and time of the new workout")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_2_2 the unfinished workout opens with its own date and time whichever day is selected`() = runComposeUiTest {
        // Given an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05. 2026-12-08 is selected
        val api = DraftApi()
        openApp(api)
        logBackSquat()
        openScreen(HistoryTexts.CALENDAR)
        openDay("2026-12-08")

        // When they choose "Continue workout"
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then the unfinished workout opens with its own date and time, 2026-12-25 18:05
        assertEquals("2026-12-25 18:05", dateOfWorkout(), "the date and time of the unfinished workout")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_2_3 with the selected day not in the month shown a new workout opens with now`() = runComposeUiTest {
        // Given a logged-in user without an unfinished workout who selected 2026-12-08 and then went to November 2026. Now is 2026-12-25 18:05
        val api = DraftApi()
        openApp(api)
        openDay("2026-12-08")
        pressControl(HistoryTexts.PREVIOUS_MONTH)
        waitUntil("November 2026 is shown", 5_000) { shown("November 2026") }

        // When they choose "Log workout"
        pressStart(UnfinishedTexts.LOG_WORKOUT)

        // Then a new workout opens with 2026-12-25 18:05, as the selected day is not in the month shown
        assertEquals("2026-12-25 18:05", dateOfWorkout(), "the date and time of the new workout")
        assertNoWorkoutRequest(api)
    }

    // ---- US-1.AC-3: nothing entered, nothing kept ---------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_3_1 leaving a new workout in which nothing was entered keeps nothing`() = runComposeUiTest {
        // Given a new workout opened from "Log workout", in which nothing was entered or changed
        val api = DraftApi()
        val app = openApp(api)
        startNewWorkout()

        // When the user leaves it for the calendar
        openScreen(HistoryTexts.CALENDAR)

        // Then the calendar says "Log workout", and choosing it opens a new workout without exercises
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        assertEquals(0, buttonCount(UnfinishedTexts.CONTINUE_WORKOUT), "the calendar does not say \"Continue workout\"")
        assertNull(app.store.read(DraftUsers.FIRST_ID).new, "nothing is kept on the device")
        pressStart(UnfinishedTexts.LOG_WORKOUT)
        assertNoExercises()
        assertNoWorkoutRequest(api)
    }

    // ---- US-1.AC-4: discard -----------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_1_4_1 discarding the workout removes it from the device and stores nothing on the server`() = runComposeUiTest {
        // Given an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05, open
        val api = DraftApi()
        val app = openApp(api)
        logBackSquat()

        // When the user chooses "Discard workout" and confirms
        pressWorkoutButton(UnfinishedTexts.DISCARD_WORKOUT)
        assertDiscardQuestionShown()
        pressInQuestion(UnfinishedTexts.DISCARD_WORKOUT)

        // Then the calendar says "Log workout", the workout is not on the device any more, and the server has no workout of 2026-12-25
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        assertEquals(0, buttonCount(UnfinishedTexts.CONTINUE_WORKOUT), "the calendar does not say \"Continue workout\"")
        assertNull(app.store.read(DraftUsers.FIRST_ID).new, "the workout is not on the device any more")
        assertTrue(api.workouts.none { it.localDate == FixedTime.DRAFT_TODAY }, "the server has no workout of 2026-12-25")
        assertNoWorkoutRequest(api)
    }

    @Test
    fun `tst_005_tc_1_4_2 cancelling the discard leaves the workout open as it was`() = runComposeUiTest {
        // Given an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05, open
        val api = DraftApi()
        val app = openApp(api)
        logBackSquat()

        // When the user chooses "Discard workout" and cancels the confirmation
        pressWorkoutButton(UnfinishedTexts.DISCARD_WORKOUT)
        assertDiscardQuestionShown()
        pressInQuestion(UnfinishedTexts.CANCEL)

        // Then the workout is still open with Back Squat, 5 × 100 and 5 × 105
        assertShownText(FakeExercises.BACK_SQUAT)
        assertBackSquat()
        assertNotNull(app.store.read(DraftUsers.FIRST_ID).new, "the workout is still on the device")
        assertNoWorkoutRequest(api)
    }

    // ---- US-8.AC-5: one button ----------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_8_5_2 with an unfinished workout the calendar has one button that says Continue workout`() = runComposeUiTest {
        // Given a user with an unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05
        val api = DraftApi()
        openApp(api)
        logBackSquat()

        // When they look at the calendar
        openScreen(HistoryTexts.CALENDAR)
        waitForStartButton(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then there is exactly one button, and it says "Continue workout" in place of "Log workout"
        assertEquals(1, buttonCount(UnfinishedTexts.CONTINUE_WORKOUT), "one button says \"Continue workout\"")
        assertEquals(0, buttonCount(UnfinishedTexts.LOG_WORKOUT), "no button says \"Log workout\"")
        assertNoWorkoutRequest(api)
    }
}

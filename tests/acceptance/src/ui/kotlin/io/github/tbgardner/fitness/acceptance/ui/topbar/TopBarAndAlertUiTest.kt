@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.topbar

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.GoingBackTexts
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SIX_LIFTS
import io.github.tbgardner.fitness.acceptance.ui.support.SaveTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ScrollPosition
import io.github.tbgardner.fitness.acceptance.ui.support.TopBarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnsavedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutControlTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertAlertGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertAlertSays
import io.github.tbgardner.fitness.acceptance.ui.support.assertBackSquatWorkoutUnchanged
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertDiscardQuestionShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertEntryHasIconAndWords
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoExercises
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertOnWorkoutScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertSaveIconInTopBar
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertWorkoutScreenGone
import io.github.tbgardner.fitness.acceptance.ui.support.buttonCount
import io.github.tbgardner.fitness.acceptance.ui.support.cellStateParts
import io.github.tbgardner.fitness.acceptance.ui.support.chooseInTopBarMenu
import io.github.tbgardner.fitness.acceptance.ui.support.enterNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.enterSixExercises
import io.github.tbgardner.fitness.acceptance.ui.support.exercisesWithSets
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fieldShowsError
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.isBetween
import io.github.tbgardner.fitness.acceptance.ui.support.menuEntriesOffered
import io.github.tbgardner.fitness.acceptance.ui.support.named
import io.github.tbgardner.fitness.acceptance.ui.support.noSetsMessage
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openSavedWorkoutOf
import io.github.tbgardner.fitness.acceptance.ui.support.openTopBarMenu
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressAlertOk
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressDialogButton
import io.github.tbgardner.fitness.acceptance.ui.support.pressInQuestion
import io.github.tbgardner.fitness.acceptance.ui.support.pressRemoveExercise
import io.github.tbgardner.fitness.acceptance.ui.support.pressSaveIcon
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.requireTopBar
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedBackSquat
import io.github.tbgardner.fitness.acceptance.ui.support.scrollSetsTo
import io.github.tbgardner.fitness.acceptance.ui.support.showKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.sixExercisesSaved
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.tapField
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForCellState
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.acceptance.ui.support.windowSize
import io.ktor.http.HttpMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Save, discard and delete from the top bar, and the alert of a failed save (CP-010/US-3; TST-010 TC-3.1.1, TC-3.1.3, TC-3.2.1,
 * TC-3.3.1, TC-3.3.2, TC-3.3.3, TC-3.4.1, TC-3.4.2, TC-3.4.3 and TC-3.4.4, level ui), on the shared screens on a phone of 360 × 800 dp,
 * with the API faked, a set clock (2026-12-25 18:05 at UTC+2), in-memory stores that outlive the app's composition, and every hint
 * shown. Controls are found by the names of ARCH-010 §3.2: the icons "Save workout" and "More", their menu's entries, and the alert's
 * "OK". The messages are today's words. Until the implementing tasks of PLAN-010 are merged these tests fail because the behaviour
 * is missing. A case with examples is one test per example row, each with the case ID in its name.
 */
class TopBarAndAlertUiTest {
    private val squat = Lift.BACK_SQUAT
    private val day = "2026-12-08"
    private val savedAt = "17:00"
    private val savedId = "00000000-0000-4000-8000-000000000111"

    private fun apiWithSavedWorkout() = DraftApi().also { it.workouts += savedBackSquat(savedId, day, savedAt, 5, 100.0) }

    private suspend fun ComposeUiTest.openApp(api: DraftApi): RestartableApp {
        val app = RestartableApp(this, widthDp = PhoneScreen.SMALL_WIDTH, heightDp = PhoneScreen.SMALL_HEIGHT)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    /** The message is on the screen, drawn inside the window below the top bar. */
    private fun ComposeUiTest.assertMessageInView(message: String) {
        val box = onAllNodes(hasText(message), useUnmergedTree = true)[0].getBoundsInRoot()
        val top = requireTopBar().bottom
        val bottom = windowSize().bottom
        assertTrue(box.top >= top - 0.5.dp && box.bottom <= bottom + 0.5.dp, "\"$message\" at $box is in view below the top bar")
    }

    // ---- US-3.AC-1 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.saveFromTheBar(position: ScrollPosition, keyboard: Boolean) {
        // Given a workout with 6 exercises and a filled set, scrolled as shown
        val api = DraftApi()
        val app = openApp(api)
        enterSixExercises()
        val open = SIX_LIFTS.last()
        if (keyboard) {
            tapField(open.reps(1))
            showKeyboard(app.phone)
        }
        scrollSetsTo(open, position)

        // When the user looks at the screen
        // Then "Save workout" is the only save button and is visible in the top bar
        assertSaveIconInTopBar("scrolled to the ${position.name.lowercase()}${if (keyboard) " with the keyboard open" else ""}")

        // and when they choose it once, the workout is saved as entered
        pressSaveIcon()
        waitUntil("the workout is sent", 5_000) { api.createCalls >= 1 }
        assertEquals(1, api.createCalls, "choosing \"${TopBarTexts.SAVE_WORKOUT}\" once saves once")
        assertEquals(sixExercisesSaved(), api.created.single().exercisesWithSets(), "the workout is saved as entered")
    }

    @Test
    fun `tst_010_tc_3_1_1 the only save button is the check mark in the top bar, scrolled to the top without the keyboard`() =
        runComposeUiTest { saveFromTheBar(ScrollPosition.Top, keyboard = false) }

    @Test
    fun `tst_010_tc_3_1_1 the only save button is the check mark in the top bar, scrolled to the end without the keyboard`() =
        runComposeUiTest { saveFromTheBar(ScrollPosition.End, keyboard = false) }

    @Test
    fun `tst_010_tc_3_1_1 the only save button is the check mark in the top bar, scrolled to the middle with the keyboard open`() =
        runComposeUiTest { saveFromTheBar(ScrollPosition.Middle, keyboard = true) }

    @Test
    fun `tst_010_tc_3_1_3 while its changes are being saved a saved workout can be read, but Save workout and the menu cannot be used`() =
        runComposeUiTest {
            // Given a saved workout whose changes (5 × 105) are being saved, while the server does not answer yet
            val api = apiWithSavedWorkout()
            openApp(api)
            openSavedWorkoutOf(day, savedAt)
            fill(squat, 1, "5", "105")
            val held = ApiBehaviour.Held()
            api.saveBehaviour = held
            saveWorkout()
            waitForCellState(day, SaveTexts.SAVING)

            // When the user opens it
            openDay(day)
            openWorkoutAt(savedAt)
            waitUntil("the workout is shown", 5_000) { hasControl(WorkoutControlTexts.MORE) }

            // Then "Save workout" and the menu can't be used, and the workout can be read
            listOf(TopBarTexts.SAVE_WORKOUT, WorkoutControlTexts.MORE).forEach { name ->
                val nodes = onAllNodes(named(name)).fetchSemanticsNodes()
                assertTrue(nodes.isNotEmpty(), "\"$name\" is on the screen")
                assertTrue(nodes.all { SemanticsProperties.Disabled in it.config }, "\"$name\" can't be used")
            }
            assertShownText(FakeExercises.BACK_SQUAT)
            assertEquals("5", repsOf(squat, 1), "set 1 can be read: its reps")
            assertTrue(weightOf(squat, 1).isNotEmpty(), "set 1 can be read: its weight")
            held.release()
        }

    // ---- US-3.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_3_2_1 saving with 0 reps in the first of 6 exercises moves to that set and shows its message`() = runComposeUiTest {
        // Given a workout with 6 exercises whose first one has a set with 0 reps, scrolled to the last one
        val api = DraftApi()
        openApp(api)
        enterSixExercises(firstReps = "0")
        scrollSetsTo(SIX_LIFTS.last(), ScrollPosition.End)

        // When the user chooses "Save workout"
        pressSaveIcon()

        // Then nothing is saved; the set with 0 reps and its message are on the screen
        assertEquals(0, api.saveCalls, "nothing was saved")
        val first = SIX_LIFTS.first()
        val box = assertNotNull(fieldBox(first.reps(1)), "the reps of set 1 of ${first.name} are on the screen")
        assertTrue(
            box.isBetween(requireTopBar().bottom, windowSize().bottom),
            "the reps field at $box is in view, below the top bar",
        )
        assertEquals("0", valueOf(first.reps(1)), "the set has 0 reps")
        assertTrue(fieldShowsError(first.reps(1)), "the field shows an error")
        assertShownText(TopBarTexts.REPS_MESSAGE)
        assertMessageInView(TopBarTexts.REPS_MESSAGE)
    }

    // ---- US-3.AC-3 -------------------------------------------------------------------------------------------------------------

    private fun ComposeUiTest.assertMenuOffers(expected: List<String>) {
        openTopBarMenu()
        assertEquals(
            listOf(UnfinishedTexts.DISCARD_WORKOUT, UnsavedTexts.DISCARD_CHANGES, HistoryTexts.DELETE_WORKOUT).filter { it in expected },
            menuEntriesOffered(),
            "the menu offers exactly $expected",
        )
        expected.forEach { assertEntryHasIconAndWords(it) }
    }

    @Test
    fun `tst_010_tc_3_3_1 the menu of a new workout offers Discard workout`() = runComposeUiTest {
        // Given a new workout
        openApp(DraftApi())
        startNewWorkout()

        // When the user opens the menu of the top bar
        // Then it offers Discard workout, with an icon and words
        assertMenuOffers(listOf(UnfinishedTexts.DISCARD_WORKOUT))
    }

    @Test
    fun `tst_010_tc_3_3_1 the menu of a saved workout without changes offers Delete workout`() = runComposeUiTest {
        // Given a saved workout without changes
        openApp(apiWithSavedWorkout())
        openSavedWorkoutOf(day, savedAt)

        // When the user opens the menu of the top bar
        // Then it offers Delete workout, with an icon and words
        assertMenuOffers(listOf(HistoryTexts.DELETE_WORKOUT))
    }

    @Test
    fun `tst_010_tc_3_3_1 the menu of a saved workout with unsaved changes offers Discard changes and Delete workout`() = runComposeUiTest {
        // Given a saved workout with unsaved changes
        openApp(apiWithSavedWorkout())
        openSavedWorkoutOf(day, savedAt)
        fill(squat, 1, "5", "105")

        // When the user opens the menu of the top bar
        // Then it offers Discard changes and Delete workout, each with an icon and words
        assertMenuOffers(listOf(UnsavedTexts.DISCARD_CHANGES, HistoryTexts.DELETE_WORKOUT))
    }

    @Test
    fun `tst_010_tc_3_3_2 Discard workout asks first, Cancel keeps the workout and confirming leaves Calendar saying Log workout`() =
        runComposeUiTest {
            // Given a new workout with Back Squat 5 × 100
            val api = DraftApi()
            openApp(api)
            startWorkoutWith(squat, sets = 1)
            fill(squat, 1, "5", "100")

            // When the user chooses "Discard workout" in the menu
            chooseInTopBarMenu(UnfinishedTexts.DISCARD_WORKOUT)

            // Then they are asked first; after "Cancel" the workout is unchanged
            assertDiscardQuestionShown()
            pressInQuestion(UnfinishedTexts.CANCEL)
            assertNotShownText(UnfinishedTexts.DISCARD_HEADING)
            assertShownText(FakeExercises.BACK_SQUAT)
            assertBackSquatWorkoutUnchanged()

            // and after confirming, Calendar says "Log workout"
            chooseInTopBarMenu(UnfinishedTexts.DISCARD_WORKOUT)
            assertDiscardQuestionShown()
            pressInQuestion(UnfinishedTexts.DISCARD_WORKOUT)
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
            assertEquals(0, buttonCount(UnfinishedTexts.CONTINUE_WORKOUT), "Calendar does not say \"${UnfinishedTexts.CONTINUE_WORKOUT}\"")
            assertEquals(0, api.saveCalls, "nothing was saved")
        }

    @Test
    fun `tst_010_tc_3_3_3 Discard changes, once confirmed, leaves the workout as last saved`() = runComposeUiTest {
        // Given a saved workout with unsaved changes
        val api = apiWithSavedWorkout()
        openApp(api)
        openSavedWorkoutOf(day, savedAt)
        fill(squat, 1, "5", "105")

        // When the user chooses "Discard changes" in the menu and confirms
        chooseInTopBarMenu(UnsavedTexts.DISCARD_CHANGES)
        assertShownText(UnsavedTexts.DISCARD_CHANGES_HEADING)
        pressDialogButton(UnsavedTexts.DISCARD_CHANGES)

        // Then the workout is as last saved: 5 × 100, no unsaved changes
        if (!hasControl(TopBarTexts.SAVE_WORKOUT)) {
            openDay(day)
            openWorkoutAt(savedAt)
        }
        assertEquals("5", repsOf(squat, 1), "set 1 has 5 reps")
        assertEquals("100", weightOf(squat, 1), "set 1 has 100 kg")
        assertNotShownText(GoingBackTexts.WORKOUT_HAS_UNSAVED_CHANGES)
        assertEquals(0, api.saveCalls, "nothing was saved")
    }

    @Test
    fun `tst_010_tc_3_3_3 Delete workout, once confirmed, removes the workout from Calendar`() = runComposeUiTest {
        // Given a saved workout with unsaved changes
        val api = apiWithSavedWorkout()
        openApp(api)
        openSavedWorkoutOf(day, savedAt)
        fill(squat, 1, "5", "105")

        // When the user chooses "Delete workout" in the menu and confirms
        chooseInTopBarMenu(HistoryTexts.DELETE_WORKOUT)
        pressControl(UnsavedTexts.CONFIRM_DELETION)

        // Then the workout is gone from Calendar
        waitUntil("the workout is deleted", 5_000) { api.workouts.isEmpty() }
        assertWorkoutScreenGone()
        assertCalendarShown()
        openDay(day)
        assertNotShownText(UnsavedTexts.SAVED_SET)
        assertNotShownText(UnsavedTexts.CHANGED_SET)
        assertEquals(emptyList(), cellStateParts(day).orEmpty().filter { it != "Today" }, "the cell of $day has no workout")
    }

    // ---- US-3.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_3_4_1 saving a workout without exercises says Add at least one exercise in an alert and OK leaves it unchanged`() =
        runComposeUiTest {
            // Given a new workout without exercises
            val api = DraftApi()
            openApp(api)
            startNewWorkout()
            val dateTime = valueOf(WorkoutTexts.DATE_TIME)

            // When the user chooses "Save workout"
            pressSaveIcon()

            // Then an alert says "Add at least one exercise."
            assertAlertSays(TopBarTexts.NO_EXERCISES)

            // and after "OK" it is gone and the workout is unchanged
            pressAlertOk()
            assertAlertGone(TopBarTexts.NO_EXERCISES)
            assertOnWorkoutScreen()
            assertNoExercises()
            assertEquals(dateTime, valueOf(WorkoutTexts.DATE_TIME), "the date and time are as they were")
            assertEquals(0, api.saveCalls, "nothing was saved")
        }

    @Test
    fun `tst_010_tc_3_4_2 a date of tomorrow is told in an alert with today's words and nothing is saved`() = runComposeUiTest {
        // Given a workout whose date is tomorrow
        val api = DraftApi()
        openApp(api)
        enterNewWorkout(dateTime = TopBarTexts.TOMORROW)

        // When the user chooses "Save workout"
        pressSaveIcon()

        // Then an alert says today's words for it, and nothing is saved
        assertAlertSays(TopBarTexts.FUTURE_DATE)
        assertEquals(0, api.saveCalls, "nothing was saved")
    }

    @Test
    fun `tst_010_tc_3_4_2 a Back Squat without a filled set is told in an alert with today's words and nothing is saved`() =
        runComposeUiTest {
            // Given a workout in which Back Squat has no filled set
            val api = DraftApi()
            openApp(api)
            startWorkoutWith(squat, sets = 1)

            // When the user chooses "Save workout"
            pressSaveIcon()

            // Then an alert says today's words for it, and nothing is saved
            assertAlertSays(noSetsMessage(FakeExercises.BACK_SQUAT))
            assertEquals(0, api.saveCalls, "nothing was saved")
        }

    @Test
    fun `tst_010_tc_3_4_3 removing the last exercise of a saved workout and saving offers to delete it instead`() = runComposeUiTest {
        // Given a saved workout whose last exercise the user removed
        val api = apiWithSavedWorkout()
        openApp(api)
        openSavedWorkoutOf(day, savedAt)
        pressRemoveExercise(FakeExercises.BACK_SQUAT)

        // When they choose "Save workout"
        pressSaveIcon()

        // Then nothing is saved, and deleting the workout is offered instead
        assertButtonShown(TopBarTexts.DELETE_INSTEAD)
        assertEquals(0, api.saveCalls, "nothing was saved")
        assertTrue(api.requests.none { it.method == HttpMethod.Delete }, "the workout was only offered for deletion, not deleted")
    }

    @Test
    fun `tst_010_tc_3_4_4 a date of tomorrow and a set of 0 reps give an alert about the date with the set and its message behind it`() =
        runComposeUiTest {
            // Given a workout with a set of 0 reps, dated tomorrow
            val api = DraftApi()
            openApp(api)
            enterNewWorkout(reps = "0", weight = "100", dateTime = TopBarTexts.TOMORROW)

            // When the user chooses "Save workout" and then "OK"
            pressSaveIcon()
            assertAlertSays(TopBarTexts.FUTURE_DATE)
            pressAlertOk()

            // Then the alert was about the date; behind it, the set with its message is on the screen
            assertAlertGone(TopBarTexts.FUTURE_DATE)
            assertEquals("0", valueOf(squat.reps(1)), "the set has 0 reps")
            assertTrue(fieldShowsError(squat.reps(1)), "the reps field shows an error")
            assertShownText(TopBarTexts.REPS_MESSAGE)
            assertMessageInView(TopBarTexts.REPS_MESSAGE)
            assertEquals(0, api.saveCalls, "nothing was saved")
        }
}

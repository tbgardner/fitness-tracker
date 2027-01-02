@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.icons

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.DropTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.HintTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnsavedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonsAreIconsWithNames
import io.github.tbgardner.fitness.acceptance.ui.support.assertCursorIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOff
import io.github.tbgardner.fitness.acceptance.ui.support.assertHintAtIcon
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoCursor
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoHint
import io.github.tbgardner.fitness.acceptance.ui.support.assertOnWorkoutScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.chooseLogOut
import io.github.tbgardner.fitness.acceptance.ui.support.closeHintIfShown
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.hasButtonNamed
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.hintCount
import io.github.tbgardner.fitness.acceptance.ui.support.hintShown
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWeight
import io.github.tbgardner.fitness.acceptance.ui.support.letGoOfIcon
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.moveMouseAwayFrom
import io.github.tbgardner.fitness.acceptance.ui.support.moveMouseOver
import io.github.tbgardner.fitness.acceptance.ui.support.nameTextCount
import io.github.tbgardner.fitness.acceptance.ui.support.openSavedWorkoutOf
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutInDayPanelByAction
import io.github.tbgardner.fitness.acceptance.ui.support.pressAndKeepHoldingIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressBackIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressDialogButton
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.savedBackSquat
import io.github.tbgardner.fitness.acceptance.ui.support.selectDay
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForHint
import io.github.tbgardner.fitness.acceptance.ui.support.waitForText
import io.github.tbgardner.fitness.acceptance.ui.support.watchingThatNeverTwoHintsShow
import io.github.tbgardner.fitness.shared.hint.Hint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Icons that explain themselves (CP-010/US-6.AC-1 to AC-4; TST-010 TC-6.1.1, TC-6.2.1, TC-6.2.2, TC-6.2.3, TC-6.3.1, TC-6.3.2 and
 * TC-6.4.1, level ui), on the shared screens with a faked API, a phone of 440 × 740 dp (a window of 1280 × 800 dp where the case says
 * so), in-memory stores that outlive the app's composition and the set clock of the draft harness. Every test but the cases of the
 * hints starts with a store in which all hints were shown (TST-010 strategy ui); the cases of TC-6.2.x and TC-6.3.x use an empty one.
 * An unfinished workout that such a case opens is built on the same device with every hint shown, then the app is closed and the
 * device gets an empty hint store, so that no hint hides a control while the workout is built. The words are those of ARCH-010 §3.2.
 * Until the implementing tasks of PLAN-010 are merged these tests fail because the behaviour is missing. A case with examples is one
 * test per example row, each with the case ID in its name.
 */
class IconsAndHintsUiTest {
    private val squat = Lift.BACK_SQUAT

    /** 740 dp, as the other phone cases: a window higher than the test's root has a part that no touch can start in. */
    private val phoneHeight = 740
    private val day = "2026-12-08"
    private val savedAt = "17:00"
    private val savedId = "00000000-0000-4000-8000-000000000108"

    private fun apiWithSavedWorkout() = DraftApi().also { it.workouts += savedBackSquat(savedId, day, savedAt, 5, 100.0) }

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        phone: Phone = Phone(),
        width: Int? = PhoneScreen.LARGE_WIDTH,
        height: Int? = phoneHeight,
    ): RestartableApp {
        val app = RestartableApp(this, widthDp = width, heightDp = height)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    /**
     * An unfinished workout with Back Squat and [sets] sets, 5 × 100 in every set but the last, on a device that has shown no hint
     * (user A, as a new user's): it is built while every hint counts as shown, then the app is closed and opened on the same drafts
     * with an empty hint store, and "Continue workout" is chosen only by the caller.
     */
    private suspend fun ComposeUiTest.deviceWithUnfinishedWorkout(api: DraftApi, sets: Int): RestartableApp {
        val first = Device(phone = Phone())
        val app = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = phoneHeight)
        app.switchTo(first)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        startWorkoutWith(squat, sets)
        (1 until sets).forEach { fill(squat, it, "5", "100") }
        app.close()
        app.switchTo(Device(drafts = first.drafts, timers = first.timers, phone = Phone.withoutHints()))
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    private fun ComposeUiTest.continueUnfinished() {
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        assertOnWorkoutScreen()
    }

    // ---- US-6.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_1_1 a new workout with two exercises, on a phone, has no button with words and every button has a name`() =
        runComposeUiTest {
            // Given a new workout with two exercises, on a phone
            openApp(DraftApi())
            startWorkoutWith(squat, 2)
            addExercise(FakeExercises.BENCH_PRESS)

            // When it is on the screen
            // Then no button shows words, except the ones that show a value; every button has a name
            assertButtonsAreIconsWithNames("a new workout with two exercises, on a phone")
        }

    @Test
    fun `tst_010_tc_6_1_1 a saved workout with unsaved changes, on a phone, has no button with words and every button has a name`() =
        runComposeUiTest {
            // Given a saved workout with unsaved changes, on a phone
            openApp(apiWithSavedWorkout())
            openSavedWorkoutOf(day, savedAt)
            fill(squat, 1, "5", "105")

            // When it is on the screen
            // Then no button shows words, except the ones that show a value; every button has a name
            assertButtonsAreIconsWithNames("a saved workout with unsaved changes, on a phone")
        }

    @Test
    fun `tst_010_tc_6_1_1 a saved workout with unsaved changes, in a 1280 px window, has no button with words, every one has a name`() =
        runComposeUiTest {
            // Given the same, in a window 1280 px wide
            openApp(apiWithSavedWorkout(), width = WindowWidth.WIDER, height = WindowHeight.WIDE)
            selectDay(day)
            openWorkoutInDayPanelByAction(FakeExercises.BACK_SQUAT)
            fill(squat, 1, "5", "105")

            // When it is on the screen
            // Then no button shows words, except the ones that show a value; every button has a name
            assertButtonsAreIconsWithNames("a saved workout with unsaved changes, in a window 1280 px wide")
        }

    // ---- US-6.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_2_1 opening an unfinished workout with 3 sets shows at once the hint about drop sets at the link icon of set 2`() =
        runComposeUiTest {
            // Given a device on which no hint was shown, and an unfinished workout with Back Squat and 3 sets
            val app = deviceWithUnfinishedWorkout(DraftApi(), sets = 3)
            assertEquals(emptySet(), app.phone.hints.read(), "no hint was shown on this device")

            // When the user opens the workout
            continueUnfinished()

            // Then at once a hint at the link icon of set 2 says "Drop set. Links this set to the one above, when you go on with less
            // weight and no rest."
            assertHintAtIcon(HintTexts.DROP, DropTexts.dropOf(squat.name, 2))
            assertEquals(1, hintCount(), "only the hint about drop sets is shown")
        }

    @Test
    fun `tst_010_tc_6_2_2 the first hint of a new workout is the one about drop sets, when set 2 appears`() = runComposeUiTest {
        // Given a device on which no hint was shown, and a new workout without exercises
        val app = openApp(DraftApi(), phone = Phone.withoutHints())
        startNewWorkout()
        assertNoHint("in a workout without exercises")

        // When the user adds Back Squat and enters 5 × 100, so that set 2 appears
        addExercise(squat.name)
        if (!hasSet(squat, 1)) addSet(squat.name)
        assertNoHint("after Back Squat was added, before any set is entered")
        assertEquals(emptySet(), app.phone.hints.read(), "no hint was shown before")
        fill(squat, 1, "5", "100")
        // the user leaves the weight, which is when the app adds the next set
        leaveWeight(squat, 1)
        waitForField(squat.reps(2))

        // Then no hint was shown before; the first one is the one about drop sets, at the link icon of set 2
        assertHintAtIcon(HintTexts.DROP, DropTexts.dropOf(squat.name, 2))
        assertEquals(1, hintCount(), "only the hint about drop sets is shown")
        assertEquals(setOf(Hint.Drop), app.phone.hints.read(), "the first hint shown is the one about drop sets")
    }

    private suspend fun ComposeUiTest.shownAndClosedOnce(api: DraftApi): RestartableApp {
        val app = deviceWithUnfinishedWorkout(api, sets = 3)
        continueUnfinished()
        waitForHint(HintTexts.DROP)
        closeHintIfShown(HintTexts.DROP)
        assertNoHint("after it was closed")
        assertTrue(Hint.Drop in app.phone.hints.read(), "the hint about drop sets counts as shown")
        return app
    }

    @Test
    fun `tst_010_tc_6_2_3 the hint about drop sets is not shown again after the app is closed and opened`() = runComposeUiTest {
        // Given a device on which the hint about drop sets was shown and closed
        val api = DraftApi()
        val app = shownAndClosedOnce(api)

        // When the app is closed and opened, and the user opens a workout with 3 sets
        app.close()
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        continueUnfinished()
        waitForField(squat.reps(3))

        // Then the hint isn't shown again
        assertEquals(false, hintShown(HintTexts.DROP), "the hint about drop sets is not shown again")
        assertNoHint("after the app was opened again")
    }

    @Test
    fun `tst_010_tc_6_2_3 the hint about drop sets is not shown again after the user logs out and another one logs in`() =
        runComposeUiTest {
            // Given a device on which the hint about drop sets was shown and closed
            shownAndClosedOnce(DraftApi())

            // When the user logs out and another one logs in, and opens a workout with 3 sets
            pressBackIcon()
            // Logging out with an unfinished workout asks this question first (CP-005/US-1.AC-6)
            chooseLogOut()
            assertShownText(UnsavedTexts.LOG_OUT_HEADING)
            pressDialogButton(UnsavedTexts.LOG_OUT_AND_DISCARD)
            waitForText(AuthTexts.LOG_IN)
            logInAs(DraftUsers.SECOND_EMAIL, DraftUsers.PASSWORD)
            startWorkoutWith(squat, 3)

            // Then the hint isn't shown again
            assertEquals(false, hintShown(HintTexts.DROP), "the hint about drop sets is not shown again")
            assertNoHint("for the other user")
        }

    // ---- US-6.AC-3 -------------------------------------------------------------------------------------------------------------

    /** The Given of TC-6.3.1 and TC-6.3.2: a workout with 3 sets and the hint about drop sets on the screen, on a device with no hint shown. */
    private suspend fun ComposeUiTest.workoutWithTheDropHint(): RestartableApp {
        val app = deviceWithUnfinishedWorkout(DraftApi(), sets = 3)
        continueUnfinished()
        waitForHint(HintTexts.DROP)
        assertEquals(1, hintCount(), "the hint about drop sets is on the screen")
        return app
    }

    @Test
    fun `tst_010_tc_6_3_1 a tap on the middle of the hint closes it and presses nothing under it`() = runComposeUiTest {
        // Given a device on which no hint was shown, and a workout with 3 sets, with the hint about drop sets on the screen
        val app = workoutWithTheDropHint()
        val before = (1..3).map { valueOf(squat.reps(it)) to valueOf(squat.weight(it)) }

        // When the user taps the middle of the hint's text
        onAllNodes(hasText(HintTexts.DROP) and hasClickAction())[0].performClick()
        waitForIdle()

        // Then the hint is gone
        assertEquals(false, hintShown(HintTexts.DROP), "the hint about drop sets is gone")
        assertNoHint("after the tap")
        // no set is a drop
        (2..3).forEach { assertDropOff(squat.name, it) }
        // no field has the cursor
        assertNoCursor("after the tap on the hint")
        // and nothing else under it was pressed
        assertEquals(before, (1..3).map { valueOf(squat.reps(it)) to valueOf(squat.weight(it)) }, "the fields are as they were")
        assertOnWorkoutScreen()
        assertTrue(Hint.Drop in app.phone.hints.read(), "the hint counts as shown")
    }

    @Test
    fun `tst_010_tc_6_3_2 a tap on the reps field of set 1 beside the hint closes it and puts the cursor there, never two hints`() =
        runComposeUiTest {
            // Given the same: a workout with 3 sets and the hint about drop sets on the screen
            val app = workoutWithTheDropHint()
            val field = squat.reps(1)
            assertTrue(hasSet(squat, 1), "set 1 is on the screen")

            // When the user taps the reps field of set 1, beside the hint
            watchingThatNeverTwoHintsShow {
                onAllNodes(hasSetTextAction() and (hasText(field) or hasContentDescription(field)))[0].performClick()
                // As a phone does when a field gets the cursor: the keyboard opens, and with it the keyboard bar, whose moment is the
                // one of the next-field hint (ARCH-010 D-7). The frames that follow are watched with it.
                app.phone.showKeyboard()
            }

            // Then the hint is gone, and the cursor is in that field; at no time were two hints shown
            assertEquals(false, hintShown(HintTexts.DROP), "the hint about drop sets is gone")
            assertCursorIn(field, "after the tap")
        }

    // ---- US-6.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_4_1 holding a finger on the link icon of set 2 shows Drop set and does not make the set a drop`() = runComposeUiTest {
        // Given a workout with Back Squat and 2 sets, and the link icon shown
        openApp(DraftApi())
        startWorkoutWith(squat, 2)
        val icon = DropTexts.dropOf(squat.name, 2)
        assertTrue(hasButtonNamed(icon), "the link icon of set 2 is a button named \"$icon\"")
        val before = nameTextCount(HintTexts.DROP_NAME)

        // When the user holds a finger on it
        pressAndKeepHoldingIcon(icon)

        // Then its name, "Drop set", is shown
        assertTrue(nameTextCount(HintTexts.DROP_NAME) > before, "\"${HintTexts.DROP_NAME}\" is shown while the icon is held")
        letGoOfIcon(icon)

        // and its action doesn't happen
        assertDropOff(squat.name, 2)
    }

    @Test
    fun `tst_010_tc_6_4_1 holding a finger on Add exercise shows Add exercise and does not open the picker`() = runComposeUiTest {
        // Given a workout with Back Squat and 2 sets, and the icon "Add exercise" shown
        openApp(DraftApi())
        startWorkoutWith(squat, 2)
        val name = WorkoutTexts.ADD_EXERCISE
        assertTrue(hasButtonNamed(name), "the icon is a button named \"$name\"")
        val before = nameTextCount(name)

        // When the user holds a finger on it
        pressAndKeepHoldingIcon(name)

        // Then its name, "Add exercise", is shown
        assertTrue(nameTextCount(name) > before, "\"$name\" is shown while the icon is held")
        letGoOfIcon(name)

        // and its action doesn't happen: the exercise picker is not open, and the workout has the same exercise
        assertEquals(
            0,
            onAllNodes(
                hasSetTextAction() and (hasText(WorkoutTexts.SEARCH_EXERCISES) or hasContentDescription(WorkoutTexts.SEARCH_EXERCISES)),
            )
                .fetchSemanticsNodes().size,
            "the exercise picker is not open",
        )
        assertOnWorkoutScreen()
        assertTrue(hasSet(squat, 2), "the workout still has Back Squat and its 2 sets")
    }

    @Test
    fun `tst_010_tc_6_4_1 resting the mouse on Save workout in a window 1280 px wide shows Save workout and does not save`() =
        runComposeUiTest {
            // Given a workout with Back Squat and 2 sets, and the icon "Save workout" shown, in a window 1280 px wide
            val api = DraftApi()
            openApp(api, width = WindowWidth.WIDER, height = WindowHeight.WIDE)
            startWorkoutWithAnyLayout(squat)
            if (!hasSet(squat, 2)) addSet(squat.name)
            fill(squat, 1, "5", "100")
            val name = WorkoutTexts.SAVE_WORKOUT
            assertTrue(hasButtonNamed(name), "the icon is a button named \"$name\"")
            val before = nameTextCount(name)

            // When the user rests the mouse on it
            moveMouseOver(name)

            // Then its name, "Save workout", is shown
            assertTrue(nameTextCount(name) > before, "\"$name\" is shown while the mouse rests on the icon")
            moveMouseAwayFrom(name)

            // and its action doesn't happen: nothing was sent, and the workout is still being entered
            assertEquals(0, api.saveCalls, "no workout was sent")
            assertOnWorkoutScreen()
        }
}

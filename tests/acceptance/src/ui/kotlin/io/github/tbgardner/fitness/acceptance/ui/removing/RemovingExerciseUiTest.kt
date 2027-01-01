@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.removing

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RemovingTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SavedLifts
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.SwipeDistance
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutControlTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExerciseByAction
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseClosed
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseOpen
import io.github.tbgardner.fitness.acceptance.ui.support.assertExercisesInOrder
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetsAre
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.chooseUndo
import io.github.tbgardner.fitness.acceptance.ui.support.exerciseRemovedLine
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.keyboardBarBox
import io.github.tbgardner.fitness.acceptance.ui.support.moveFingerOnSet
import io.github.tbgardner.fitness.acceptance.ui.support.overlaps
import io.github.tbgardner.fitness.acceptance.ui.support.passSeconds
import io.github.tbgardner.fitness.acceptance.ui.support.pressBackIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressRemoveExercise
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.requireKeyboardBar
import io.github.tbgardner.fitness.acceptance.ui.support.showKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.tapClosedExercise
import io.github.tbgardner.fitness.acceptance.ui.support.tapField
import io.github.tbgardner.fitness.acceptance.ui.support.undoLineBox
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Removing an exercise, and the line with "Undo" (CP-010/US-4.AC-3 and AC-5; TST-010 TC-4.3.1, TC-4.3.2, TC-4.5.1, TC-4.5.2, TC-4.5.3,
 * TC-4.5.4 and TC-4.5.5, level ui), on the shared screens on a phone of 440 × 740 dp with the API faked, a set clock (2026-12-28 18:00,
 * UTC+2), in-memory stores that outlive the app's composition and every hint shown. The words are those of ARCH-010 §3.2; time passes on
 * the test's clock (ARCH-010 D-5: the line goes after 10 seconds of the app's clock, and stays longer while a screen reader runs, which
 * the phone reports as a longer time for messages). Until the implementing tasks of PLAN-010 are merged these tests fail because the
 * behaviour is missing.
 *
 * TC-4.5.3 removes "set 1 and then set 3" by the numbers the user sees when they swipe: the workout has four sets, and set 3 is the
 * third one that is left after set 1 is gone.
 */
class RemovingExerciseUiTest {
    private val squat = Lift.BACK_SQUAT
    private val lat = SavedLifts.latPulldown
    private val fly = SavedLifts.dumbbellFly
    private val account = RestNow.ACCOUNT

    private fun api() = DraftApi().also {
        it.rest.seed(account, timerOn = false)
        it.extraExercises += listOf(RestExercises.dumbbellFly, RestExercises.latPulldown)
    }

    /** Opens the app on a phone of 440 × 740 dp, logged in as the fixed account. */
    private suspend fun ComposeUiTest.openPhoneApp(api: DraftApi, clock: SetClock = SetClock(RestNow.AT), phone: Phone = Phone()): Phone {
        val app = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = PHONE_HEIGHT)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return phone
    }

    /** A new workout with Back Squat, Lat Pulldown with 10 × 60 and 10 × 65, and Dumbbell Fly, in which Lat Pulldown is open. */
    private fun ComposeUiTest.squatLatAndFly() {
        startWorkoutWith(squat, 1)
        fill(squat, 1, "5", "100")
        addExerciseByAction(lat.name)
        if (!hasSet(lat, 1)) addSet(lat.name)
        if (!hasSet(lat, 2)) addSet(lat.name)
        fill(lat, 1, "10", "60")
        fill(lat, 2, "10", "65")
        addExerciseByAction(fly.name)
        if (!hasSet(fly, 1)) addSet(fly.name)
        fill(fly, 1, "12", "20")
        tapClosedExercise(lat.name)
        assertExerciseOpen(lat.name)
    }

    /** A new workout with Back Squat and the sets 5 × 100, 5 × 105, 5 × 110 and 5 × 115. */
    private fun ComposeUiTest.fourSets() {
        startWorkoutWith(squat, 4)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
        fill(squat, 4, "5", "115")
    }

    private fun ComposeUiTest.removeSetByLongSwipe(set: Int) = moveFingerOnSet(squat.name, set, left = SwipeDistance.LONG)

    // ---- US-4.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_3_1 removing Lat Pulldown leaves a line with Undo, and Undo puts it back between the other two, open`() =
        runComposeUiTest {
            // Given a workout with Back Squat, Lat Pulldown with 10 × 60 and 10 × 65, and Dumbbell Fly
            openPhoneApp(api())
            squatLatAndFly()

            // When the user opens the menu next to Lat Pulldown and chooses "Remove exercise"
            pressRemoveExercise(lat.name)

            // Then Lat Pulldown is gone and a line says so with "Undo"
            assertExerciseGone(lat.name)
            assertShownText(exerciseRemovedLine(lat.name))
            assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown")

            // When they choose "Undo"
            chooseUndo()

            // Then Lat Pulldown stands between the other two, with both sets, open as before
            assertExerciseOpen(lat.name)
            assertExercisesInOrder(squat, lat, fly)
            assertSetsAre(lat, listOf("10" to "60", "10" to "65"), "after Undo")
            assertExerciseClosed(squat.name)
            assertExerciseClosed(fly.name)
        }

    @Test
    fun `tst_010_tc_4_3_2 after adding Lat Pulldown again from the picker Undo is no longer offered`() = runComposeUiTest {
        // Given Lat Pulldown was removed, and the user adds Lat Pulldown again from the picker
        openPhoneApp(api())
        squatLatAndFly()
        pressRemoveExercise(lat.name)
        assertExerciseGone(lat.name)
        addExerciseByAction(lat.name)

        // When they look for "Undo"
        // Then it is no longer offered
        assertExerciseOpen(lat.name)
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is not offered")
    }

    // ---- US-4.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_5_1 the line with Undo covers neither the field being entered nor the keyboard bar`() = runComposeUiTest {
        // Given a set was just removed (5 × 110), and the keyboard is open
        val phone = openPhoneApp(api())
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
        tapField(squat.reps(1))
        showKeyboard(phone)
        removeSetByLongSwipe(3)
        val line = RemovingTexts.removed("5", "110")
        assertShownText(line)

        // When the user goes on entering a set
        tapField(squat.reps(2))
        fill(squat, 2, "6", "107")

        // Then they can, and neither the field being entered nor the keyboard bar is covered by the line
        assertEquals("6", repsOf(squat, 2), "reps of set 2, as entered")
        assertEquals("107", weightOf(squat, 2), "weight of set 2, as entered")
        val undoLine = assertNotNull(undoLineBox(line), "the line \"$line\" with \"${WorkoutControlTexts.UNDO}\" is still shown")
        val keyboardBar = requireKeyboardBar()
        assertTrue(!undoLine.overlaps(keyboardBar), "the line at $undoLine does not cover the keyboard bar at $keyboardBar")
        listOf(squat.reps(2), squat.weight(2)).forEach { label ->
            val field = assertNotNull(fieldBox(label), "the field \"$label\" is on the screen")
            assertTrue(!undoLine.overlaps(field), "the line at $undoLine does not cover the field \"$label\" at $field")
        }
        assertNotNull(keyboardBarBox(), "the keyboard bar is still shown")
    }

    @Test
    fun `tst_010_tc_4_5_2 the line with Undo is still shown 9 seconds after the removal and gone after 11`() = runComposeUiTest {
        // Given a set was removed at 18:00:00
        val clock = SetClock(RestNow.AT)
        openPhoneApp(api(), clock)
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
        removeSetByLongSwipe(2)
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown at 18:00:00")

        // When the user does nothing
        passSeconds(clock, 9)

        // Then the line with "Undo" is still shown at 18:00:09 ...
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown at 18:00:09")
        assertShownText(RemovingTexts.removed("5", "105"))

        // ... and gone at 18:00:11
        passSeconds(clock, 2)
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is gone at 18:00:11")
    }

    @Test
    fun `tst_010_tc_4_5_3 Undo after two removals puts back only the set removed second, and is then gone`() = runComposeUiTest {
        // Given four sets, of which set 1 was removed and then set 3, within 5 seconds
        val clock = SetClock(RestNow.AT)
        openPhoneApp(api(), clock)
        fourSets()
        removeSetByLongSwipe(1)
        assertSetsAre(squat, listOf("5" to "105", "5" to "110", "5" to "115"), "after set 1 was removed")
        passSeconds(clock, 2)
        removeSetByLongSwipe(3)
        assertSetsAre(squat, listOf("5" to "105", "5" to "110"), "after set 3 was removed")

        // When the user chooses "Undo"
        chooseUndo()

        // Then only the set removed second (5 × 115) comes back, and "Undo" is gone
        assertSetsAre(squat, listOf("5" to "105", "5" to "110", "5" to "115"), "after Undo")
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is gone")
    }

    @Test
    fun `tst_010_tc_4_5_4 going back to Calendar and continuing the workout leaves the set removed and no Undo`() = runComposeUiTest {
        // Given a set was removed and "Undo" is offered
        openPhoneApp(api())
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
        removeSetByLongSwipe(2)
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown")

        // When the user goes back to Calendar and continues the workout
        pressBackIcon()
        waitForStartButton(UnfinishedTexts.CONTINUE_WORKOUT)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        waitForField(squat.reps(1))

        // Then the set is still removed and no "Undo" is shown
        assertSetsAre(squat, listOf("5" to "100", "5" to "110"), "after the workout was continued")
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is not shown")
    }

    @Test
    fun `tst_010_tc_4_5_5 with a screen reader on, Undo is still offered 30 seconds after the removal`() = runComposeUiTest {
        // Given a user with a screen reader on, who removed a set
        val clock = SetClock(RestNow.AT)
        openPhoneApp(api(), clock, Phone(screenReaderOn = true))
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
        removeSetByLongSwipe(2)
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown at first")

        // When 30 seconds pass
        passSeconds(clock, 30)

        // Then "Undo" is still offered
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is still offered after 30 seconds")
    }

    private companion object {
        /** A phone's screen inside the test's root (768 dp high): every row can be reached by a finger. */
        const val PHONE_HEIGHT = 740
    }
}

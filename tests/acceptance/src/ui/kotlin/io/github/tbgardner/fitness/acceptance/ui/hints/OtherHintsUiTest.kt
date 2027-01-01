@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.hints

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.HintTexts
import io.github.tbgardner.fitness.acceptance.ui.support.KeyboardBarIcons
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.RoomForSets
import io.github.tbgardner.fitness.acceptance.ui.support.ScrollPosition
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addExerciseByAction
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertCursorIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertFieldInSight
import io.github.tbgardner.fitness.acceptance.ui.support.assertHintAt
import io.github.tbgardner.fitness.acceptance.ui.support.assertHintKept
import io.github.tbgardner.fitness.acceptance.ui.support.assertHintNotShown
import io.github.tbgardner.fitness.acceptance.ui.support.backSquatOf
import io.github.tbgardner.fitness.acceptance.ui.support.chooseBarIcon
import io.github.tbgardner.fitness.acceptance.ui.support.closeHintIfShown
import io.github.tbgardner.fitness.acceptance.ui.support.closeHintsOfTheKeyboardBar
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.focusFieldByAction
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.hideKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.hintBox
import io.github.tbgardner.fitness.acceptance.ui.support.hintsShown
import io.github.tbgardner.fitness.acceptance.ui.support.iconBox
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseIfClosed
import io.github.tbgardner.fitness.acceptance.ui.support.openKeyboardIn
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.overlaps
import io.github.tbgardner.fitness.acceptance.ui.support.phoneWhereOnlyTheDropHintWasShown
import io.github.tbgardner.fitness.acceptance.ui.support.plusBox
import io.github.tbgardner.fitness.acceptance.ui.support.putCursorIn
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutWithSetTimes
import io.github.tbgardner.fitness.acceptance.ui.support.scrollSetsTo
import io.github.tbgardner.fitness.acceptance.ui.support.setCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.setOf
import io.github.tbgardner.fitness.acceptance.ui.support.setRowBox
import io.github.tbgardner.fitness.acceptance.ui.support.setsVisibleInWindow
import io.github.tbgardner.fitness.acceptance.ui.support.showKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.swipeSet
import io.github.tbgardner.fitness.acceptance.ui.support.tapField
import io.github.tbgardner.fitness.acceptance.ui.support.typeWhereTheCursorIs
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForHint
import io.github.tbgardner.fitness.shared.hint.Hint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The hints after the one about drop sets (CP-010/US-6.AC-3, AC-6 and AC-7; TST-010 TC-6.3.3, TC-6.6.1, TC-6.6.2, TC-6.7.1, TC-6.7.2
 * and TC-6.7.3, level ui): the shared screens, a faked API, a set clock, a phone of 440 × 740 dp whose keyboard the test opens, or a
 * window of 1280 × 800 dp, and a hint store that outlives the app's composition. The hints are found by the words of ARCH-010 §3.2,
 * as buttons over their whole area; where one stands is read from the place of its node. Until the implementing tasks of PLAN-010 are
 * merged these tests fail because the behaviour is missing.
 */
class OtherHintsUiTest {
    private val squat = Lift.BACK_SQUAT
    private val pullUp = Lift.PULL_UP
    private val account = RestNow.ACCOUNT
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    private fun api(workouts: List<io.github.tbgardner.fitness.shared.api.WorkoutDto> = emptyList()) =
        DraftApi(workouts = workouts.toMutableList()).also { it.rest.seed(account, timerOn = false) }

    private suspend fun ComposeUiTest.openApp(api: DraftApi, phone: Phone, width: Int, height: Int): Phone {
        val app = RestartableApp(this, widthDp = width, heightDp = height)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = SetClock(RestNow.AT))
        return phone
    }

    /** A saved workout of 2026-12-28, 18:00 with Back Squat and 3 filled sets, opened at Back Squat (no empty set comes by itself). */
    private fun savedSquatOf3() =
        savedWorkoutWithSetTimes("00000000-0000-4000-8000-0000000000d1", backSquatOf(setOf(100.0), setOf(100.0), setOf(100.0)))

    private fun ComposeUiTest.openSavedSquat() {
        openDay(day)
        openWorkoutAt(workoutTime)
        openExerciseIfClosed(squat.name)
        waitForField(squat.reps(1))
    }

    // ---- US-6.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_3_3 a hint shown while the last visible set is entered doesn't cover its field, and what is typed arrives`() =
        runComposeUiTest {
            // Given a hint shown while the user enters the last visible set: a new user on a short phone, 8 sets of Back Squat
            val phone = openApp(api(), Phone.withoutHints(), PhoneScreen.SMALL_WIDTH, RoomForSets.SHORT_PHONE_HEIGHT)
            startWorkoutWith(squat, 8)
            scrollSetsTo(squat, ScrollPosition.Top)
            waitForHint(HintTexts.DROP)
            val last = setsVisibleInWindow(squat, 8).max()
            val field = squat.reps(last)
            assertTrue(last < 8, "the last visible set is not the last set, so the list scrolls (it is set $last)")
            assertTrue(!hintBox(HintTexts.DROP)!!.overlaps(fieldBox(field)!!), "the hint doesn't cover the reps of set $last")

            // When they look at the field: they put the cursor in it, and the keyboard opens
            tapField(field)
            showKeyboard(phone)

            // Then the field isn't covered by a hint, and is in sight
            assertCursorIn(field, "after the tap")
            assertTrue(hintsShown().isNotEmpty(), "a hint is shown while the user enters set $last")
            hintsShown().forEach {
                assertTrue(
                    !hintBox(it)!!.overlaps(fieldBox(field)!!),
                    "the hint \"$it\" at ${hintBox(it)} doesn't cover the field at ${fieldBox(field)}",
                )
            }
            assertFieldInSight(field, "with the hint shown")

            // and what they type arrives in it
            typeWhereTheCursorIs("8")
            assertEquals("8", repsOf(squat, last), "reps of set $last")
        }

    // ---- US-6.AC-6 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_6_1 a hint at the first filled set says to swipe, goes with the first swipe and never comes again`() =
        runComposeUiTest {
            // Given a phone on which only the hint about drop sets was shown
            val phone = openApp(api(), phoneWhereOnlyTheDropHintWasShown(), PhoneScreen.LARGE_WIDTH, PHONE_HEIGHT)
            startWorkoutWith(squat, 1)
            assertHintNotShown(HintTexts.SWIPE, "before a set is filled in")

            // When the user fills in the first set of a workout, and closes the hints of the keyboard bar when they come
            openKeyboardIn(phone, squat.reps(1))
            closeHintsOfTheKeyboardBar()
            typeWhereTheCursorIs("5")
            chooseBarIcon(KeyboardBarIcons.NEXT_FIELD)
            closeHintsOfTheKeyboardBar()
            typeWhereTheCursorIs("100")
            closeHintsOfTheKeyboardBar()

            // Then a hint at that set says "Swipe to remove. Pull a set to the left and it’s gone."
            waitForHint(HintTexts.SWIPE)
            assertEquals("Swipe to remove. Pull a set to the left and it’s gone.", HintTexts.SWIPE)
            val row = setRowBox(squat, 1)!!
            assertHintAt(HintTexts.SWIPE, row, "set 1")

            // it goes with the first swipe
            swipeSet(squat.name, 1)
            assertHintNotShown(HintTexts.SWIPE, "after the first swipe")
            assertHintKept(phone, Hint.Swipe)

            // and never comes again: not with the next set that is filled in
            closeHintsOfTheKeyboardBar()
            fill(squat, 2, "5", "100")
            closeHintsOfTheKeyboardBar()
            assertHintNotShown(HintTexts.SWIPE, "after another set was filled in")
        }

    @Test
    fun `tst_010_tc_6_6_2 in a window 1280 px wide no hint about swiping is shown when the first set is filled in`() = runComposeUiTest {
        // Given a browser window 1280 px wide, and a device on which only the hint about drop sets was shown
        val phone = openApp(api(), phoneWhereOnlyTheDropHintWasShown(), WindowWidth.WIDER, WindowHeight.WIDE)

        // When the user fills in the first set
        startWorkoutWithAnyLayout(squat)
        focusFieldByAction(squat.reps(1))
        fill(squat, 1, "5", "100")
        waitForIdle()

        // Then no hint about swiping is shown
        assertHintNotShown(HintTexts.SWIPE, "in the wide layout")
        assertHintKept(phone, Hint.Swipe, kept = false)
    }

    // ---- US-6.AC-7 -------------------------------------------------------------------------------------------------------------

    /**
     * The steps of TC-6.7.1: a phone on which only the hint about drop sets was shown, and Back Squat with 3 sets. The user taps the
     * reps of set 1, closes the hint that comes, and goes on to set 3. Returns the phone.
     */
    private suspend fun ComposeUiTest.enterSet1AndSet3(): Phone {
        val phone = openApp(api(listOf(savedSquatOf3())), phoneWhereOnlyTheDropHintWasShown(), PhoneScreen.LARGE_WIDTH, PHONE_HEIGHT)
        openSavedSquat()
        assertEquals(3, setCountOf(squat.name), "the sets of Back Squat")

        openKeyboardIn(phone, squat.reps(1))
        waitForHint(HintTexts.NEXT_FIELD)
        assertHintAt(HintTexts.NEXT_FIELD, iconBox(KeyboardBarIcons.NEXT_FIELD), "the next icon")
        assertHintNotShown(HintTexts.ADD_SET, "at set 1 of 3")
        closeHintIfShown(HintTexts.NEXT_FIELD)

        putCursorIn(squat.reps(3))
        waitForHint(HintTexts.ADD_SET)
        assertHintAt(HintTexts.ADD_SET, iconBox(KeyboardBarIcons.ADD_SET), "the add icon")
        return phone
    }

    @Test
    fun `tst_010_tc_6_7_1 at set 1 a hint at the next icon says where it goes, at set 3 one at the add icon says what it adds`() =
        runComposeUiTest {
            // Given a phone on which only the hint about drop sets was shown, and Back Squat with 3 sets
            // When the user taps the reps of set 1, closes the hint that comes, and goes on to set 3
            // Then at set 1 a hint at the next icon says "Next field. …"; at set 3 one at the add icon says "Add set. …"
            enterSet1AndSet3()
            assertEquals("Next field. From reps to weight, then on to the next set or exercise.", HintTexts.NEXT_FIELD)
            assertEquals("Add set. Adds one more set to this exercise.", HintTexts.ADD_SET)
        }

    @Test
    fun `tst_010_tc_6_7_2 the hints about the next field and adding a set don't come again at another exercise`() = runComposeUiTest {
        // Given the phone after TC-6.7.1
        val phone = enterSet1AndSet3()
        closeHintIfShown(HintTexts.ADD_SET)
        hideKeyboard(phone)

        // When the user enters the sets of another exercise
        addExerciseByAction(pullUp.name)
        if (!hasSet(pullUp, 1)) addSet(pullUp.name)
        while (setCountOf(pullUp.name) < 3) addSet(pullUp.name)
        openKeyboardIn(phone, pullUp.reps(1))
        closeHintIfShown(HintTexts.CLOSE_KEYBOARD)
        assertHintNotShown(HintTexts.NEXT_FIELD, "at set 1 of ${pullUp.name}")
        assertHintNotShown(HintTexts.ADD_SET, "at set 1 of ${pullUp.name}")
        typeWhereTheCursorIs("8")
        chooseBarIcon(KeyboardBarIcons.NEXT_FIELD)
        assertHintNotShown(HintTexts.NEXT_FIELD, "at the weight of set 1 of ${pullUp.name}")
        putCursorIn(pullUp.reps(3))
        closeHintIfShown(HintTexts.CLOSE_KEYBOARD)

        // Then neither hint is shown again
        assertHintNotShown(HintTexts.NEXT_FIELD, "at set 3 of ${pullUp.name}")
        assertHintNotShown(HintTexts.ADD_SET, "at set 3 of ${pullUp.name}")
    }

    @Test
    fun `tst_010_tc_6_7_3 in a window 1280 px wide the hint about adding a set points at the plus below the sets`() = runComposeUiTest {
        // Given a window 1280 px wide, on a device on which only the hint about drop sets was shown
        val phone = openApp(api(), phoneWhereOnlyTheDropHintWasShown(), WindowWidth.WIDER, WindowHeight.WIDE)
        startWorkoutWithAnyLayout(squat)
        while (setCountOf(squat.name) < 3) addSet(squat.name)

        // When the user enters the last set of an exercise
        focusFieldByAction(squat.reps(3))

        // Then the hint about adding a set points at the plus below the sets
        waitForHint(HintTexts.ADD_SET)
        assertHintAt(HintTexts.ADD_SET, plusBox(squat.name), "the plus below the sets")
        // and none about the next field was shown
        assertHintNotShown(HintTexts.NEXT_FIELD, "in a window without a keyboard")
        assertHintKept(phone, Hint.NextField, kept = false)
    }

    private companion object {
        /** A phone's screen inside the test's root (768 dp high): every row can be reached by a finger. */
        const val PHONE_HEIGHT = 740
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The workout screen on an Android phone with the phone's real keyboard, swipe and back button (TST-010 level: e2e, the blackbox
 * suite): TC-1.3.3 (CP-010/US-1.AC-3), TC-2.2.1 (US-2.AC-2), TC-4.1.3 (US-4.AC-1) and TC-5.1.3 (US-5.AC-1). Each test uses its own
 * fixed account with no data and signs up no one (FLC-046). Hints appear as for a new user; every step of [BlackboxApp] closes
 * them first.
 */
class WorkoutPhoneBlackboxE2eTest {
    @get:Rule
    val state = PhoneState()
    private val exercise = "Back Squat"

    private fun reps(n: Int) = WorkoutScreenText.reps(exercise, n)

    private fun weight(n: Int) = "$exercise set $n weight (kg)"

    /**
     * Waits until the cursor is in the field [label], without a tap on it, and types there with the phone's own keyboard input, as the
     * user does with the next icon. Without the wait the keys can come before the cursor and go to the field it leaves (FLC-234).
     */
    private fun typeAtCursor(app: BlackboxApp, label: String, value: String) {
        app.seeCursorIn(label)
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("input text $value")
        device.waitForIdle()
    }

    /** Logs in and opens a new workout with Back Squat; no set is added. */
    private fun newWorkoutWithSquat(account: TestAccount): BlackboxApp {
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.assertLoggedIn()
        app.startNewWorkout()
        app.press("Add exercise")
        app.type("Search exercises", exercise)
        app.chooseResult(exercise)
        return app
    }

    /** Fills set [n] by the fields' own labels and leaves the keyboard open on its weight. */
    private fun fillSet(app: BlackboxApp, n: Int, repsValue: String, weightValue: String) {
        app.pressInForm("Add set to $exercise")
        app.type(reps(n), repsValue)
        app.type(weight(n), weightValue)
    }

    /** The saved workout of [day] (taken before the workout was started) is opened from Calendar after logging in again, and has exactly these sets, in this order. */
    private fun seeSavedSets(app: BlackboxApp, account: TestAccount, day: LocalDate, sets: List<Pair<String, String>>) {
        app.signOut()
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.assertLoggedIn()
        app.pressLabelContaining("Calendar day $day")
        app.pressLabelContaining("Workout ")
        app.see(reps(sets.size))
        sets.forEachIndexed { index, (repsValue, weightValue) ->
            val n = index + 1
            assertEquals(repsValue, app.fieldText(reps(n)), "set $n reps")
            assertEquals(weightValue, app.fieldText(weight(n)).removeSuffix(".0"), "set $n weight")
        }
    }

    @Test
    fun tst_010_tc_1_3_3_theWeightOfTheLastOf8SetsAndTheKeyboardBarAreAboveThePhonesKeyboard() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "WorkoutPhoneBlackboxE2eTest.tc_1_3_3").use { account ->
            // Given a workout of 8 sets, scrolled to its end
            val app = newWorkoutWithSquat(account)
            (1..8).forEach { fillSet(app, it, "5", (100 + it).toString()) }
            app.closeKeyboard()
            app.scrollToEnd()
            app.see(weight(8))
            app.screenshot("TC-1.3.3", "android-scrolled-to-the-end")

            // When the user taps the weight of the last set
            app.openKeyboardOn(weight(8))

            // Then the field and the keyboard bar are visible above the phone's keyboard
            app.seeFieldAboveKeyboard(weight(8))
            app.seeAboveKeyboard("Add set")
            app.seeAboveKeyboard("Close keyboard")
            app.screenshot("TC-1.3.3", "android-last-weight-above-keyboard")
        }
    }

    @Test
    fun tst_010_tc_2_2_1_theBackButtonFirstClosesTheKeyboardAndThenShowsCalendarWithContinueWorkout() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "WorkoutPhoneBlackboxE2eTest.tc_2_2_1").use { account ->
            // Given a workout with the set 5 × 100 and the keyboard open
            val app = newWorkoutWithSquat(account)
            fillSet(app, 1, "5", "100")
            app.openKeyboardOn(weight(1))
            assertTrue(app.keyboardIsShown(), "the keyboard is open")

            // When the user uses the phone's back button twice
            app.pressPhoneBack()
            // Then the first time only the keyboard closes
            state.control.waitFor("the keyboard is closed by the first back") { !app.keyboardIsShown() }
            app.see(reps(1))
            app.screenshot("TC-2.2.1", "android-keyboard-closed")
            assertFalse(app.isShown("Continue workout"), "Calendar is not shown yet")

            app.pressPhoneBack()
            // the second time Calendar is shown with "Continue workout", and the app stays open
            app.see("Continue workout")
            assertNotNull(app.pid(), "the app stays open")
            app.screenshot("TC-2.2.1", "android-calendar-continue-workout")
        }
    }

    @Test
    fun tst_010_tc_4_1_3_aSetSwipedFarToTheLeftAndTakenBackWithUndoIsInTheSavedWorkout() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "WorkoutPhoneBlackboxE2eTest.tc_4_1_3").use { account ->
            // Given Back Squat with the sets 5 × 100 and 5 × 105
            val day = LocalDate.now()
            val app = newWorkoutWithSquat(account)
            fillSet(app, 1, "5", "100")
            fillSet(app, 2, "5", "105")
            app.closeKeyboard()
            app.closeHint()

            // When the user swipes the second set far to the left, chooses "Undo" and saves
            app.swipeSetLeft(exercise, 2, far = true)
            app.screenshot("TC-4.1.3", "android-set-swiped-away")
            app.press("Undo")
            app.see(reps(2))
            app.saveWorkout()

            // Then the saved workout has both sets
            seeSavedSets(app, account, day, listOf("5" to "100", "5" to "105"))
            app.screenshot("TC-4.1.3", "android-saved-workout")
        }
    }

    @Test
    fun tst_010_tc_5_1_3_threeSetsEnteredWithOnlyTheKeyboardAndTheNextIconAreInTheSavedWorkout() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "WorkoutPhoneBlackboxE2eTest.tc_5_1_3").use { account ->
            // Given a new workout with Back Squat
            val day = LocalDate.now()
            val app = newWorkoutWithSquat(account)
            val sets = listOf("5" to "100", "5" to "105", "5" to "110")

            // When the user enters three sets using only the keyboard and the next icon, and saves
            if (!app.hasField(reps(1))) app.pressInForm("Add set to $exercise")
            app.openKeyboardOn(reps(1))
            sets.forEachIndexed { index, (repsValue, weightValue) ->
                typeAtCursor(app, reps(index + 1), repsValue)
                app.press("Next field")
                typeAtCursor(app, weight(index + 1), weightValue)
                app.press("Next field")
                // The next icon moves on to the reps of the next set, which appears by itself (CP-005/US-2.AC-1)
                if (index < sets.lastIndex) app.see(reps(index + 2))
            }
            app.screenshot("TC-5.1.3", "android-three-sets-entered")
            app.saveWorkout()

            // Then the saved workout has the three sets
            seeSavedSets(app, account, day, sets)
            app.screenshot("TC-5.1.3", "android-saved-workout")
        }
    }
}

@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.keyboardbar

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.KeyboardBarIcons
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.SavedLifts
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExerciseByAction
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertCursorIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertCursorStillInAField
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseClosed
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseOpen
import io.github.tbgardner.fitness.acceptance.ui.support.assertFieldInSight
import io.github.tbgardner.fitness.acceptance.ui.support.assertKeyboardBarGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShownAs
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoCursor
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestStandsUnder
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.backSquatOf
import io.github.tbgardner.fitness.acceptance.ui.support.barIconEnabled
import io.github.tbgardner.fitness.acceptance.ui.support.chooseBarIcon
import io.github.tbgardner.fitness.acceptance.ui.support.closedCardWords
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasBarIcon
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.latPulldownOf
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseIfClosed
import io.github.tbgardner.fitness.acceptance.ui.support.openKeyboardIn
import io.github.tbgardner.fitness.acceptance.ui.support.openKeyboardWhereTheCursorIs
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.phoneFollowsTheCursor
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutWithSetTimes
import io.github.tbgardner.fitness.acceptance.ui.support.setCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.setOf
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.typeWhereTheCursorIs
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * The next set while typing (CP-010/US-5.AC-1 to AC-4; TST-010 TC-5.1.1, TC-5.1.2, TC-5.2.1, TC-5.2.2, TC-5.3.1, TC-5.3.2, TC-5.4.1,
 * TC-5.4.2, TC-5.4.3, TC-5.4.4, TC-5.4.5 and TC-5.4.6, level ui), on the shared screens with a faked API, a set clock (2026-12-28
 * 18:00, UTC+2), a phone of 440 × 740 dp whose keyboard the test opens, and every hint shown. The icons of the keyboard bar are found by
 * the names of ARCH-010 §3.2: "Add set", "Next field" and "Close keyboard". "The keyboard was open all the time" is asserted as the
 * cursor never leaving the fields of the sets, after every step and in the frames after an icon was pressed. A case whose Given needs
 * exactly 3 or 50 sets (no empty set that the app adds by itself when a last set is filled) opens a saved workout of 2026-12-28, 18:00.
 * Until the implementing tasks of PLAN-010 are merged these tests fail because the behaviour is missing. A case with examples is one
 * test per example row, each with the case ID in its name.
 */
class KeyboardBarUiTest {
    private val squat = Lift.BACK_SQUAT
    private val pullUp = Lift.PULL_UP
    private val fly = SavedLifts.dumbbellFly
    private val lat = SavedLifts.latPulldown
    private val account = RestNow.ACCOUNT
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    /** The API of a user whose rest timer is [timerOn]; it knows Dumbbell Fly and Lat Pulldown, and holds [workouts]. */
    private fun api(timerOn: Boolean = false, workouts: List<WorkoutDto> = emptyList()) =
        DraftApi(workouts = workouts.toMutableList()).also {
            it.rest.seed(account, timerOn = timerOn)
            it.extraExercises += listOf(RestExercises.dumbbellFly, RestExercises.latPulldown)
        }

    /** Opens the app on a phone of 440 × 740 dp, logged in as the fixed account. */
    private suspend fun ComposeUiTest.openPhoneApp(api: DraftApi, clock: SetClock = SetClock(RestNow.AT)): RestartableApp {
        val app = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = PHONE_HEIGHT)
        app.switchTo(Device(phone = Phone()))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** The user opens the saved workout of 2026-12-28 at 18:00 from the calendar's day view, at Back Squat. */
    private fun ComposeUiTest.openSavedWorkout() {
        openDay(day)
        openWorkoutAt(workoutTime)
        openExerciseIfClosed(squat.name)
        waitForField(squat.reps(1))
    }

    /** Back Squat as a saved exercise with [count] sets of 5 × 100. */
    private fun squatOf(count: Int) = backSquatOf(*Array(count) { setOf(100.0) })

    // ---- US-5.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_5_1_1 next goes from the reps to the weight and on to the reps of set 2, with the keyboard open all the time`() =
        runComposeUiTest {
            // Given Back Squat in a new workout on a phone, with a previous performance of 6 sets, and 5 typed into the reps of set 1
            val earlier = savedWorkout(
                "00000000-0000-4000-8000-0000000000c1",
                "2026-12-24T08:00:00+02:00",
                SQUAT,
                sets = List(6) { SetDto(reps = 5, weightKg = 100.0) },
            )
            val api = api().also {
                it.workouts += earlier
                it.derivePrevious = true
            }
            val phone = openPhoneApp(api).phone
            startWorkoutWith(squat, 1)
            openKeyboardIn(phone, squat.reps(1))
            typeWhereTheCursorIs("5")

            // When the user chooses the next icon, types 100, and chooses it again
            chooseBarIcon(KeyboardBarIcons.NEXT_FIELD)
            assertCursorIn(squat.weight(1), "after the next icon, from the reps of set 1")
            typeWhereTheCursorIs("100")
            assertCursorStillInAField("after 100 was typed")
            chooseBarIcon(KeyboardBarIcons.NEXT_FIELD)

            // Then the cursor went to the weight of set 1 and then to the reps of set 2, which has appeared (the weight was seen above)
            assertEquals("5", repsOf(squat, 1), "reps of set 1")
            assertEquals("100", weightOf(squat, 1), "weight of set 1")
            assertTrue(hasSet(squat, 2), "set 2 has appeared")
            assertCursorIn(squat.reps(2), "after the second next icon")
            // and that field is visible
            assertFieldInSight(squat.reps(2), "after the second next icon")
            // and the keyboard was open all the time: the cursor never left the fields
            assertCursorStillInAField("at the end")
        }

    @Test
    fun `tst_010_tc_5_1_2 next from the weight starts the rest, as when the field is left with a tap`() = runComposeUiTest {
        // Given a current workout with the rest timer on, and 5 × 100 typed into set 1
        val phone = openPhoneApp(api(timerOn = true)).phone
        startWorkoutWith(squat, 1)
        fill(squat, 1, "5", "100")
        openKeyboardWhereTheCursorIs(phone)
        assertCursorIn(squat.weight(1), "after 100 was typed")
        assertNoRestShown()

        // When the user chooses the next icon from the weight
        chooseBarIcon(KeyboardBarIcons.NEXT_FIELD, keyboardStaysOpen = false)

        // Then the rest starts, as when the field is left with a tap
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of Back Squat starts")
        assertRestStandsUnder(squat, 1)
    }

    // ---- US-5.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_5_2_1 the add icon adds an empty set 4 to Back Squat with the cursor in its reps and leaves Lat Pulldown as it was`() =
        runComposeUiTest {
            // Given Back Squat with 3 filled sets, of which set 1 is being corrected, and Lat Pulldown below it
            val saved =
                savedWorkoutWithSetTimes("00000000-0000-4000-8000-0000000000c2", squatOf(3), latPulldownOf(setOf(60.0), setOf(60.0)))
            val phone = openPhoneApp(api(workouts = listOf(saved))).phone
            openSavedWorkout()
            assertEquals(3, setCountOf(squat.name), "the sets of Back Squat")
            val latBefore = snapshotOf(lat)
            openKeyboardIn(phone, squat.reps(1))
            typeWhereTheCursorIs("6")

            // When the user chooses the add icon of the keyboard bar
            chooseBarIcon(KeyboardBarIcons.ADD_SET, keyboardStaysOpen = false)

            // Then Back Squat has an empty set 4 with the cursor in its reps, and that field is visible
            assertEquals(4, setCountOf(squat.name), "the sets of Back Squat")
            assertEquals("" to "", repsOf(squat, 4) to weightOf(squat, 4), "set 4 is empty")
            assertCursorIn(squat.reps(4), "after the add icon")
            assertFieldInSight(squat.reps(4), "after the add icon")
            // and Lat Pulldown is unchanged
            assertEquals(latBefore, snapshotOf(lat), "Lat Pulldown")
        }

    @Test
    fun `tst_010_tc_5_2_2 the add icon adds no set to 50 sets and shows the message about 50 sets`() = runComposeUiTest {
        // Given Back Squat with 50 sets, one of them being entered
        val saved = savedWorkoutWithSetTimes("00000000-0000-4000-8000-0000000000c3", squatOf(50))
        val phone = openPhoneApp(api(workouts = listOf(saved))).phone
        openSavedWorkout()
        assertEquals(50, setCountOf(squat.name), "the sets of Back Squat")
        openKeyboardIn(phone, squat.reps(1))

        // When the user chooses the add icon of the keyboard bar
        chooseBarIcon(KeyboardBarIcons.ADD_SET, keyboardStaysOpen = false)

        // Then no set is added and today's message about 50 sets is shown
        assertEquals(50, setCountOf(squat.name), "the sets of Back Squat")
        assertMessageShownAs(WorkoutTexts.TOO_MANY_SETS)
    }

    // ---- US-5.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_5_3_1 next from the last field of Back Squat opens Dumbbell Fly and puts the cursor in its weight`() =
        runComposeUiTest {
            // Given the cursor in the last field of Back Squat with 50 filled sets, and below it Lat Pulldown, all filled, and Dumbbell Fly,
            // whose first set has reps but no weight
            val saved = savedWorkoutWithSetTimes(
                "00000000-0000-4000-8000-0000000000c4",
                squatOf(50),
                latPulldownOf(setOf(60.0), setOf(60.0)),
            )
            val phone = openPhoneApp(api(workouts = listOf(saved))).phone
            openSavedWorkout()
            addExerciseByAction(fly.name)
            if (!hasSet(fly, 1)) addSet(fly.name)
            fill(fly, 1, "8", null)
            openExerciseIfClosed(squat.name)
            waitForField(squat.weight(50))
            openKeyboardIn(phone, squat.weight(50))

            // When the user chooses the next icon
            chooseBarIcon(KeyboardBarIcons.NEXT_FIELD, keyboardStaysOpen = false)

            // Then Dumbbell Fly opens, Back Squat closes, and the cursor is in the weight of the first set of Dumbbell Fly
            assertExerciseOpen(fly.name)
            assertExerciseClosed(squat.name)
            assertCursorIn(fly.weight(1), "after the next icon")
        }

    @Test
    fun `tst_010_tc_5_3_2 the next icon can't be used in the last field of the last exercise`() = runComposeUiTest {
        // Given the cursor in the last field of the last exercise, which has no further set to go to
        val saved = savedWorkoutWithSetTimes("00000000-0000-4000-8000-0000000000c5", squatOf(50))
        val phone = openPhoneApp(api(workouts = listOf(saved))).phone
        openSavedWorkout()
        waitForField(squat.weight(50))
        openKeyboardIn(phone, squat.weight(50))

        // When the user looks at the next icon
        // Then it can't be used
        assertTrue(hasBarIcon(KeyboardBarIcons.NEXT_FIELD), "the keyboard bar shows the icon \"${KeyboardBarIcons.NEXT_FIELD}\"")
        assertTrue(!barIconEnabled(KeyboardBarIcons.NEXT_FIELD), "the icon \"${KeyboardBarIcons.NEXT_FIELD}\" can't be used")
    }

    // ---- US-5.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_5_4_1 the icon that closes the keyboard takes the bar away and leaves 5 in the reps`() = runComposeUiTest {
        // Given a set being entered on a phone, with 5 typed into the reps
        val phone = openPhoneApp(api()).phone
        startWorkoutWith(squat, 1)
        openKeyboardIn(phone, squat.reps(1))
        typeWhereTheCursorIs("5")

        // When the user chooses the icon that closes the keyboard
        chooseBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD, keyboardStaysOpen = false)
        phoneFollowsTheCursor(phone)

        // Then the keyboard and its bar are gone, and the reps are still 5
        assertNoCursor("after the keyboard was closed")
        assertKeyboardBarGone("after the keyboard was closed")
        assertEquals("5", repsOf(squat, 1), "the reps of set 1")
    }

    @Test
    fun `tst_010_tc_5_4_2 in Date and time the bar has only the icon that closes the keyboard`() = runComposeUiTest {
        // Given a phone with the cursor in "Date and time"
        val phone = openPhoneApp(api()).phone
        startNewWorkout()
        openKeyboardIn(phone, WorkoutTexts.DATE_TIME)

        // When the keyboard is open
        // Then the bar has only the icon that closes the keyboard
        assertTrue(hasBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD), "the bar has the icon \"${KeyboardBarIcons.CLOSE_KEYBOARD}\"")
        assertTrue(!hasBarIcon(KeyboardBarIcons.NEXT_FIELD), "the bar has no icon \"${KeyboardBarIcons.NEXT_FIELD}\"")
        assertTrue(!hasBarIcon(KeyboardBarIcons.ADD_SET), "the bar has no icon \"${KeyboardBarIcons.ADD_SET}\"")
    }

    @Test
    fun `tst_010_tc_5_4_3 in a window 1280 dp wide no keyboard bar is shown and Tab goes from the reps to the weight`() = runComposeUiTest {
        // Given a browser window 1280 px wide on a laptop
        val app = RestartableApp(this, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        app.openAndLogIn(DraftUsers.cognito(), api().client(account), clock = SetClock(RestNow.AT))

        // When the user enters a set
        startWorkoutWithAnyLayout(squat)
        fill(squat, 1, "5", null)

        // Then no keyboard bar is shown
        assertTrue(!hasBarIcon(KeyboardBarIcons.NEXT_FIELD), "no icon \"${KeyboardBarIcons.NEXT_FIELD}\" is shown")
        assertTrue(!hasBarIcon(KeyboardBarIcons.ADD_SET), "no icon \"${KeyboardBarIcons.ADD_SET}\" is shown")
        assertTrue(!hasBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD), "no icon \"${KeyboardBarIcons.CLOSE_KEYBOARD}\" is shown")
        // and the Tab key goes from the reps to the weight
        assertCursorIn(squat.reps(1), "before Tab")
        onNode(isFocused() and hasSetTextAction()).performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        assertCursorIn(squat.weight(1), "after Tab")
    }

    /** 5 × 100 is typed into set 1 of Back Squat with the cursor left in [field]: the weight, or the reps typed last. */
    private fun ComposeUiTest.typeFiveTimesHundredEndingIn(field: String) {
        if (field == "the weight") {
            fill(squat, 1, "5", "100")
        } else {
            fill(squat, 1, null, "100")
            fill(squat, 1, "5", null)
        }
    }

    private fun closingTheKeyboardFinishesTheSet(field: String) = runComposeUiTest {
        // Given a current workout with the rest timer on, on a phone, with 5 × 100 typed into set 1 of Back Squat, the cursor in the
        // field shown and no rest running
        val phone = openPhoneApp(api(timerOn = true)).phone
        startWorkoutWith(squat, 1)
        typeFiveTimesHundredEndingIn(field)
        openKeyboardWhereTheCursorIs(phone)
        assertCursorIn(if (field == "the weight") squat.weight(1) else squat.reps(1), "after typing")
        assertNoRestShown()

        // When the user chooses the icon that closes the keyboard, without tapping another field
        chooseBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD, keyboardStaysOpen = false)
        phoneFollowsTheCursor(phone)

        // Then the keyboard is closed, the rest of Back Squat runs from 3:00 under set 1, and the set still has 5 × 100
        assertNoCursor("after the keyboard was closed")
        assertKeyboardBarGone("after the keyboard was closed")
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of Back Squat starts")
        assertRestStandsUnder(squat, 1)
        assertEquals("5" to "100", repsOf(squat, 1) to weightOf(squat, 1), "set 1")
    }

    @Test
    fun `tst_010_tc_5_4_4 closing the keyboard in the weight finishes the set and starts the rest`() =
        closingTheKeyboardFinishesTheSet("the weight")

    @Test
    fun `tst_010_tc_5_4_4 closing the keyboard in the reps finishes the set and starts the rest`() =
        closingTheKeyboardFinishesTheSet("the reps")

    @Test
    fun `tst_010_tc_5_4_5 closing the keyboard after 8 reps of Pull-Up without added weight starts the rest`() = runComposeUiTest {
        // Given a current workout with the rest timer on, on a phone, with Pull-Up and 8 typed into the reps of set 1, without added weight
        val phone = openPhoneApp(api(timerOn = true)).phone
        startWorkoutWith(pullUp, 1)
        fill(pullUp, 1, "8", null)
        openKeyboardWhereTheCursorIs(phone)
        assertCursorIn(pullUp.reps(1), "after 8 was typed")
        assertNoRestShown()

        // When the user chooses the icon that closes the keyboard
        chooseBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD, keyboardStaysOpen = false)
        phoneFollowsTheCursor(phone)

        // Then the rest of Pull-Up starts
        waitForRestTimeLeft()
        assertRestStandsUnder(pullUp, 1)
    }

    /** The keyboard is closed with the icon, and only the keyboard closes: no rest starts; the rest row [before] stays as it was. */
    private fun ComposeUiTest.closeAndSeeNoRestStart(phone: Phone, app: RestartableApp, before: String?) {
        chooseBarIcon(KeyboardBarIcons.CLOSE_KEYBOARD, keyboardStaysOpen = false)
        phoneFollowsTheCursor(phone)
        assertNoCursor("after the keyboard was closed")
        assertKeyboardBarGone("after the keyboard was closed")
        if (before == null) {
            assertNoRestShown()
            assertNoRestAlert(app.alert)
        } else {
            assertRestTimeLeft(before, "after the keyboard was closed: it goes on unchanged")
        }
    }

    @Test
    fun `tst_010_tc_5_4_6 with the rest timer on, closing the keyboard in reps without a weight starts no rest`() = runComposeUiTest {
        // Given a current workout on a phone, the rest timer on, reps without a weight in set 1, with the cursor in set 1
        val app = openPhoneApp(api(timerOn = true))
        startWorkoutWith(squat, 1)
        fill(squat, 1, "5", null)
        openKeyboardWhereTheCursorIs(app.phone)
        assertCursorIn(squat.reps(1), "after 5 was typed")

        // When the user chooses the icon that closes the keyboard
        // Then only the keyboard closes; no rest starts
        closeAndSeeNoRestStart(app.phone, app, before = null)
    }

    @Test
    fun `tst_010_tc_5_4_6 with the rest timer off, closing the keyboard in 5 × 100 starts no rest`() = runComposeUiTest {
        // Given a current workout on a phone, the rest timer off, 5 × 100 in set 1, with the cursor in set 1
        val app = openPhoneApp(api(timerOn = false))
        startWorkoutWith(squat, 1)
        fill(squat, 1, "5", "100")
        openKeyboardWhereTheCursorIs(app.phone)
        assertCursorIn(squat.weight(1), "after 100 was typed")

        // When the user chooses the icon that closes the keyboard
        // Then only the keyboard closes; no rest starts
        closeAndSeeNoRestStart(app.phone, app, before = null)
    }

    @Test
    fun `tst_010_tc_5_4_6 closing the keyboard after correcting a finished set leaves the rest of set 2 as it is`() = runComposeUiTest {
        // Given a current workout on a phone, the rest timer on, set 1 finished before and corrected now, with the rest of set 2 running
        val clock = SetClock(RestNow.AT)
        val app = openPhoneApp(api(timerOn = true), clock)
        startWorkoutWith(squat, 2)
        finishSet(squat, 1)
        finishSet(squat, 2)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 2 starts at 3:00")
        moveClock(clock, 10.seconds)
        waitForTimeLeft("2:50")
        openKeyboardIn(app.phone, squat.reps(1))
        typeWhereTheCursorIs("6")
        assertCursorIn(squat.reps(1), "after the correction")

        // When the user chooses the icon that closes the keyboard
        // Then only the keyboard closes; the rest that runs goes on unchanged
        closeAndSeeNoRestStart(app.phone, app, before = "2:50")
    }

    // ---- What a test reads -----------------------------------------------------------------------------------------------------

    /** What [lift] shows: the card's words while it is closed, else the values of its sets. */
    private fun ComposeUiTest.snapshotOf(lift: Lift): Any =
        closedCardWords(lift.name) ?: (1..setCountOf(lift.name)).map { repsOf(lift, it) to weightOf(lift, it) }

    private companion object {
        /** A phone's screen inside the test's root (768 dp high): every row can be reached by a finger. */
        const val PHONE_HEIGHT = 740
    }
}

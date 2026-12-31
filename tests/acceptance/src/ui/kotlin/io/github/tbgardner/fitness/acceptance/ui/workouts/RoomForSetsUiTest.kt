@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.acceptance.ui.support.CalendarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.RoomForSets
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.ScrollPosition
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertBarAtBottom
import io.github.tbgardner.fitness.acceptance.ui.support.assertBarAtLeft
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertColumnsFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertExercisePickerShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertSameBox
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertTextDrawnInFull
import io.github.tbgardner.fitness.acceptance.ui.support.drawnBounds
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.hasAnyGroupLine
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.hideKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.inkOf
import io.github.tbgardner.fitness.acceptance.ui.support.isBetween
import io.github.tbgardner.fitness.acceptance.ui.support.labelledNode
import io.github.tbgardner.fitness.acceptance.ui.support.marginsAt
import io.github.tbgardner.fitness.acceptance.ui.support.navigationBarShown
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openDetailsOf
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressBackIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.requireKeyboardBar
import io.github.tbgardner.fitness.acceptance.ui.support.requireTopBar
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.scrollFieldIntoView
import io.github.tbgardner.fitness.acceptance.ui.support.scrollSetsTo
import io.github.tbgardner.fitness.acceptance.ui.support.setRowBox
import io.github.tbgardner.fitness.acceptance.ui.support.setsFullyVisible
import io.github.tbgardner.fitness.acceptance.ui.support.showKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.tapField
import io.github.tbgardner.fitness.acceptance.ui.support.textNode
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.acceptance.ui.support.wideWorkoutLayoutShown
import io.github.tbgardner.fitness.acceptance.ui.support.windowSize
import io.github.tbgardner.fitness.acceptance.ui.support.workoutOn
import io.github.tbgardner.fitness.shared.api.SetDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * More room for the sets (CP-010/US-1, TST-010 TC-1.x), on the shared screens with a faked API, a set clock, a phone whose screen
 * size and keyboard height the test sets, and the hint store with every hint shown (TST-010 strategy ui). Every size is measured on the
 * drawn screen: where a node is drawn, how a text lays out, the pixels of a field. Controls are found by the names of ARCH-010 §3.2.
 */
class RoomForSetsUiTest {
    private val squat = Lift.BACK_SQUAT

    /** Opens the app on a phone of [width] × [height] dp, logged in as the fixed account; returns the phone. */
    private suspend fun ComposeUiTest.openPhoneApp(width: Int, height: Int, api: DraftApi = DraftApi()): Phone {
        val phone = Phone()
        val app = RestartableApp(this, widthDp = width, heightDp = height)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return phone
    }

    /** The user's earlier workout of 24 December with Back Squat and one set of 10 × 102.5. */
    private fun earlierSquat() = DraftApi(
        workouts = mutableListOf(
            savedWorkout(
                "00000000-0000-4000-8000-0000000000b1",
                "${RoomForSets.PREVIOUS_DATE}T08:00:00+02:00",
                SQUAT,
                sets = listOf(SetDto(reps = 10, weightKg = 102.5)),
            ),
        ),
    ).also { it.derivePrevious = true }

    // ---- CP-010/US-1.AC-1: no navigation bar inside a workout ---------------------------------------------------------------

    /** The screen shown has no navigation bar, without the keyboard and with it. */
    private fun ComposeUiTest.assertNoNavigationBar(phone: Phone, screen: String) {
        assertTrue(!navigationBarShown(), "no navigation bar is shown on $screen without the keyboard")
        showKeyboard(phone)
        assertTrue(!navigationBarShown(), "no navigation bar is shown on $screen with the keyboard")
        hideKeyboard(phone)
    }

    @Test
    fun `tst_010_tc_1_1_1 a new workout shows no navigation bar, with and without the keyboard`() = runComposeUiTest {
        // Given a logged-in user on a phone
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        // When they open a new workout
        startNewWorkout()
        assertTrue(hasControl(WorkoutTexts.SAVE_WORKOUT), "a new workout is shown")
        // Then no navigation bar
        assertNoNavigationBar(phone, "a new workout")
    }

    @Test
    fun `tst_010_tc_1_1_1 a saved workout shows no navigation bar, with and without the keyboard`() = runComposeUiTest {
        // Given a logged-in user on a phone, with a saved workout
        val api = DraftApi(workouts = mutableListOf(workoutOn(1, RoomForSets.PREVIOUS_DATE, SQUAT)))
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT, api)
        // When they open it
        openDay(RoomForSets.PREVIOUS_DATE)
        openWorkoutAt("08:00")
        assertShownText(FakeExercises.BACK_SQUAT)
        // Then no navigation bar
        assertNoNavigationBar(phone, "a saved workout")
    }

    @Test
    fun `tst_010_tc_1_1_1 the exercise picker shows no navigation bar, with and without the keyboard`() = runComposeUiTest {
        // Given a logged-in user on a phone, in a new workout
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        startNewWorkout()
        // When the exercise picker is shown
        pressControl(WorkoutTexts.ADD_EXERCISE)
        assertExercisePickerShown()
        // Then no navigation bar
        assertNoNavigationBar(phone, "the exercise picker")
    }

    @Test
    fun `tst_010_tc_1_1_1 an exercise's details show no navigation bar, with and without the keyboard`() = runComposeUiTest {
        // Given a logged-in user on a phone, in the exercise picker
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        startNewWorkout()
        pressControl(WorkoutTexts.ADD_EXERCISE)
        // When an exercise's details are shown
        openDetailsOf(FakeExercises.BACK_SQUAT)
        assertTrue(hasAnyGroupLine(ExerciseTexts.MAIN_GROUP_FIELD), "the details of ${FakeExercises.BACK_SQUAT} are shown")
        // Then no navigation bar
        assertNoNavigationBar(phone, "an exercise's details")
    }

    @Test
    fun `tst_010_tc_1_1_1 Create exercise shows no navigation bar, with and without the keyboard`() = runComposeUiTest {
        // Given a logged-in user on a phone, in the exercise picker
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        startNewWorkout()
        pressControl(WorkoutTexts.ADD_EXERCISE)
        // When Create exercise is shown
        pressControl(ExerciseTexts.CREATE_EXERCISE)
        assertShownText(ExerciseTexts.NAME_FIELD)
        // Then no navigation bar
        assertNoNavigationBar(phone, "Create exercise")
    }

    @Test
    fun `tst_010_tc_1_1_2 going back from a new workout opened from Calendar shows Calendar with the navigation bar`() = runComposeUiTest {
        // Given a user on a phone in a new workout opened from Calendar
        openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        startNewWorkout()
        assertTrue(hasControl(WorkoutTexts.SAVE_WORKOUT), "a new workout is shown")

        // When they go back
        pressBackIcon()

        // Then Calendar is shown with the navigation bar
        assertCalendarShown()
        assertBarAtBottom()
    }

    @Test
    fun `tst_010_tc_1_1_3 at 1280 px a workout keeps the navigation rail at the left`() = runComposeUiTest {
        // Given a browser window 1280 px wide
        openPhoneApp(WindowWidth.WIDER, WindowHeight.WIDE)
        // When the user opens a workout
        startNewWorkout()
        // Then the navigation rail at the left is still shown
        assertBarAtLeft()
    }

    /**
     * Kept from the retired TST-002 case of the exercise picker in the wide layout: the picker beside the workout does not take the
     * rail away either (CP-010/US-1.AC-1: "The wide layout keeps its rail on these screens").
     */
    @Test
    fun `tst_010 at 1280 px the exercise picker beside the workout keeps the navigation rail at the left`() = runComposeUiTest {
        // Given a logged-in user in a browser window 1280 × 800 px, on a new workout
        openPhoneApp(WindowWidth.WIDER, WindowHeight.WIDE)
        startNewWorkout()
        // When the exercise picker is shown (open at the right of the workout, or after "Add exercise")
        if (!wideWorkoutLayoutShown()) pressControl(WorkoutTexts.ADD_EXERCISE)
        // Then the exercise picker is shown and the rail stays on the left side
        assertTrue(wideWorkoutLayoutShown(), "the exercise picker is shown")
        assertBarAtLeft()
    }

    // ---- CP-010/US-1.AC-2: 7 of 8 sets in sight -----------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_1_2_1 at least 7 of 8 sets are fully visible between the top bar and the keyboard bar`() = runComposeUiTest {
        // Given Back Squat with 8 sets on a screen of 440 × 956 with the keyboard open, no rest running, and set 4 being entered
        val phone = openPhoneApp(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)
        startWorkoutWith(squat, 8)
        tapField(squat.reps(4))
        showKeyboard(phone)

        // When the sets are scrolled so that they fill the space between the top bar and the keyboard bar
        // (the list is brought to each of its positions; the most sets in sight at one of them is what the screen can show)
        val atPositions = ScrollPosition.entries.map { position ->
            scrollSetsTo(squat, position)
            setsFullyVisible(squat, 8).size
        }
        // and with each set that is composed brought to the edge of the space, as a finger would
        val atSets = (1..8).filter { fieldBox(squat.reps(it)) != null }.map { set ->
            scrollFieldIntoView(squat.reps(set))
            setsFullyVisible(squat, 8).size
        }
        val mostInSight = (atPositions + atSets).max()

        // Then at least 7 sets are fully visible
        assertTrue(mostInSight >= 7, "at least 7 of 8 sets are fully visible between the top bar and the keyboard bar, not $mostInSight")
    }

    // ---- CP-010/US-1.AC-3: the tapped field is in view, the bars stay where they are ------------------------------------------

    /**
     * The workout is scrolled to [position]; the user taps [field] and the keyboard opens; the field is fully visible between the top
     * bar and the keyboard bar, the top bar hasn't moved, and the keyboard bar stands on the keyboard.
     */
    private fun ComposeUiTest.keyboardLeavesRoomForField(phone: Phone, position: ScrollPosition, field: String) {
        // Given a workout with Back Squat and 8 sets on a phone, scrolled to the position shown (the screen is short, so it scrolls)
        startWorkoutWith(squat, 8)
        scrollSetsTo(squat, position)
        val window = windowSize()
        val topBarBefore = requireTopBar()
        val fieldBefore = fieldBox(field)
        assertTrue(
            fieldBefore != null && fieldBefore.isBetween(topBarBefore.bottom, window.bottom),
            "the field \"$field\" is on the screen before the keyboard opens, at $fieldBefore",
        )

        // When the user taps the field shown and the keyboard opens
        tapField(field)
        showKeyboard(phone)

        // Then the field is fully visible between the top bar and the keyboard bar
        val topBar = requireTopBar()
        val keyboardBar = requireKeyboardBar()
        val box = fieldBox(field)
        assertTrue(
            box != null && box.isBetween(topBar.bottom, keyboardBar.top),
            "the field \"$field\" at $box is between the top bar ($topBar) and the keyboard bar ($keyboardBar)",
        )
        // the top bar hasn't moved
        assertSameBox(topBarBefore, topBar, "the top bar hasn't moved")
        // and the keyboard bar stands directly on the keyboard with no empty space in between
        val keyboardTop = window.bottom - phone.keyboardHeight
        assertTrue(
            (keyboardBar.bottom - keyboardTop).value in -1f..1f,
            "the keyboard bar ends at ${keyboardBar.bottom}, where the keyboard starts at $keyboardTop",
        )
    }

    @Test
    fun `tst_010_tc_1_3_1 scrolled to the top, tapping the reps of set 1 leaves it in view above the keyboard bar`() = runComposeUiTest {
        val phone = openPhoneApp(PhoneScreen.SMALL_WIDTH, RoomForSets.SHORT_PHONE_HEIGHT)
        keyboardLeavesRoomForField(phone, ScrollPosition.Top, squat.reps(1))
    }

    @Test
    fun `tst_010_tc_1_3_1 scrolled to the end, tapping the weight of set 8 leaves it in view above the keyboard bar`() = runComposeUiTest {
        val phone = openPhoneApp(PhoneScreen.SMALL_WIDTH, RoomForSets.SHORT_PHONE_HEIGHT)
        keyboardLeavesRoomForField(phone, ScrollPosition.End, squat.weight(8))
    }

    @Test
    fun `tst_010_tc_1_3_1 scrolled to the middle, tapping the weight of set 5 leaves it in view above the keyboard bar`() =
        runComposeUiTest {
            val phone = openPhoneApp(PhoneScreen.SMALL_WIDTH, RoomForSets.SHORT_PHONE_HEIGHT)
            keyboardLeavesRoomForField(phone, ScrollPosition.Middle, squat.weight(5))
        }

    // ---- CP-010/US-1.AC-4: the numbers fit and stand in the middle of their fields -----------------------------------------------

    @Test
    fun `tst_010_tc_1_4_1 at 360 dp 10, 102 point 5 and the previous performance are drawn in full, numbers in the middle`() =
        runComposeUiTest {
            // Given a set of 10 reps and 102.5 kg, whose previous performance is 10 × 102.5, on a phone 360 dp wide
            openPhoneApp(PhoneScreen.SMALL_WIDTH, PhoneScreen.SMALL_HEIGHT, earlierSquat())
            startWorkoutWith(squat, 1)
            fill(squat, 1, "10", "102.5")
            waitUntil("the previous performance of set 1 is shown", 5_000) {
                textOfLabelled(ExerciseTexts.previousOfSet(1)).contains("10 × 102.5")
            }

            // When the workout is shown
            waitForIdle()

            // Then "10", "102.5" and the previous performance are drawn in full, and nothing can be scrolled sideways
            assertColumnsFullyVisible(squat.name, 1)
            assertTextDrawnInFull(labelledNode(ExerciseTexts.previousOfSet(1)), "the previous performance of set 1")
            // both numbers stand in the middle of the height of their fields, whole and not touching the field's edges
            listOf(squat.reps(1) to "10", squat.weight(1) to "102.5").forEach { (field, value) ->
                val ink = inkOf(field)
                assertTrue(
                    ink.top > 0.5.dp && ink.bottom < ink.fieldHeight - 0.5.dp,
                    "\"$value\" is drawn in full, not cut at the top or the bottom of its field",
                )
                assertTrue(
                    ink.left > 0.5.dp && ink.right < ink.fieldWidth - 0.5.dp,
                    "\"$value\" is drawn in full, not cut at the sides of its field",
                )
                assertTrue(ink.bottom - ink.top >= 8.dp, "\"$value\" is drawn at a readable size, not ${ink.bottom - ink.top} high")
                val off = ink.centre - ink.fieldHeight / 2
                assertTrue(
                    off.value in -3f..3f,
                    "\"$value\" stands in the middle of its field's height of ${ink.fieldHeight}: its ink is centred ${off.value} dp away",
                )
            }
        }

    // ---- CP-010/US-1.AC-5: the date on one line, no empty line after it ------------------------------------------------------------

    @Test
    fun `tst_010_tc_1_5_1 at 360 dp 24 December stands on one line and the sets follow without an empty line`() = runComposeUiTest {
        // Given Back Squat, last done on 24 December, on a phone 360 dp wide
        openPhoneApp(PhoneScreen.SMALL_WIDTH, PhoneScreen.SMALL_HEIGHT, earlierSquat())
        // When the workout is shown
        startWorkoutWith(squat, 1)
        waitUntil("the date of the previous performance is shown", 5_000) { textNodeCount(RoomForSets.PREVIOUS_DATE_TEXT) > 0 }

        // Then "24 December" stands on one line
        val date = textNode(RoomForSets.PREVIOUS_DATE_TEXT)
        assertTextDrawnInFull(date, "\"${RoomForSets.PREVIOUS_DATE_TEXT}\"", maxLines = 1)
        // and the sets follow without an empty line: what lies between the date and the first set is less than a line of the date's text
        val dateBox = drawnBounds(RoomForSets.PREVIOUS_DATE_TEXT)
        val row = setRowBox(squat, 1)
        assertTrue(row != null, "the first set is shown")
        val gap = row.top - dateBox.bottom
        assertTrue(
            gap < dateBox.height,
            "the first set starts $gap below the date, which is a line or more (the line is ${dateBox.height} high)",
        )
    }

    private fun ComposeUiTest.textNodeCount(text: String): Int =
        onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `tst_010_tc_1_5_2 at 360 dp First time logging this exercise is shown in full`() = runComposeUiTest {
        // Given an exercise done for the first time, on a phone 360 dp wide
        openPhoneApp(PhoneScreen.SMALL_WIDTH, PhoneScreen.SMALL_HEIGHT)
        // When it is added to a workout
        startWorkoutWith(squat, 1)
        waitUntil("the previous performance answers", 5_000) { textNodeCount(CalendarTexts.FIRST_TIME) > 0 }
        // Then "First time logging this exercise" is shown in full (it may take more than one line)
        assertTextDrawnInFull(textNode(CalendarTexts.FIRST_TIME), "\"${CalendarTexts.FIRST_TIME}\"")
        val window = windowSize()
        val box = drawnBounds(CalendarTexts.FIRST_TIME)
        assertTrue(
            box.left >= window.left && box.right <= window.right,
            "\"${CalendarTexts.FIRST_TIME}\" ($box) is inside the window width ($window)",
        )
    }

    // ---- CP-010/US-1.AC-6: at most 16 dp at each side of an exercise ----------------------------------------------------------------

    private suspend fun ComposeUiTest.assertSidesAtMost16dp(width: Int) {
        // Given a phone of the width shown
        openPhoneApp(width, PhoneScreen.LARGE_HEIGHT)
        // When the workout is shown (with Back Squat open)
        startWorkoutWith(squat, 1)
        val row = setRowBox(squat, 1)
        assertTrue(row != null, "the first set is shown")
        // Then the space at each side of the exercise is at most 16 dp: measured from the pixels, from the edge of the window to the
        // first thing drawn on the height of the set's row (the exercise's card)
        val (left, right) = marginsAt((row.top + row.bottom) / 2)
        val most: Dp = 16.dp
        assertTrue(left <= most + 0.5.dp, "at $width dp the space at the left of the exercise is $left, at most $most")
        assertTrue(right <= most + 0.5.dp, "at $width dp the space at the right of the exercise is $right, at most $most")
        assertEquals(width.dp, windowSize().width, "the phone is $width dp wide")
    }

    @Test
    fun `tst_010_tc_1_6_1 on a phone 440 dp wide the space at each side of an exercise is at most 16 dp`() =
        runComposeUiTest { assertSidesAtMost16dp(440) }

    @Test
    fun `tst_010_tc_1_6_1 on a phone 412 dp wide the space at each side of an exercise is at most 16 dp`() =
        runComposeUiTest { assertSidesAtMost16dp(412) }

    @Test
    fun `tst_010_tc_1_6_1 on a phone 360 dp wide the space at each side of an exercise is at most 16 dp`() =
        runComposeUiTest { assertSidesAtMost16dp(360) }
}

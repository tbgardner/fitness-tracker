@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.removing

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.acceptance.ui.support.AtTheLimit
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.DropTexts
import io.github.tbgardner.fitness.acceptance.ui.support.JustBelow
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RemovingTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.SetTimeTexts
import io.github.tbgardner.fitness.acceptance.ui.support.SwipeDistance
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutControlTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertBinShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOn
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoBinShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoDropControl
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestStandsUnder
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetsAre
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertTimeBetweenSets
import io.github.tbgardner.fitness.acceptance.ui.support.chooseUndo
import io.github.tbgardner.fitness.acceptance.ui.support.fieldWithCursor
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.markAsDropAndMoveOn
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.moveFingerOnSet
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseIfClosed
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseMenu
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressByAction
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressMenuEntry
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.setCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.showKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.swipeSet
import io.github.tbgardner.fitness.acceptance.ui.support.tapField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Removing a set and putting it back (CP-010/US-4.AC-1, AC-2, AC-4, AC-6, AC-7, AC-8; TST-010 TC-4.1.1, TC-4.1.2, TC-4.1.4, TC-4.2.1,
 * TC-4.2.2, TC-4.2.3, TC-4.4.1, TC-4.6.1, TC-4.7.1, TC-4.7.2, TC-4.8.1, level ui), on the shared screens with a faked API, a set clock
 * (2026-12-28 18:00, UTC+2), a phone whose keyboard the test opens and every hint shown. The words are those of ARCH-010 §3.2; the swipes
 * start and end at the distances of ARCH-010 D-6: 200 dp removes, 60 dp leaves the bin open, and the cases that must not remove a set
 * swipe just below the limits (39 dp, 179 dp, a start 23 dp from the right edge). A bin that is drawn is read from the window's pixels.
 * Until the implementing tasks of PLAN-010 are merged these tests fail because the behaviour is missing. A case with examples is one test
 * per example row, each with the case ID in its name.
 */
class RemovingSetsUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    /** The API of a user whose rest timer is [timerOn], with [own] rest times (seconds, by exercise id). */
    private fun api(timerOn: Boolean = false, own: Map<String, Int> = emptyMap()) =
        DraftApi().also { it.rest.seed(account, timerOn = timerOn, own = own) }

    /** Opens the app on a phone of 440 × 740 dp, logged in as the fixed account. */
    private suspend fun ComposeUiTest.openPhoneApp(api: DraftApi, clock: SetClock = SetClock(RestNow.AT), phone: Phone = Phone()): Phone {
        val app = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = PHONE_HEIGHT)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return phone
    }

    /** A new workout with Back Squat, 5 × 100, 5 × 105 and 5 × 110 (the first three sets of the cases). */
    private fun ComposeUiTest.threeSets() {
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")
    }

    private fun ComposeUiTest.assertTheThreeSets(what: String) =
        assertSetsAre(squat, listOf("5" to "100", "5" to "105", "5" to "110"), what)

    /** The user removes set [set] with one long swipe to the left. */
    private fun ComposeUiTest.swipeAway(set: Int) = swipeSet(squat.name, set, SwipeDistance.LONG)

    // ---- US-4.AC-1 -------------------------------------------------------------------------------------------------------------

    private fun ComposeUiTest.assertSecondSetOfThreeRemoved() {
        // 5 × 105 is gone at once, and 5 × 110 follows 5 × 100
        assertSetsAre(squat, listOf("5" to "100", "5" to "110"), "after the second set was removed")
        // and a line says "5 × 105 removed" with "Undo"
        assertShownText(RemovingTexts.removed("5", "105"))
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown")
    }

    @Test
    fun `tst_010_tc_4_1_1 one long swipe to the left removes the second set at once and offers Undo`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
        openPhoneApp(api())
        threeSets()
        assertTheThreeSets("at first")

        // When the user swipes the second set far to the left
        swipeAway(2)

        // Then 5 × 105 is gone at once, 5 × 110 follows 5 × 100, and a line says "5 × 105 removed" with "Undo"
        assertSecondSetOfThreeRemoved()
    }

    @Test
    fun `tst_010_tc_4_1_1 a short swipe to the left and a tap on the bin remove the second set at once and offer Undo`() =
        runComposeUiTest {
            // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
            openPhoneApp(api())
            threeSets()
            assertTheThreeSets("at first")

            // When the user swipes the second set a little to the left, and taps the bin that appears
            swipeSet(squat.name, 2, SwipeDistance.SHORT)
            assertBinShown(squat.name, 2)
            pressControl(DropTexts.removeSet(squat.name, 2))

            // Then 5 × 105 is gone at once, 5 × 110 follows 5 × 100, and a line says "5 × 105 removed" with "Undo"
            assertSecondSetOfThreeRemoved()
        }

    @Test
    fun `tst_010_tc_4_1_1 a swipe of exactly 180 dp to the left removes the second set at once and offers Undo`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
        openPhoneApp(api())
        threeSets()

        // When the user swipes the second set exactly as far as D-6 removes it
        moveFingerOnSet(squat.name, 2, left = AtTheLimit.REMOVES)

        // Then 5 × 105 is gone at once, 5 × 110 follows 5 × 100, and a line says "5 × 105 removed" with "Undo"
        assertSecondSetOfThreeRemoved()
    }

    @Test
    fun `tst_010_tc_4_1_1 a swipe of exactly 40 dp to the left and a tap on the bin remove the second set and offer Undo`() =
        runComposeUiTest {
            // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
            openPhoneApp(api())
            threeSets()

            // When the user swipes the second set exactly as far as D-6 leaves it open, and taps the bin that appears
            moveFingerOnSet(squat.name, 2, left = AtTheLimit.OPENS)
            assertBinShown(squat.name, 2)
            pressControl(DropTexts.removeSet(squat.name, 2))

            // Then 5 × 105 is gone at once, 5 × 110 follows 5 × 100, and a line says "5 × 105 removed" with "Undo"
            assertSecondSetOfThreeRemoved()
        }

    @Test
    fun `tst_010_tc_4_1_1 a long swipe that starts 24 dp from the right edge removes the second set and offers Undo`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
        openPhoneApp(api())
        threeSets()

        // When the user swipes the second set far to the left, from exactly the edge that D-6 leaves to the phone up to
        moveFingerOnSet(squat.name, 2, left = SwipeDistance.LONG, fromRightEdge = AtTheLimit.EDGE)

        // Then 5 × 105 is gone at once, 5 × 110 follows 5 × 100, and a line says "5 × 105 removed" with "Undo"
        assertSecondSetOfThreeRemoved()
    }

    private fun noSetIsRemoved(whatTheUserDoes: ComposeUiTest.() -> Unit) = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110 on a phone
        openPhoneApp(api())
        threeSets()

        // When the user does what is shown
        whatTheUserDoes()

        // Then no set is removed
        assertTheThreeSets("after it")
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "no removal is offered to be undone")
    }

    @Test
    fun `tst_010_tc_4_1_2 a swipe of a few dp to the left, let go, removes no set`() =
        noSetIsRemoved { moveFingerOnSet(squat.name, 2, left = JustBelow.OPENS) }

    @Test
    fun `tst_010_tc_4_1_2 a swipe that shows the bin and a tap on a field of another set remove no set`() = noSetIsRemoved {
        swipeSet(squat.name, 2, SwipeDistance.SHORT)
        tapField(squat.reps(1))
    }

    @Test
    fun `tst_010_tc_4_1_2 a swipe that stops just below the distance that removes a set removes no set`() =
        noSetIsRemoved { moveFingerOnSet(squat.name, 2, left = JustBelow.REMOVES) }

    @Test
    fun `tst_010_tc_4_1_2 a finger that starts on a set and moves up removes no set`() =
        noSetIsRemoved { moveFingerOnSet(squat.name, 2, left = 0.dp, up = UP) }

    @Test
    fun `tst_010_tc_4_1_2 a swipe that starts at the right edge of the screen removes no set`() =
        noSetIsRemoved { moveFingerOnSet(squat.name, 2, left = SwipeDistance.LONG, fromRightEdge = JustBelow.EDGE) }

    // ---- US-4.AC-1: the cursor ---------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_1_4 swiping away the set with the cursor puts the cursor in the set that took its place, keyboard open`() =
        runComposeUiTest {
            // Given three sets, with the cursor in the reps of set 2 and the keyboard open
            val phone = openPhoneApp(api())
            threeSets()
            tapField(squat.reps(2))
            showKeyboard(phone)
            assertTrue(fieldWithCursor().orEmpty().contains(squat.reps(2)), "the cursor is in the reps of set 2: ${fieldWithCursor()}")

            // When the user swipes set 2 away
            swipeAway(2)

            // Then the cursor is in the reps of the set that took its place (5 × 110, now set 2)
            assertEquals("110", weightOf(squat, 2), "the set that took the place of set 2")
            assertTrue(
                fieldWithCursor().orEmpty().contains(squat.reps(2)),
                "the cursor is in the reps of the set that took its place: ${fieldWithCursor()}",
            )
            // and the keyboard is still open: at ui level a field holding the cursor is what keeps it open, as checked above
        }

    // ---- US-4.AC-2 -------------------------------------------------------------------------------------------------------------

    private fun undoOnADropSet(removed: Int) = runComposeUiTest {
        // Given a drop set of 8 × 60, 6 × 40 and 5 × 30, whose set [removed] was removed
        openPhoneApp(api())
        startWorkoutWith(squat, 3)
        fill(squat, 1, "8", "60")
        fill(squat, 2, "6", "40")
        fill(squat, 3, "5", "30")
        markAsDropAndMoveOn(squat.name, 2)
        markAsDropAndMoveOn(squat.name, 3)
        swipeAway(removed)
        assertSetsAre(
            squat,
            listOf("8" to "60", "6" to "40", "5" to "30").filterIndexed { index, _ -> index != removed - 1 },
            "after the removal",
        )

        // When the user chooses "Undo"
        chooseUndo()

        // Then the sets are 8 × 60, 6 × 40 and 5 × 30 again, the last two marked as drops
        assertSetsAre(squat, listOf("8" to "60", "6" to "40", "5" to "30"), "after Undo")
        assertNoDropControl(squat.name, 1)
        assertDropOn(squat.name, 2)
        assertDropOn(squat.name, 3)
    }

    @Test
    fun `tst_010_tc_4_2_1 undo puts the first set of a drop set back`() = undoOnADropSet(1)

    @Test
    fun `tst_010_tc_4_2_1 undo puts the second set of a drop set back`() = undoOnADropSet(2)

    @Test
    fun `tst_010_tc_4_2_1 undo puts the third set of a drop set back`() = undoOnADropSet(3)

    @Test
    fun `tst_010_tc_4_2_2 undo puts the removed set back as the second one and leaves 5 × 120 as the last`() = runComposeUiTest {
        // Given set 2 of three sets was removed, and the user then entered a new last set 5 × 120
        openPhoneApp(api())
        threeSets()
        swipeAway(2)
        tapField(squat.reps(1))
        if (!hasSet(squat, 3)) addSet(squat.name)
        fill(squat, 3, "5", "120")
        assertSetsAre(squat, listOf("5" to "100", "5" to "110", "5" to "120"), "before Undo")

        // When they choose "Undo" while it is offered
        chooseUndo()

        // Then the removed set is the second one again, and 5 × 120 is still the last
        assertSetsAre(squat, listOf("5" to "100", "5" to "105", "5" to "110", "5" to "120"), "after Undo")
    }

    @Test
    fun `tst_010_tc_4_2_3 undo gives set 2 its time back, so the saved workout says 3 20 since the last set`() = runComposeUiTest {
        // Given a current workout with the rest timer on, whose set 2 was finished at 18:03:20 (set 1 at 18:00:00) and then removed
        val clock = SetClock(RestNow.AT)
        val api = api(timerOn = true)
        openPhoneApp(api, clock)
        startWorkoutWith(squat, 2)
        finishSet(squat, 1, "5", "100")
        moveClock(clock, 200.seconds)
        finishSet(squat, 2, "5", "105")
        swipeAway(2)

        // When the user chooses "Undo", saves the workout and opens it again
        chooseUndo()
        saveWorkout()
        waitUntil("the workout is saved", 5_000) { api.saveCalls >= 1 }
        openDay(day)
        openWorkoutAt(workoutTime)
        openExerciseIfClosed(squat.name)
        waitForField(squat.reps(2))

        // Then set 2 has its time again: "3:20 since the last set"
        assertTimeBetweenSets(squat, 2, SetTimeTexts.sinceTheLastSet("3:20"))
    }

    // ---- US-4.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_4_1 removing an empty set is without a line with Undo`() = runComposeUiTest {
        // Given Back Squat with 5 × 100 and an empty second set
        openPhoneApp(api())
        startWorkoutWith(squat, 2)
        fill(squat, 1, "5", "100")
        assertSetShown(squat, 2)
        assertEquals("", repsOf(squat, 2), "reps of set 2")
        assertEquals("", weightOf(squat, 2), "weight of set 2")

        // When the user removes the empty set
        swipeAway(2)

        // Then it is gone and no line with "Undo" is shown
        assertEquals(1, setCountOf(squat.name), "the sets of ${squat.name}")
        assertSetShown(squat, 2, shown = false)
        assertTrue(!hasControl(WorkoutControlTexts.UNDO), "no line with \"${WorkoutControlTexts.UNDO}\" is shown")
    }

    // ---- US-4.AC-6 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_6_1 the rest of a removed set has run on, 1 15 left after Undo, under set 2`() = runComposeUiTest {
        // Given a rest that set 2 started, with 1:20 left (a rest of 1:30, and 10 seconds gone)
        val clock = SetClock(RestNow.AT)
        openPhoneApp(api(timerOn = true, own = mapOf("back-squat" to 90)), clock)
        startWorkoutWith(squat, 3)
        finishSet(squat, 1)
        finishSet(squat, 2)
        assertEquals("1:30", waitForRestTimeLeft(), "the rest of set 2 starts at 1:30")
        moveClock(clock, 10.seconds)
        waitForTimeLeft("1:20")

        // When the user removes set 2 and chooses "Undo" after 5 seconds
        swipeAway(2)
        moveClock(clock, 5.seconds)
        chooseUndo()

        // Then the rest has 1:15 left and stands under set 2
        waitForTimeLeft("1:15")
        assertRestTimeLeft("1:15", "after Undo")
        assertRestStandsUnder(squat, 2)
    }

    // ---- US-4.AC-7 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_7_1 Remove sets shows a bin on every set, a tap removes the second and the check mark ends it`() = runComposeUiTest {
        // Given Back Squat with 3 sets on a phone
        openPhoneApp(api())
        threeSets()

        // When the user chooses "Remove sets" in the menu next to its name
        assertTrue(openExerciseMenu(squat.name), "Back Squat has the icon \"${WorkoutControlTexts.moreFor(squat.name)}\"")
        pressMenuEntry(WorkoutControlTexts.REMOVE_SETS)

        // Then all 3 sets have a bin
        (1..3).forEach { assertBinShown(squat.name, it) }

        // When they tap the bin of the second set
        pressControl(DropTexts.removeSet(squat.name, 2))

        // Then the second set is gone
        assertSetsAre(squat, listOf("5" to "100", "5" to "110"), "after the bin of set 2 was tapped")

        // When they choose the check mark
        pressControl(WorkoutControlTexts.DONE)

        // Then no bin is shown
        (1..setCountOf(squat.name)).forEach { assertNoBinShown(squat.name, it) }
    }

    @Test
    fun `tst_010_tc_4_7_2 a screen reader offers Remove Back Squat set 2 on every set and removes set 2 with it`() = runComposeUiTest {
        // Given Back Squat with 3 sets on a phone, not swiped, and a screen reader
        openPhoneApp(api(), phone = Phone(screenReaderOn = true))
        threeSets()

        // When the user moves through the sets
        // Then every set offers its bin, with no swipe and no "Remove sets"
        (1..3).forEach {
            val name = DropTexts.removeSet(squat.name, it)
            assertTrue(hasControl(name), "the accessibility tree offers \"$name\"")
        }

        // When they choose "Remove Back Squat set 2"
        pressByAction(hasContentDescription(DropTexts.removeSet(squat.name, 2)) and hasClickAction(), "\"Remove Back Squat set 2\"")

        // Then set 2 is gone
        assertSetsAre(squat, listOf("5" to "100", "5" to "110"), "after \"Remove Back Squat set 2\"")
    }

    // ---- US-4.AC-8 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_4_8_1 in a window 1280 dp wide the bin in the row of the second set removes it and offers Undo`() = runComposeUiTest {
        // Given a browser window 1280 px wide with Back Squat and 2 sets
        val app = RestartableApp(this, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        app.openAndLogIn(DraftUsers.cognito(), api().client(account))
        startWorkoutWithAnyLayout(squat)
        pressByAction(
            (hasText(WorkoutTexts.addSet(squat.name)) or hasContentDescription(WorkoutTexts.addSet(squat.name))) and hasClickAction(),
            "the \"${WorkoutTexts.addSet(squat.name)}\" button",
        )
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        assertEquals(2, setCountOf(squat.name), "the sets of ${squat.name}")

        // When the user clicks the bin in the row of the second set
        // Then both rows showed a bin
        assertBinShown(squat.name, 1)
        assertBinShown(squat.name, 2)
        onNode(hasContentDescription(DropTexts.removeSet(squat.name, 2)) and hasClickAction()).performMouseInput { click() }
        waitForIdle()

        // Then the second set is gone, with "Undo"
        assertSetsAre(squat, listOf("5" to "100"), "after the bin of set 2 was clicked")
        assertTrue(hasControl(WorkoutControlTexts.UNDO), "the button \"${WorkoutControlTexts.UNDO}\" is shown")
    }

    private companion object {
        /** A phone's screen inside the test's root (768 dp high): every row can be reached by a finger. */
        const val PHONE_HEIGHT = 740

        /** The finger that starts on a set and moves up goes this far: a scroll, not a swipe to the left. */
        val UP = 120.dp
    }
}

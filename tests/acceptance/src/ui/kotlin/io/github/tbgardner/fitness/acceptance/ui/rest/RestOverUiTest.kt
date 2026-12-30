@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RequestMark
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.assertFlashWithinLimits
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoFlash
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestAlertGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestOfScreenStill
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.chooseRestOver
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasCursor
import io.github.tbgardner.fitness.acceptance.ui.support.liveRegions
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.restOverNode
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.sampleRest
import io.github.tbgardner.fitness.acceptance.ui.support.secondsOf
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.typeMore
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestOver
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestOverButton
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.withReducedMotion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Notice the end of the rest in the app (CP-006/US-4; TST-006 TC-4.1.1 to TC-4.5.1, level ui), on the shared screens with a faked API
 * that keeps rest settings per account, a set clock (2026-12-28 18:00, UTC+2), a faked rest alert and in-memory stores. The words
 * are those of ARCH-006 §3.2. The flash is counted by drawing the row at steps of the set clock. A phone is a faked rest alert that
 * is available (the default of the harness). Until the implementing tasks of PLAN-006 are merged these tests fail because the
 * behaviour is missing. A case with examples is one test per example row, each with the case ID in its name.
 *
 * "No sound is played" of TC-4.1.1 has nothing to be read from at this level: the faked rest alert records vibrations, alerts and
 * requests, not sound, and the app has no sound to play (ARCH-006 §3.1 lists only "vibrate").
 */
class RestOverUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT

    /** The API of a user whose rest timer is on. */
    private fun api() = DraftApi().also { it.rest.seed(account, timerOn = true) }

    private suspend fun ComposeUiTest.openApp(api: DraftApi, clock: SetClock): RestartableApp {
        val app = RestartableApp(this)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** A current workout with [sets] sets of Back Squat; set 1 is finished and starts a rest of 3:00, whose time left is [left]. */
    private fun ComposeUiTest.restWithTimeLeft(clock: SetClock, left: String, sets: Int = 2) {
        startWorkoutWith(squat, sets)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        val elapsed = secondsOf("3:00") - secondsOf(left)
        if (elapsed > 0) moveClock(clock, elapsed.seconds)
        waitForTimeLeft(left)
    }

    private val weightOfSet2 get() = squat.weight(2)

    private fun ComposeUiTest.setFieldOf(label: String) =
        onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).onFirst()

    // ---- US-4.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_4_1_1 Rest over replaces the countdown and only that part flashes, a phone vibrates once, no rest alert is shown`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on on screen, and a rest with 0:01 left
            val clock = SetClock(RestNow.AT)
            val api = api()
            val app = openApp(api, clock)
            restWithTimeLeft(clock, left = "0:01")
            assertEquals(0, app.alert.vibrations, "the phone has not vibrated yet")
            val mark = RequestMark(api)

            // When the rest reaches 0:00
            val zero = clock.now() + 1.seconds
            moveClock(clock, 1.seconds)
            waitForRestOver()

            // Then "Rest over" takes the place of the countdown
            assertNull(restTimeLeft(), "the countdown went")
            assertTrue(shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is shown")

            // Only that part of the screen flashes, for at most 3 seconds and at most 3 times in any second
            val sampled =
                sampleRest(clock, flashing = { restOverNode() }, still = listOf(setFieldOf(weightOfSet2)), outsideRow = true, steps = 50)
            assertFlashWithinLimits(sampled.flashing, start = zero)
            assertRestOfScreenStill(sampled)
            assertEquals("", repsOf(squat, 2), "set 2 stays as it is")

            // A phone vibrates once, no sound is played and no rest alert is shown
            assertEquals(1, app.alert.vibrations, "the phone vibrated once")
            assertRestAlertGone(app.alert, clock.now())
            mark.assertNoMoreSince("because of the rest alert")
        }

    @Test
    fun `tst_006_tc_4_1_2 the rest ends while the user types in the reps field of set 2 and the cursor and what they typed stay`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on and a rest with 0:02 left. The user is typing in the reps field of set 2 and has typed 1
            val clock = SetClock(RestNow.AT)
            openApp(api(), clock)
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)
            assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
            fill(squat, 2, "1", null)
            moveClock(clock, 178.seconds)
            waitForTimeLeft("0:02")
            assertTrue(hasCursor(squat.reps(2)), "the cursor is in the reps field of set 2")

            // When the rest ends, and the user then types 2
            moveClock(clock, 2.seconds)
            waitForRestOver()
            assertTrue(hasCursor(squat.reps(2)), "the cursor is still in the reps field of set 2 when the rest has ended")
            typeMore(squat.reps(2), "2")

            // Then the cursor stayed in the field, and set 2 has 12 reps
            assertTrue(hasCursor(squat.reps(2)), "the cursor stayed in the reps field of set 2")
            assertEquals("12", repsOf(squat, 2), "set 2 has 12 reps")
        }

    // ---- US-4.AC-2 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.restOverOn(screen: String) {
        // Given a current workout with a rest with 0:05 left, and the user on the screen shown
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        openScreen(NavigationTexts.CALENDAR)
        openScreen(screen)
        moveClock(clock, 175.seconds)

        // When the rest ends, and the user then chooses "Rest over"
        val zero = clock.now() + 5.seconds
        moveClock(clock, 5.seconds)
        waitForRestOverButton()

        // Then "Rest over" is shown there and flashes
        val sampled = sampleRest(clock, flashing = { restOverNode() }, steps = 50)
        assertFlashWithinLimits(sampled.flashing, start = zero)
        assertTrue(shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is shown on $screen")

        // Choosing it opens the workout
        chooseRestOver()
        assertSetShown(squat, 2)
        assertTrue(shown(RestTexts.REST_OVER), "the workout shows \"${RestTexts.REST_OVER}\"")
    }

    @Test
    fun `tst_006_tc_4_2_1 Rest over on Calendar flashes and choosing it opens the workout`() = runComposeUiTest {
        restOverOn(NavigationTexts.CALENDAR)
    }

    @Test
    fun `tst_006_tc_4_2_1 Rest over on PRs flashes and choosing it opens the workout`() = runComposeUiTest {
        restOverOn(NavigationTexts.PRS)
    }

    @Test
    fun `tst_006_tc_4_2_1 Rest over on Profile flashes and choosing it opens the workout`() = runComposeUiTest {
        restOverOn(NavigationTexts.PROFILE)
    }

    // ---- US-4.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_4_3_1 on a device set to reduce motion nothing flashes, Rest over is shown and a phone vibrates once`() =
        runComposeUiTest {
            withReducedMotion {
                // Given a device set to reduce motion, and a rest with 0:01 left on screen
                val clock = SetClock(RestNow.AT)
                val app = openApp(api(), clock)
                restWithTimeLeft(clock, left = "0:01")

                // When the rest ends
                moveClock(clock, 1.seconds)
                waitForRestOver()

                // Then nothing flashes; "Rest over" is shown, and a phone vibrates once
                val sampled = sampleRest(clock, flashing = { restOverNode() }, steps = 50)
                assertNoFlash(sampled.flashing)
                assertTrue(shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is shown")
                assertEquals(1, app.alert.vibrations, "the phone vibrated once")
            }
        }

    // ---- US-4.AC-4 -------------------------------------------------------------------------------------------------------------

    private val timeShape = Regex("""\d+:\d{2}""")

    /** What the screen reader is given on its own now: the text of the live regions of the accessibility tree. */
    private fun ComposeUiTest.givenToScreenReader() = liveRegions().map { it.text }.filter {
        timeShape.containsMatchIn(it) ||
            it.contains("Rest")
    }

    @Test
    fun `tst_006_tc_4_4_1 a screen reader is given nothing while the rest counts down and Rest over once at the end`() = runComposeUiTest {
        // Given a user with a screen reader, and a rest with 0:03 left on screen
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        restWithTimeLeft(clock, left = "0:03")

        // When the rest counts down and ends, without the user moving to it
        // Then the screen reader is given nothing to read while it counts down, and the time left can be reached and read by moving to it
        listOf("0:03", "0:02", "0:01").forEachIndexed { n, left ->
            assertEquals(left, restTimeLeft(), "the time left, read by moving to the row: $left")
            assertEquals(emptyList(), givenToScreenReader(), "the screen reader is given nothing at $left")
            moveClock(clock, 1.seconds)
            if (n < 2) waitForTimeLeft(listOf("0:03", "0:02", "0:01")[n + 1])
        }
        waitForRestOver()

        // and "Rest over" once at the end
        val announced = liveRegions().filter { it.text.contains(RestTexts.REST_OVER) }
        assertEquals(1, announced.size, "\"${RestTexts.REST_OVER}\" is given to the screen reader once")
        assertEquals(LiveRegionMode.Assertive, announced.single().mode, "\"${RestTexts.REST_OVER}\" is announced as an alert")
        assertTrue(givenToScreenReader().none { timeShape.containsMatchIn(it) }, "no time is given to the screen reader")
        moveClock(clock, 5.seconds)
        assertEquals(1, liveRegions().count { it.text.contains(RestTexts.REST_OVER) }, "it is still given once, not again")
    }

    // ---- US-4.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_4_5_1 finishing set 2 with 5 x 105 takes Rest over away and shows a rest of 3-00`() = runComposeUiTest {
        // Given a current workout with the rest timer on, Back Squat with a rest time of 3:00 and "Rest over" shown after set 1
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        moveClock(clock, 180.seconds)
        waitForRestOver()

        // When the user finishes set 2 with 5 × 105
        finishSet(squat, 2, reps = "5", weight = "105")

        // Then "Rest over" goes, and a rest of 3:00 is shown
        waitForTimeLeft("3:00")
        assertEquals("3:00", restTimeLeft(), "a rest of 3:00 is shown")
        assertTrue(!shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is gone")
    }
}

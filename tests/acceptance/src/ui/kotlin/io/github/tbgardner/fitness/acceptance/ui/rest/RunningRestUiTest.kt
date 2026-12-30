@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestRowTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestAlertGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestGoneFor
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestRowButtonAtLeast48dp
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestRowButtonsVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetColumnsVisible
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertTimeLeftVisible
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.restRowButtonEnabled
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeOf
import io.github.tbgardner.fitness.acceptance.ui.support.scrollWorkoutToEnd
import io.github.tbgardner.fitness.acceptance.ui.support.scrollWorkoutToMiddle
import io.github.tbgardner.fitness.acceptance.ui.support.scrollWorkoutToTop
import io.github.tbgardner.fitness.acceptance.ui.support.secondsOf
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWithAnyLayout
import io.github.tbgardner.fitness.acceptance.ui.support.tapRestRow
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestOver
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.acceptance.ui.support.workoutScrollOffsets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * See and change the running rest (CP-006/US-3; TST-006 TC-3.1.1 to TC-3.6.1, level ui), on the shared screens with a faked API that
 * keeps rest settings per account, a set clock (2026-12-28 18:00, UTC+2), a faked rest alert and in-memory stores that outlive the
 * app's composition. The buttons are found by the labels of ARCH-006 §3.2: "Skip", "Restart", "15 seconds less" ("−15 s") and "15
 * seconds more" ("+15 s"). Until the tasks that build the rest row are merged, these tests fail because the behaviour is missing.
 * A case with examples is one test per example row, each with the case ID in its name. The last two tests are not cases: the 48 dp
 * targets of the rest row's buttons (CP-006/NFR-3) and a tap on the next field while the rest starts (ARCH-006 §13).
 */
class RunningRestUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT

    /** The API of a user whose rest timer is on, with [own] rest times (seconds, by exercise id). */
    private fun api(own: Map<String, Int> = emptyMap()) = DraftApi().also { it.rest.seed(account, timerOn = true, own = own) }

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        clock: SetClock = SetClock(RestNow.AT),
        widthDp: Int? = null,
        heightDp: Int? = null,
    ): RestartableApp {
        val app = RestartableApp(this, widthDp = widthDp, heightDp = heightDp)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** A current workout with [sets] sets of Back Squat; set 1 is finished at 18:00:00 and starts a rest, whose time left is [left]. */
    private fun ComposeUiTest.restWithTimeLeft(clock: SetClock, total: String, left: String, sets: Int = 2) {
        startWorkoutWith(squat, sets)
        finishSet(squat, 1)
        assertEquals(total, waitForRestTimeLeft(), "the rest of set 1 starts at $total")
        val elapsed = secondsOf(total) - secondsOf(left)
        if (elapsed > 0) moveClock(clock, elapsed.seconds)
        waitForTimeLeft(left)
    }

    // ---- US-3.AC-1 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.timeLeftAtEveryPosition(widthDp: Int, heightDp: Int) {
        // Given a current workout with the rest timer on, five finished sets of Back Squat and a rest that starts at 2:00, in the window shown
        val api = api(own = mapOf("back-squat" to 120))
        val clock = SetClock(RestNow.AT)
        openApp(api, clock, widthDp, heightDp)
        startWorkoutWithAnyLayout(squat)
        (2..5).forEach { addSet(squat.name) }
        assertSetShown(squat, 5)
        (1..5).forEach { finishSet(squat, it) }
        assertEquals("2:00", waitForRestTimeLeft(), "the rest of set 5 starts at 2:00")

        // When the user scrolls to the top, to the middle and to the end of the workout, one second apart
        // Then at each position the time left is one second lower than before, with the four buttons, and the set rows keep their columns
        var before = secondsOf("2:00")
        val offsets = mutableListOf<List<Float>>()
        listOf<ComposeUiTest.() -> Unit>(
            { scrollWorkoutToTop() },
            { scrollWorkoutToMiddle() },
            { scrollWorkoutToEnd() },
        ).forEachIndexed { position, scroll ->
            moveClock(clock, 1.seconds)
            scroll()
            val left = assertTimeLeftVisible()
            assertEquals(before - 1, secondsOf(left), "position ${position + 1}: the time left is one second lower than before ($left)")
            assertRestRowButtonsVisible()
            val rowsInView = assertSetColumnsVisible(squat, sets = 5)
            // At the very top of a small phone the date, the "Rest timer" card and the exercise's header can fill the view.
            if (position > 0) assertTrue(rowsInView > 0, "position ${position + 1}: at least one set row is in view")
            before = secondsOf(left)
            offsets += workoutScrollOffsets()
        }
        // The three positions are three places: a list that scrolls is at its top, in between and at its end
        val (top, middle, end) = offsets
        end.indices.filter { end[it] > top[it] }.forEach { i ->
            assertTrue(
                top[i] < middle[i] && middle[i] < end[i],
                "list $i is at its top, in the middle and at its end: ${top[i]}, ${middle[i]}, ${end[i]}",
            )
        }
    }

    @Test
    fun `tst_006_tc_3_1_1 the time left and the four buttons stay visible at every scroll position in a window of 360 x 640 dp`() =
        runComposeUiTest { timeLeftAtEveryPosition(WindowWidth.NARROW, 640) }

    @Test
    fun `tst_006_tc_3_1_1 the time left and the four buttons stay visible at every scroll position in a window of 1280 x 800 dp`() =
        runComposeUiTest { timeLeftAtEveryPosition(WindowWidth.WIDER, WindowHeight.WIDE) }

    @Test
    fun `tst_006_tc_3_1_2 entering 5 x 105 in set 2 while the rest runs keeps the time left visible`() = runComposeUiTest {
        // Given a current workout with the rest timer on and a rest with 2:00 left
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        restWithTimeLeft(clock, total = "3:00", left = "2:00")

        // When the user enters 5 × 105 in set 2 while the rest runs
        fill(squat, 2, "5", null)
        assertEquals("2:00", assertTimeLeftVisible(), "the time left is visible after the reps are typed")
        fill(squat, 2, null, "105")

        // Then set 2 holds 5 × 105 as typed, and the time left stayed visible while they typed
        assertEquals("5", repsOf(squat, 2), "set 2 holds 5 reps")
        assertEquals("105", weightOf(squat, 2), "set 2 holds 105 kg")
        assertEquals("2:00", assertTimeLeftVisible(), "the time left is visible after the weight is typed")
    }

    // ---- US-3.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_3_2_1 skip ends the rest with 1-20 left at once, with no flash, no Rest over and no rest alert`() = runComposeUiTest {
        // Given a current workout with the rest timer on and a rest with 1:20 left
        val clock = SetClock(RestNow.AT)
        val app = openApp(api(), clock)
        restWithTimeLeft(clock, total = "3:00", left = "1:20")

        // When the user chooses "Skip" and waits 2 minutes
        tapRestRow(RestRowTexts.SKIP)

        // Then the countdown goes at once; there is no flash, no "Rest over" and no rest alert
        assertNull(restTimeLeft(), "the countdown went at once")
        assertRestGoneFor(clock, steps = 8)
        assertRestAlertGone(app.alert, clock.now())
    }

    // ---- US-3.AC-3 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.restartFrom(over: Boolean) {
        // Given a current workout with the rest timer on and Back Squat with a rest time of 3:00. Its rest is as shown
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        if (over) {
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)
            assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
            moveClock(clock, 200.seconds)
            waitForRestOver()
        } else {
            restWithTimeLeft(clock, total = "3:00", left = "1:20")
        }

        // When the user chooses "Restart"
        tapRestRow(RestRowTexts.RESTART)

        // Then a rest of 3:00 starts
        waitForTimeLeft("3:00")
        assertEquals("3:00", restTimeLeft(), "a rest of 3:00 runs")
        assertTrue(!shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is gone")
    }

    @Test
    fun `tst_006_tc_3_3_1 restart with 1-20 left starts a rest of 3-00`() = runComposeUiTest { restartFrom(over = false) }

    @Test
    fun `tst_006_tc_3_3_1 restart when the rest is over starts a rest of 3-00`() = runComposeUiTest { restartFrom(over = true) }

    // ---- US-3.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_3_4_1 plus 15 s gives 1-35 and changes neither the next rest of 3-00 nor the rest time next to Back Squat`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on and Back Squat with a rest time of 3:00. Its rest has 1:20 left
            val clock = SetClock(RestNow.AT)
            openApp(api(), clock)
            restWithTimeLeft(clock, total = "3:00", left = "1:20", sets = 2)

            // When the user chooses "+15 s", and after that finishes the next set of Back Squat
            tapRestRow(RestRowTexts.MORE)
            waitForTimeLeft("1:35")
            assertEquals("1:35", restTimeLeft(), "the first rest has 1:35 left")
            finishSet(squat, 2)

            // Then the next rest is 3:00, and the rest time next to Back Squat still says 3:00
            assertEquals("3:00", waitForRestTimeLeft(), "the next rest is 3:00")
            assertEquals("3:00", restTimeOf(squat.name), "the rest time next to Back Squat")
        }

    @Test
    fun `tst_006_tc_3_4_2 minus 15 s with 1-20 left gives 1-05`() = runComposeUiTest {
        // Given a current workout with the rest timer on and a rest with 1:20 left
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        restWithTimeLeft(clock, total = "3:00", left = "1:20")

        // When the user chooses "−15 s"
        tapRestRow(RestRowTexts.LESS)

        // Then the rest has 1:05 left
        waitForTimeLeft("1:05")
        assertEquals("1:05", restTimeLeft(), "the rest has 1:05 left")
    }

    private suspend fun ComposeUiTest.plusFifteenWith(left: String, enabled: Boolean) {
        // Given a current workout with the rest timer on and Back Squat with an own rest time of 10:00. Its rest has the time left shown
        val clock = SetClock(RestNow.AT)
        openApp(api(own = mapOf("back-squat" to 600)), clock)
        restWithTimeLeft(clock, total = "10:00", left = left)

        // When the user looks at "+15 s", Then it is enabled or disabled, as shown
        assertEquals(
            enabled,
            restRowButtonEnabled(RestRowTexts.MORE),
            "\"+15 s\" is ${if (enabled) "enabled" else "disabled"} with $left left",
        )
        if (enabled) {
            // choosing it gives 10:00
            tapRestRow(RestRowTexts.MORE)
            waitForTimeLeft("10:00")
            assertEquals("10:00", restTimeLeft(), "choosing \"+15 s\" gives 10:00")
        }
    }

    @Test
    fun `tc_3_4_3 plus 15 s is enabled with 9-45 left and gives 10-00`() = runComposeUiTest {
        plusFifteenWith("9:45", enabled = true)
    }

    @Test
    fun `tc_3_4_3 plus 15 s is disabled with 9-46 left`() = runComposeUiTest { plusFifteenWith("9:46", enabled = false) }

    // ---- US-3.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_3_5_1 minus 15 s with 0-10 left ends the rest as skip does, without a flash, Rest over or a rest alert`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on and a rest with 0:10 left
            val clock = SetClock(RestNow.AT)
            val app = openApp(api(), clock)
            restWithTimeLeft(clock, total = "3:00", left = "0:10")

            // When the user chooses "−15 s" and waits 1 minute
            tapRestRow(RestRowTexts.LESS)

            // Then the rest ends as with "Skip": the countdown goes, without a flash, "Rest over" or a rest alert
            assertNull(restTimeLeft(), "the countdown went at once")
            assertRestGoneFor(clock, steps = 4)
            assertRestAlertGone(app.alert, clock.now())
        }

    // ---- US-3.AC-6 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.reopenAfter(after: Duration, left: String?) {
        // Given a rest of 3:00 in a current workout. The user closes the app 30 seconds after it started
        val api = api()
        val clock = SetClock(RestNow.AT)
        val app = openApp(api, clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        moveClock(clock, 30.seconds)
        app.close()

        // When they open the app and the workout again after the time shown
        moveClock(clock, after)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then the rest is shown as in the table
        if (left != null) {
            waitForTimeLeft(left)
            assertEquals(left, restTimeLeft(), "the rest is running with $left left")
        } else {
            waitForRestOver()
            assertNull(restTimeLeft(), "no time is left")
        }
    }

    @Test
    fun `tst_006_tc_3_6_1 opening the workout again after 1 minute shows the rest running with 1-30 left`() =
        runComposeUiTest { reopenAfter(1.minutes, "1:30") }

    @Test
    fun `tst_006_tc_3_6_1 opening the workout again after 3 minutes shows Rest over`() = runComposeUiTest { reopenAfter(3.minutes, null) }

    // ---- Not cases: CP-006/NFR-3 and ARCH-006 §13 -----------------------------------------------------------------------------------

    @Test
    fun `tst_006_nfr_3 the four buttons of the rest row are at least 48 dp high and wide`() = runComposeUiTest {
        // Given a current workout with the rest timer on and a rest running
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        restWithTimeLeft(clock, total = "3:00", left = "2:00")

        // Then each button of the rest row is at least 48 dp high and wide
        RestRowTexts.ALL.forEach { assertRestRowButtonAtLeast48dp(it) }
    }

    @Test
    fun `tst_006_arch_13 a tap on the next field while the rest starts reaches that field`() = runComposeUiTest {
        // Given a current workout with the rest timer on, set 1 of Back Squat typed as 5 × 100 and the cursor in its weight field
        val clock = SetClock(RestNow.AT)
        openApp(api(), clock)
        startWorkoutWith(squat, sets = 2)
        fill(squat, 1, "5", "100")

        // When the user taps the reps field of set 2: leaving the weight field finishes set 1 and starts the rest
        onNode(hasSetTextAction() and (hasText(squat.reps(2)) or hasContentDescription(squat.reps(2)))).performClick()
        waitForIdle()

        // Then the rest runs, and the tap reached the reps field of set 2: it has the cursor, and the weight of set 1 is as typed
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 started")
        val reps2 = onNode(hasSetTextAction() and (hasText(squat.reps(2)) or hasContentDescription(squat.reps(2))))
        assertEquals(true, reps2.fetchSemanticsNode().config[SemanticsProperties.Focused], "the reps field of set 2 has the cursor")
        assertEquals("100", weightOf(squat, 1), "the weight of set 1 is as typed")
        assertEquals("", repsOf(squat, 2), "nothing was typed into set 2")
    }
}

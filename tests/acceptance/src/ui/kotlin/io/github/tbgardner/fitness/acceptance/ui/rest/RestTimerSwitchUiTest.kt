@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.buttonCount
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWeight
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.liveRegions
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openSavedWorkoutOf
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.replaceValue
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.restTimerIsOn
import io.github.tbgardner.fitness.acceptance.ui.support.restTimerOffered
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedBackSquat
import io.github.tbgardner.fitness.acceptance.ui.support.setTimesOf
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.turnRestTimer
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimer
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.app.rest.RestAlertState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Turn the rest timer on or off (CP-006/US-1; TST-006 TC-1.1.1 to TC-1.6.1, level ui), on the shared screens with a faked API that
 * keeps rest settings per account, a set clock (2026-12-28 18:00, UTC+2), a faked rest alert and in-memory stores that outlive the
 * app's composition. The words are those of ARCH-006 §3.2. The implementing tasks of PLAN-006 build the rest timer; until they are
 * merged these tests fail because the behaviour is missing. "No rest alert" is asserted as nothing scheduled.
 */
class RestTimerSwitchUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        clock: SetClock = SetClock(RestNow.AT),
        app: RestartableApp = RestartableApp(this),
    ): RestartableApp {
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    private fun web() = Device(alert = FakeRestAlert(RestAlertState.NotAvailable))

    private fun apiWithTimer(on: Boolean) = DraftApi().also { it.rest.seed(account, timerOn = on) }

    /** No rest is shown for the next [steps] steps of 15 seconds: nothing is drawn, so nothing flashes. */
    private fun ComposeUiTest.assertNoRestFor(clock: SetClock, steps: Int) {
        repeat(steps) {
            assertNoRestShown()
            assertTrue(liveRegions().none { it.text.contains(RestTexts.REST_OVER) }, "\"${RestTexts.REST_OVER}\" is not announced")
            moveClock(clock, 15.seconds)
        }
        assertNoRestShown()
    }

    @Test
    fun `tst_006_tc_1_1_1 a user who never turned the rest timer on sees it off, can turn it on, and no rest starts`() = runComposeUiTest {
        // Given a user who has never turned the rest timer on, with an empty new workout open
        val api = DraftApi()
        val app = openApp(api)
        startNewWorkout()

        // When they add Back Squat, enter 5 × 100 and leave the weight field
        startWorkoutWithoutNew()
        fill(squat, 1, "5", "100")
        leaveWeight(squat, 1)

        // Then the rest timer was shown as off and could be turned on; no rest starts
        assertTrue(restTimerOffered(), "the rest timer is offered")
        assertEquals(false, restTimerIsOn(), "the rest timer is shown as off")
        assertNull(restTimeLeft(), "no rest row is shown")
        assertNoRestAlert(app.alert)
        turnRestTimer(true)
        assertEquals(true, restTimerIsOn(), "the rest timer could be turned on")
        assertNoRestShown()
        assertNoRestAlert(app.alert)
    }

    /** In the new workout that is open: adds Back Squat and its first set. */
    private fun ComposeUiTest.startWorkoutWithoutNew() {
        addExercise(squat.name)
        if (!hasSet(squat, 1)) addSet(squat.name)
        assertSetShown(squat, 1)
    }

    // One run per row of the case's examples (a run of runComposeUiTest inside a loop would not be waited for in the browser).
    private suspend fun ComposeUiTest.rememberedOn(onTheWeb: Boolean) {
        // Given a user who turned the rest timer on in a workout on their phone and saved it
        val api = DraftApi()
        val app = openApp(api)
        startWorkoutWith(squat, sets = 1)
        fill(squat, 1, "5", "100")
        turnRestTimer(true)
        saveWorkout()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)

        // When they open their next new workout on the device shown
        if (onTheWeb) {
            app.close()
            app.switchTo(web())
            openApp(api, app = app)
        }
        startNewWorkout()

        // Then the rest timer is on
        waitForRestTimer(true)
        assertEquals(true, restTimerIsOn(), "the rest timer is on")
    }

    @Test
    fun `tst_006_tc_1_2_1 a rest timer turned on and saved on the phone is on in the next new workout on the same phone`() =
        runComposeUiTest { rememberedOn(onTheWeb = false) }

    @Test
    fun `tst_006_tc_1_2_1 a rest timer turned on and saved on the phone is on in the next new workout on the web app, same account`() =
        runComposeUiTest { rememberedOn(onTheWeb = true) }

    @Test
    fun `tst_006_tc_1_2_2 a rest timer turned off in the web app is off in the next new workout on the phone`() = runComposeUiTest {
        // Given a user whose rest timer is on, with a new workout open in the web app
        val api = apiWithTimer(true)
        val app = RestartableApp(this)
        app.switchTo(web())
        openApp(api, app = app)
        startWorkoutWith(squat, sets = 1)
        waitForRestTimer(true)

        // When they turn it off there, save the workout and open the next new workout on their phone
        turnRestTimer(false)
        fill(squat, 1, "5", "100")
        saveWorkout()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        app.close()
        app.switchTo(Device())
        openApp(api, app = app)
        startNewWorkout()

        // Then the rest timer is off
        waitForRestTimer(false)
        assertEquals(false, restTimerIsOn(), "the rest timer is off")
    }

    @Test
    fun `tst_006_tc_1_2_3 a rest timer turned on in a workout with nothing entered is remembered and leaves no unfinished workout`() =
        runComposeUiTest {
            // Given a user whose rest timer is off, with a new workout open in which nothing is entered
            val api = apiWithTimer(false)
            openApp(api)
            startNewWorkout()
            waitForRestTimer(false)

            // When they turn the rest timer on, leave the workout for the calendar and open a new workout
            turnRestTimer(true)
            leaveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
            val continueButtons = buttonCount(UnfinishedTexts.CONTINUE_WORKOUT)
            pressStart(UnfinishedTexts.LOG_WORKOUT)

            // Then the calendar said "Log workout", not "Continue workout"; in the new workout the rest timer is on
            assertEquals(0, continueButtons, "the calendar did not say \"${UnfinishedTexts.CONTINUE_WORKOUT}\"")
            waitForRestTimer(true)
            assertEquals(true, restTimerIsOn(), "the rest timer is on")
        }

    private suspend fun ComposeUiTest.noRestIn(savedWorkout: Boolean) {
        // Given a user whose rest timer was on in their last workout. Now is 2026-12-28 18:00
        val api = apiWithTimer(true)
        api.workouts += savedBackSquat("saved-1", "2026-12-26", "18:00", 5, 100.0)
        val app = openApp(api)

        // When they open the workout shown, enter 5 × 100 for a set of Back Squat, leave the field and save
        val set: Int
        if (savedWorkout) {
            openSavedWorkoutOf("2026-12-26", "18:00")
            waitForField(squat.reps(1))
            addSet(squat.name)
            set = 2
        } else {
            openDay("2026-12-22")
            startWorkoutWith(squat, sets = 1)
            set = 1
        }
        fill(squat, set, "5", "100")
        leaveWeight(squat, set)

        // Then the rest timer is not offered, no rest starts, and the saved set has no set time
        assertEquals(false, restTimerOffered(), "the rest timer is not offered")
        assertNoRestShown()
        assertNoRestAlert(app.alert)
        saveWorkout()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        val saved = if (savedWorkout) api.updated.last().second else api.created.last()
        assertTrue(setTimesOf(saved).isNotEmpty(), "the workout was saved with its sets")
        assertEquals(setTimesOf(saved).map { null }, setTimesOf(saved), "no saved set has a set time")
        assertNoRestAlert(app.alert)
    }

    @Test
    fun `tst_006_tc_1_3_1 the saved workout of 2026-12-26 offers no rest timer and records no set time`() =
        runComposeUiTest { noRestIn(savedWorkout = true) }

    @Test
    fun `tst_006_tc_1_3_1 a new workout from 2026-12-22 on the calendar offers no rest timer and records no set time`() =
        runComposeUiTest { noRestIn(savedWorkout = false) }

    private suspend fun ComposeUiTest.offeredFor(dateTime: String, offered: Boolean) {
        // Given a user whose rest timer is on. Now is 2026-12-28 18:00, and a new workout is open
        val api = apiWithTimer(true)
        openApp(api)
        startNewWorkout()
        waitForRestTimer(true)

        // When they set its date and time as shown
        replaceValue(WorkoutTexts.DATE_TIME, dateTime)

        // Then the rest timer is offered or not, as shown
        assertEquals(offered, restTimerOffered(), "the rest timer ${if (offered) "is" else "is not"} offered for $dateTime")
    }

    @Test
    fun `tst_006_tc_1_3_2 the rest timer is offered for a workout dated 2026-12-28 at 06-00, 12 hours are allowed`() =
        runComposeUiTest { offeredFor("2026-12-28 06:00", offered = true) }

    @Test
    fun `tst_006_tc_1_3_2 the rest timer is not offered for a workout dated 2026-12-28 at 05-59`() =
        runComposeUiTest { offeredFor("2026-12-28 05:59", offered = false) }

    /** From Calendar: a new workout with set 1 of Back Squat 5 × 100 finished now, with the rest timer on: a rest of 3:00 runs. */
    private fun ComposeUiTest.finishSet1WithTimerOn() {
        startWorkoutWith(squat, sets = 1)
        waitForRestTimer(true)
        fill(squat, 1, "5", "100")
        leaveWeight(squat, 1)
        assertEquals("3:00", restTimeLeft(), "the rest of set 1 runs")
    }

    @Test
    fun `tst_006_tc_1_4_1 turning the rest timer off ends the rest without a flash or an alert and keeps the set time`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on, in which set 1 of Back Squat was finished at 18:00:00. Its rest of 3:00 has 1:20 left
            val api = apiWithTimer(true)
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            finishSet1WithTimerOn()
            moveClock(clock, 100.seconds)
            assertEquals("1:20", restTimeLeft(), "1:20 is left")

            // When the user turns the rest timer off, waits 2 minutes and saves the workout
            turnRestTimer(false)
            assertNull(app.alert.scheduled, "no alert is scheduled once the timer is off")
            assertNoRestFor(clock, steps = 8)
            app.alert.showDue(clock.now())
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)

            // Then the rest ended when it was turned off, without a flash and without a rest alert; the saved set 1 has the set time 18:00:00
            assertEquals(emptyList(), app.alert.shown, "no rest alert is shown")
            assertEquals(emptyList(), app.alert.everShown, "no rest alert was ever shown")
            assertEquals(listOf(RestNow.AT), setTimesOf(api.created.last()), "set 1 has the set time 18:00:00")
        }

    /** A current workout with the rest timer off and two finished sets of Back Squat, 5 × 100 and 5 × 105, and an empty set 3. */
    private fun ComposeUiTest.twoFinishedSetsTimerOff() {
        startWorkoutWith(squat, sets = 3)
        waitForRestTimer(false)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        leaveWeight(squat, 2)
    }

    @Test
    fun `tst_006_tc_1_5_1 turning the rest timer on starts no rest, the next finished set starts one and every set has its set time`() =
        runComposeUiTest {
            // Given a current workout with the rest timer off and two finished sets of Back Squat, 5 × 100 and 5 × 105
            val api = apiWithTimer(false)
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            twoFinishedSetsTimerOff()

            // When the user turns the rest timer on, and 1 minute later finishes set 3 with 5 × 110
            turnRestTimer(true)
            assertNoRestShown()
            assertNoRestAlert(app.alert)
            moveClock(clock, 1.minutes)
            fill(squat, 3, "5", "110")
            leaveWeight(squat, 3)

            // Then no rest starts when the timer is turned on; one of 3:00 starts at set 3
            assertEquals("3:00", restTimeLeft(), "a rest of 3:00 starts at set 3")
            assertEquals(1, app.alert.scheduleCalls.size, "one rest alert was scheduled, for the rest of set 3")
            assertEquals(clock.now() + 180.seconds, app.alert.scheduled?.endsAt, "the alert is for 3:00 after set 3")

            // When the workout is saved, every set has the time at which it was finished
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
            assertEquals(
                listOf(RestNow.AT, RestNow.AT, RestNow.AT + 1.minutes),
                setTimesOf(api.created.last()),
                "every set has the time at which it was finished",
            )
        }

    @Test
    fun `tst_006_tc_1_5_2 correcting set 1 after turning the rest timer on starts no rest and keeps its set time`() =
        runComposeUiTest {
            // Given the workout of TC-1.5.1 with the rest timer just turned on and set 3 still empty
            val api = apiWithTimer(false)
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            twoFinishedSetsTimerOff()
            turnRestTimer(true)

            // When 1 minute later the user corrects set 1 to 5 × 102.5 and leaves the field
            moveClock(clock, 1.minutes)
            fill(squat, 1, "5", "102.5")
            leaveWeight(squat, 1)

            // Then no rest starts and set 1 keeps the set time 18:00:00
            assertNoRestShown()
            assertNoRestAlert(app.alert)
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
            assertEquals(RestNow.AT, setTimesOf(api.created.last()).first(), "set 1 keeps the set time 18:00:00")
        }

    @Test
    fun `tst_006_tc_1_5_3 sets finished with the rest timer off start no rest and are saved with their set times`() =
        runComposeUiTest {
            // Given a current workout with the rest timer off and two empty sets of Back Squat
            val api = apiWithTimer(false)
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            startWorkoutWith(squat, sets = 2)
            waitForRestTimer(false)

            // When the user finishes set 1 at 18:00:00 and set 2 at 18:03:20, and saves the workout
            fill(squat, 1, "5", "100")
            leaveWeight(squat, 1)
            assertNoRestShown()
            moveClock(clock, 200.seconds)
            fill(squat, 2, "5", "105")
            leaveWeight(squat, 2)

            // Then no rest starts, and the saved sets have the set times 18:00:00 and 18:03:20
            assertNoRestShown()
            assertNoRestAlert(app.alert)
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
            assertEquals(listOf(RestNow.AT, RestNow.AT + 200.seconds), setTimesOf(api.created.last()), "the set times")
        }

    @Test
    fun `tst_006_tc_1_6_1 changing the date to two days back ends the rest at once and saves the workout without set times`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on of 2026-12-28 18:00, with two finished sets that have set times and a rest running
            val api = apiWithTimer(true)
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            startWorkoutWith(squat, sets = 2)
            waitForRestTimer(true)
            fill(squat, 1, "5", "100")
            leaveWeight(squat, 1)
            moveClock(clock, 30.seconds)
            fill(squat, 2, "5", "105")
            leaveWeight(squat, 2)
            assertEquals("3:00", restTimeLeft(), "a rest is running")

            // When the user changes the date to 2026-12-26 18:00 and saves the workout
            replaceValue(WorkoutTexts.DATE_TIME, "2026-12-26 18:00")

            // Then the rest ends when the date is changed, without a flash or a rest alert
            assertNoRestFor(clock, steps = 4)
            assertNull(app.alert.scheduled, "no alert is scheduled once the date is changed")
            app.alert.showDue(clock.now())
            assertEquals(emptyList(), app.alert.everShown, "no rest alert was shown")
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)

            // the workout is saved with both sets and without set times
            assertEquals(listOf(null, null), setTimesOf(api.created.last()), "both sets are saved, without set times")
        }
}

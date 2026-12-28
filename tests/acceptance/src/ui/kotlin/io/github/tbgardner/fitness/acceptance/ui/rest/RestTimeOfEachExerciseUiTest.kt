@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ApiBehaviour
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestTimeTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoErrorShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestTimeOf
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestTimerSwitch
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.changeRestTime
import io.github.tbgardner.fitness.acceptance.ui.support.createAndAddExercise
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.mmss
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressRestTimerSwitch
import io.github.tbgardner.fitness.acceptance.ui.support.replaceValue
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.tapRestTime
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeOf
import io.github.tbgardner.fitness.app.rest.RestAlertState
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The rest time of each exercise (CP-006/US-6; TST-006 TC-6.1.1, TC-6.2.1, TC-6.3.1, TC-6.3.2, TC-6.4.1, TC-6.5.1, TC-6.6.1,
 * TC-6.6.2, TC-6.7.1, TC-6.8.1, TC-6.9.1; level ui), on the shared screens with the API faked: it keeps rest settings per account
 * and the clock is set by the test. The words are those of ARCH-006 §3.2. The tasks that build the rest timer's screens are not
 * merged yet: until then these tests fail because the behaviour is missing. A case with examples is one test per example row,
 * each with the case ID in its name.
 */
class RestTimeOfEachExerciseUiTest {
    private val backSquat = Lift.BACK_SQUAT
    private val latPulldown = Lift(RestExercises.LAT_PULLDOWN)
    private val account = DraftUsers.FIRST_ID

    /** Today for the cases that start a new workout now: a workout dated now is current (CP-006/BR-1). */
    private fun clock() = SetClock()

    private fun api(): DraftApi = DraftApi().also { it.extraExercises += listOf(RestExercises.latPulldown, RestExercises.dumbbellFly) }

    /** Opens the app, logged in as the first user, whose settings are [timerOn] and [own] (own rest times, in seconds, by id). */
    private suspend fun ComposeUiTest.open(
        api: DraftApi,
        clock: SetClock = clock(),
        timerOn: Boolean = true,
        own: Map<String, Int> = emptyMap(),
        app: RestartableApp = RestartableApp(this),
    ): RestartableApp {
        api.rest.seed(account, timerOn = timerOn, own = own)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** Adds [lift] to the workout shown, with its first set on the screen. */
    private fun ComposeUiTest.addLift(lift: Lift) {
        addExercise(lift.name)
        if (!hasSet(lift, 1)) addSet(lift.name)
    }

    /** Starts a new workout and adds [lifts] to it. */
    private fun ComposeUiTest.startWorkoutWithLifts(vararg lifts: Lift) {
        startNewWorkout()
        lifts.forEach { addLift(it) }
    }

    // ---- US-6.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_1_1 the predefined rest times of Back Squat, Lat Pulldown and Dumbbell Fly are 3-00, 2-00 and 1-00`() =
        runComposeUiTest {
            // Given a user without own rest times, in a current workout with the rest timer on
            open(api())
            startNewWorkout()
            assertRestTimerSwitch(true)

            // When they add Back Squat, Lat Pulldown and Dumbbell Fly
            addExercise(FakeExercises.BACK_SQUAT)
            addExercise(RestExercises.LAT_PULLDOWN)
            addExercise(RestExercises.DUMBBELL_FLY)

            // Then the rest times next to them are 3:00, 2:00 and 1:00
            assertEquals("3:00", waitForRestTimeOf(FakeExercises.BACK_SQUAT), "the rest time next to Back Squat")
            assertEquals("2:00", waitForRestTimeOf(RestExercises.LAT_PULLDOWN), "the rest time next to Lat Pulldown")
            assertEquals("1:00", waitForRestTimeOf(RestExercises.DUMBBELL_FLY), "the rest time next to Dumbbell Fly")
        }

    // ---- US-6.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_2_1 a custom exercise made before this change has 1-00 - Sled Push`() = runComposeUiTest {
        // Given the custom exercise "Sled Push", made before this change, and a current workout with the rest timer on
        val api = api().also { it.extraExercises += RestExercises.custom("custom-sled-push", "Sled Push") }
        open(api)
        startNewWorkout()

        // When the user adds it to the workout
        addExercise("Sled Push")

        // Then its rest time is 1:00
        assertEquals("1:00", waitForRestTimeOf("Sled Push"), "the rest time next to Sled Push")
    }

    @Test
    fun `tst_006_tc_6_2_1 a custom exercise just made from this workout has 1-00 - Sled Pull`() = runComposeUiTest {
        // Given the custom exercise "Sled Pull", just made from this workout, and a current workout with the rest timer on
        open(api())
        startNewWorkout()

        // When the user adds it to the workout
        createAndAddExercise("Sled Pull")

        // Then its rest time is 1:00
        assertEquals("1:00", waitForRestTimeOf("Sled Pull"), "the rest time next to Sled Pull")
    }

    // ---- US-6.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_3_1 a rest time changed next to Back Squat is kept for the next workout, and no other changes`() = runComposeUiTest {
        // Given a user with the predefined rest times and Back Squat and Lat Pulldown in a current workout with the rest timer on
        open(api())
        startWorkoutWithLifts(backSquat, latPulldown)
        assertEquals("3:00", waitForRestTimeOf(backSquat.name))
        assertEquals("2:00", waitForRestTimeOf(latPulldown.name))

        // When they change the rest time next to Back Squat from 3:00 to 2:00, save the workout and add both exercises to a new workout
        changeRestTime(backSquat.name, from = 180, to = 120)
        finishSet(backSquat, 1)
        finishSet(latPulldown, 1)
        saveWorkout()
        assertCalendarShown()
        startWorkoutWithLifts(backSquat, latPulldown)

        // Then Back Squat has 2:00 and Lat Pulldown has 2:00 as before
        assertEquals("2:00", waitForRestTimeOf(backSquat.name), "the rest time next to Back Squat")
        assertEquals("2:00", waitForRestTimeOf(latPulldown.name), "the rest time next to Lat Pulldown")
        // and a finished set of Back Squat starts a rest of 2:00
        finishSet(backSquat, 1)
        assertEquals("2:00", waitForRestTimeLeft(), "the rest that a finished set of Back Squat starts")
    }

    @Test
    fun `tst_006_tc_6_3_2 a time set by hand is their own also when it equals the predefined one`() = runComposeUiTest {
        // Given a user who changed Back Squat from 3:00 to 2:45 and then back to 3:00
        val api = api()
        val clock = clock()
        val app = open(api, clock)
        startWorkoutWithLifts(backSquat)
        tapRestTime(backSquat.name, RestTimeTexts.LESS)
        assertEquals("2:45", restTimeOf(backSquat.name), "the rest time after one step less")
        tapRestTime(backSquat.name, RestTimeTexts.MORE)
        assertEquals("3:00", restTimeOf(backSquat.name), "the rest time after one step more")
        finishSet(backSquat, 1)
        saveWorkout()
        assertCalendarShown()

        // When the predefined rest time of Back Squat becomes 2:30 on the server, and they open the app again
        app.close()
        api.rest.setPredefined("back-squat", 150)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        startWorkoutWithLifts(backSquat)

        // Then Back Squat has 3:00
        assertEquals("3:00", waitForRestTimeOf(backSquat.name), "the rest time next to Back Squat")
    }

    // ---- US-6.AC-4 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.assertChangeOnPhoneIsOnDevice(device: Device) {
        // Given a user who changed Back Squat to 2:00 on their phone
        val api = api()
        val clock = clock()
        val app = open(api, clock)
        startWorkoutWithLifts(backSquat)
        changeRestTime(backSquat.name, from = 180, to = 120)

        // When they add Back Squat to a new workout on the device shown, with the same account
        app.close()
        app.switchTo(device)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        startWorkoutWithLifts(backSquat)

        // Then its rest time is 2:00
        assertEquals("2:00", waitForRestTimeOf(backSquat.name), "the rest time next to Back Squat")
    }

    @Test
    fun `tst_006_tc_6_4_1 a rest time changed on the phone is kept on the web app`() = runComposeUiTest {
        assertChangeOnPhoneIsOnDevice(Device(alert = FakeRestAlert(RestAlertState.NotAvailable)))
    }

    @Test
    fun `tst_006_tc_6_4_1 a rest time changed on the phone is kept on a second phone`() = runComposeUiTest {
        assertChangeOnPhoneIsOnDevice(Device(alert = FakeRestAlert(RestAlertState.Allowed)))
    }

    // ---- US-6.AC-5 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.assertStep(restTime: Int, button: String, expected: Int) {
        // Given a current workout with the rest timer on and an exercise with the rest time shown
        open(api(), own = mapOf("back-squat" to restTime))
        startWorkoutWithLifts(backSquat)
        assertEquals(mmss(restTime), waitForRestTimeOf(backSquat.name), "the rest time shown before the change")

        // When the user changes it in the direction shown
        tapRestTime(backSquat.name, button)

        // Then the rest time is as shown
        assertEquals(mmss(expected), restTimeOf(backSquat.name), "the rest time after the change")
    }

    @Test
    fun `tst_006_tc_6_5_1 0-15 more is 0-30`() = runComposeUiTest { assertStep(15, RestTimeTexts.MORE, 30) }

    @Test
    fun `tst_006_tc_6_5_1 0-15 less is 0-15, it cannot go lower`() = runComposeUiTest { assertStep(15, RestTimeTexts.LESS, 15) }

    @Test
    fun `tst_006_tc_6_5_1 10-00 less is 9-45`() = runComposeUiTest { assertStep(600, RestTimeTexts.LESS, 585) }

    @Test
    fun `tst_006_tc_6_5_1 10-00 more is 10-00, it cannot go higher`() = runComposeUiTest { assertStep(600, RestTimeTexts.MORE, 600) }

    // ---- US-6.AC-6 -------------------------------------------------------------------------------------------------------------

    /** Moves the set clock in steps of 10 s, as long as [done] is false (at most 10 steps), and asserts at each that no error is shown. */
    private suspend fun ComposeUiTest.waitForConnectionUse(clock: SetClock, what: String, done: () -> Boolean) {
        var steps = 0
        while (!done() && steps < 10) {
            moveClock(clock, 10.seconds)
            assertNoErrorShown()
            steps++
        }
        assertEquals(true, done(), what)
    }

    @Test
    fun `tst_006_tc_6_6_1 a rest time changed without a connection counts at once and is kept when it is back`() = runComposeUiTest {
        // Given a phone without a connection, and a current workout with Back Squat and the rest timer on
        val api = api()
        val clock = clock()
        open(api, clock)
        startWorkoutWithLifts(backSquat)
        waitForRestTimeOf(backSquat.name)
        api.behaviour = ApiBehaviour.NoConnection

        // When the user changes Back Squat to 2:00 and finishes a set
        changeRestTime(backSquat.name, from = 180, to = 120)
        assertNoErrorShown()
        finishSet(backSquat, 1)
        assertNoErrorShown()

        // Then the rest is 2:00 and no error is shown at any time
        assertEquals("2:00", waitForRestTimeLeft(), "the rest after the finished set")
        assertNoErrorShown()
        // Later the phone has a connection again, with the app open
        api.behaviour = ApiBehaviour.Succeeds
        waitForConnectionUse(clock, "after the connection is back, the account has 2:00 for Back Squat") {
            api.rest.settings(account).own["back-squat"] == 120
        }
        assertEquals(120, api.rest.settings(account).own["back-squat"], "the account's rest time for Back Squat")
        assertNoErrorShown()
    }

    @Test
    fun `tst_006_tc_6_6_2 the rest timer turned on without a connection is on at once and is kept when it is back`() = runComposeUiTest {
        // Given a phone without a connection, and a new workout with the rest timer off
        val api = api()
        val clock = clock()
        open(api, clock, timerOn = false)
        startNewWorkout()
        assertRestTimerSwitch(false)
        api.behaviour = ApiBehaviour.NoConnection

        // When the user turns the rest timer on
        pressRestTimerSwitch()

        // Then the rest timer is on at once and no error is shown
        assertRestTimerSwitch(true)
        assertNoErrorShown()
        // Later the phone has a connection again, with the app open
        api.behaviour = ApiBehaviour.Succeeds
        waitForConnectionUse(clock, "after the connection is back, the account has the rest timer as on") {
            api.rest.settings(account).timerOn
        }
        assertEquals(true, api.rest.settings(account).timerOn, "the account's rest timer")
        assertRestTimerSwitch(true)
        assertNoErrorShown()
    }

    // ---- US-6.AC-7 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_7_1 a changed predefined time reaches a user without an own one and leaves the own one`() = runComposeUiTest {
        // Given user A with an own rest time of 2:00 for Back Squat, and user B without one; the predefined one is 3:00
        val api = api()
        val clock = clock()
        api.rest.seed(DraftUsers.FIRST_ID, timerOn = true, own = mapOf("back-squat" to 120))
        api.rest.seed(DraftUsers.SECOND_ID, timerOn = true)
        val app = RestartableApp(this)
        val phoneA = app.onDevice
        val phoneB = Device()
        suspend fun session(device: Device, email: String, id: String) {
            app.switchTo(device)
            app.openAndLogIn(DraftUsers.cognito(), api.client(id), email, clock)
        }
        session(phoneA, DraftUsers.FIRST_EMAIL, DraftUsers.FIRST_ID)
        app.close()
        session(phoneB, DraftUsers.SECOND_EMAIL, DraftUsers.SECOND_ID)
        app.close()

        // When the predefined rest time of Back Squat becomes 2:30 on the server, and both open the app again without updating it
        api.rest.setPredefined("back-squat", 150)
        session(phoneA, DraftUsers.FIRST_EMAIL, DraftUsers.FIRST_ID)
        startWorkoutWithLifts(backSquat)
        val forA = waitForRestTimeOf(backSquat.name)
        app.close()
        session(phoneB, DraftUsers.SECOND_EMAIL, DraftUsers.SECOND_ID)
        startWorkoutWithLifts(backSquat)
        val forB = waitForRestTimeOf(backSquat.name)

        // Then user A has 2:00 and user B has 2:30
        assertEquals("2:00", forA, "the rest time of user A")
        assertEquals("2:30", forB, "the rest time of user B")
    }

    // ---- US-6.AC-8 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_8_1 a changed rest time leaves the running rest alone and counts from the next rest`() = runComposeUiTest {
        // Given a current workout with the rest timer on. A rest of Back Squat, rest time 3:00, has 1:20 left
        val clock = clock()
        open(api(), clock)
        startWorkoutWithLifts(backSquat)
        addSet(backSquat.name)
        finishSet(backSquat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest starts with the rest time")
        moveClock(clock, 100.seconds)
        assertEquals("1:20", restTimeLeft(), "the rest has 1:20 left")

        // When the user changes the rest time next to Back Squat to 2:00, and later finishes the next set
        changeRestTime(backSquat.name, from = 180, to = 120)
        // Then the running rest goes on from 1:20
        assertEquals("1:20", restTimeLeft(), "the running rest after the change")
        moveClock(clock, 10.seconds)
        assertEquals("1:10", restTimeLeft(), "the running rest goes on")
        finishSet(backSquat, 2)
        // the next rest is 2:00
        assertEquals("2:00", waitForRestTimeLeft(), "the next rest")
    }

    // ---- US-6.AC-9 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_6_9_1 no rest time is shown in a current workout with the rest timer off`() = runComposeUiTest {
        // Given a user with own rest times, and the workout shown with Back Squat
        open(api(), timerOn = false, own = mapOf("back-squat" to 120))
        startWorkoutWithLifts(backSquat)

        // When it is shown
        // Then no rest time is shown next to Back Squat
        assertNoRestTimeOf(backSquat.name, "2:00", "3:00")
    }

    @Test
    fun `tst_006_tc_6_9_1 no rest time is shown in a saved workout of 2026-12-26`() = runComposeUiTest {
        // Given a user with own rest times, and a saved workout of 2026-12-26 with Back Squat
        val api = api()
        api.workouts += savedWorkout(
            "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e26",
            "2026-12-26T08:00:00+02:00",
            Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
            sets = listOf(SetDto(5, 100.0)),
        )
        open(api, SetClock(Instant.parse("2026-12-28T10:00:00Z")), timerOn = true, own = mapOf("back-squat" to 120))

        // When it is shown
        openDay("2026-12-26")
        openWorkoutAt("08:00")

        // Then no rest time is shown next to Back Squat
        assertShownText(FakeExercises.BACK_SQUAT)
        assertNoRestTimeOf(backSquat.name, "2:00", "3:00")
    }

    @Test
    fun `tst_006_tc_6_9_1 no rest time is shown in a new workout dated 2026-12-22`() = runComposeUiTest {
        // Given a user with own rest times, and a new workout dated 2026-12-22, which is not current on 2026-12-28
        open(api(), SetClock(Instant.parse("2026-12-28T10:00:00Z")), timerOn = true, own = mapOf("back-squat" to 120))
        startWorkoutWithLifts(backSquat)
        replaceValue(WorkoutTexts.DATE_TIME, "2026-12-22 18:00")

        // When it is shown
        // Then no rest time is shown next to Back Squat
        assertNoRestTimeOf(backSquat.name, "2:00", "3:00")
    }
}

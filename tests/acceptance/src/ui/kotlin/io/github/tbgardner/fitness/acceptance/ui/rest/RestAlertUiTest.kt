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
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RequestMark
import io.github.tbgardner.fitness.acceptance.ui.support.RestEndTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertFlashWithinLimits
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertNothingAboutNotifications
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestAlertGone
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.chooseContinueInExplanation
import io.github.tbgardner.fitness.acceptance.ui.support.chooseLink
import io.github.tbgardner.fitness.acceptance.ui.support.explanationShown
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.pressRestTimerSwitch
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.restOverNode
import io.github.tbgardner.fitness.acceptance.ui.support.restTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.sampleRest
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.turnRestTimer
import io.github.tbgardner.fitness.acceptance.ui.support.waitForExplanation
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestOver
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimer
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.waitForTimeLeft
import io.github.tbgardner.fitness.app.rest.RestAlertState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Notice the end of the rest with the phone locked (CP-006/US-5; TST-006 TC-5.1.3, TC-5.2.2, TC-5.3.1, TC-5.3.2, TC-5.3.3, TC-5.4.1 and
 * TC-5.4.2, level ui), and the line for alerts that
 * may be late (ARCH-006 D-3, not a case). The shared screens run with a faked API that keeps rest settings per account, a set clock
 * (2026-12-28 18:00, UTC+2), a faked rest alert that records what is asked, scheduled, shown and cancelled, and in-memory stores that
 * outlive the app's composition. "Closes and opens the app" is a new composition on the same stores; the user "returns to the app" in
 * the same way, and the phone's state is read again then (ARCH-006 D-4). The words are those of ARCH-006 §3.2. Until the implementing
 * tasks of PLAN-006 are merged these tests fail because the behaviour is missing. A case with examples is one test per example row,
 * each with the case ID in its name.
 */
class RestAlertUiTest {
    private val squat = Lift.BACK_SQUAT
    private val fly = Lift(RestExercises.DUMBBELL_FLY)
    private val account = RestNow.ACCOUNT

    private fun api(timerOn: Boolean = true, own: Map<String, Int> = emptyMap()) = DraftApi().also {
        it.rest.seed(account, timerOn = timerOn, own = own)
        it.extraExercises += RestExercises.dumbbellFly
    }

    /** The app on a phone whose notifications are in [state]; the phone's question ends in [answer]. */
    private suspend fun ComposeUiTest.openOnPhone(
        api: DraftApi,
        state: RestAlertState,
        answer: RestAlertState = RestAlertState.Allowed,
        clock: SetClock = SetClock(RestNow.AT),
    ): RestartableApp {
        val app = RestartableApp(this)
        app.switchTo(Device(alert = FakeRestAlert(state, answerToAsk = answer)))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** The user leaves the app and returns to it: it is closed, opened again, and the unfinished workout is continued. */
    private suspend fun ComposeUiTest.returnToWorkout(app: RestartableApp, api: DraftApi, clock: SetClock, lift: Lift) {
        app.close()
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        assertSetShown(lift, 1)
    }

    // ---- US-5.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_5_1_3 a rest of 1-00 that ends with the workout on screen shows Rest over in the app and no rest alert on the phone`() =
        runComposeUiTest {
            // Given a phone with notifications allowed, and a rest of 1:00 in a workout that is on screen the whole time
            val api = api(own = mapOf("back-squat" to 60))
            val clock = SetClock(RestNow.AT)
            val app = openOnPhone(api, RestAlertState.Allowed, clock = clock)
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)
            assertEquals("1:00", waitForRestTimeLeft(), "the rest of set 1 starts at 1:00")
            val mark = RequestMark(api)

            // When the rest ends
            moveClock(clock, 60.seconds)
            waitForRestOver()

            // Then the app shows "Rest over"; the phone shows no rest alert
            assertTrue(shown(RestTexts.REST_OVER), "the app shows \"${RestTexts.REST_OVER}\"")
            assertRestAlertGone(app.alert, clock.now())
            mark.assertNoMoreSince("because of the rest alert")
        }

    // ---- US-5.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_5_2_2 a rest alert that was not tapped is gone when the user opens the app from its icon`() = runComposeUiTest {
        // Given a rest alert that wasn't tapped
        val api = api()
        val clock = SetClock(RestNow.AT)
        val app = openOnPhone(api, RestAlertState.Allowed, clock = clock)
        startWorkoutWith(squat, sets = 2)
        finishSet(squat, 1)
        assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
        app.close()
        clock.advance(181.seconds)
        app.alert.showDue(clock.now())
        assertEquals(1, app.alert.shown.size, "the phone shows the rest alert")

        // When the user opens the app from its icon
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)

        // Then the rest alert is gone
        assertEquals(emptyList(), app.alert.shown, "the rest alert is gone")
    }

    @Test
    fun `tst_006_tc_5_2_2 a rest alert that was not tapped is gone when the user starts the next rest by finishing a set`() =
        runComposeUiTest {
            // Given a rest alert that wasn't tapped
            val api = api()
            val clock = SetClock(RestNow.AT)
            val app = openOnPhone(api, RestAlertState.Allowed, clock = clock)
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)
            assertEquals("3:00", waitForRestTimeLeft(), "the rest of set 1 starts at 3:00")
            clock.advance(181.seconds)
            app.alert.showDue(clock.now())
            assertEquals(1, app.alert.shown.size, "the phone shows the rest alert")
            val mark = RequestMark(api)

            // When the user starts the next rest by finishing a set
            finishSet(squat, 2)
            waitForTimeLeft("3:00")

            // Then the rest alert is gone
            assertEquals(emptyList(), app.alert.shown, "the rest alert is gone")
            mark.assertNoMoreSince("because of the rest alert")
        }

    // ---- US-5.AC-3 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.explainsThenAsks(app: RestartableApp) {
        // Then the app says what the notifications are for, and then the phone asks for permission
        waitForExplanation()
        assertShownText(RestEndTexts.EXPLANATION_TEXT)
        assertEquals(0, app.alert.asked, "the phone has not asked while the app explains")
        chooseContinueInExplanation()
        waitUntil("the phone asks for permission", 5_000) { app.alert.asked == 1 }
        assertEquals(1, app.alert.asked, "the phone asked once")
    }

    @Test
    fun `tst_006_tc_5_3_1 turning the rest timer on in a new workout makes the app explain, and then the phone asks`() = runComposeUiTest {
        // Given a phone on which Fiare has not asked for notifications yet
        val app = openOnPhone(api(timerOn = false), RestAlertState.NotAsked)
        startWorkoutWith(squat, sets = 1)
        assertEquals(0, app.alert.asked, "nothing was asked yet")

        // When the user turns the rest timer on in a new workout
        pressRestTimerSwitch()

        explainsThenAsks(app)
    }

    @Test
    fun `tst_006_tc_5_3_1 opening a new workout in which the rest timer is already on makes the app explain, and then the phone asks`() =
        runComposeUiTest {
            // Given a phone on which Fiare has not asked for notifications yet
            val app = openOnPhone(api(timerOn = true), RestAlertState.NotAsked)
            assertEquals(0, app.alert.asked, "nothing was asked yet")

            // When the user opens a new workout in which the rest timer is already on
            startNewWorkout()

            explainsThenAsks(app)
        }

    @Test
    fun `tst_006_tc_5_3_2 with the rest timer off the app and the phone ask nothing about notifications`() = runComposeUiTest {
        // Given a phone on which Fiare has not asked for notifications yet, and a user whose rest timer is off
        val api = api(timerOn = false)
        val app = RestartableApp(this)
        app.switchTo(Device(alert = FakeRestAlert(RestAlertState.NotAsked)))
        fun assertNothingAsked(step: String) {
            assertNothingAboutNotifications()
            assertEquals(0, app.alert.asked, "the phone asked nothing $step")
        }

        // When the user logs in, opens Calendar, PRs and Profile, opens a new workout, finishes a set and saves the workout
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = SetClock(RestNow.AT))
        assertNothingAsked("after the login")
        listOf(NavigationTexts.CALENDAR, NavigationTexts.PRS, NavigationTexts.PROFILE).forEach {
            openScreen(it)
            assertNothingAsked("on $it")
        }
        openScreen(NavigationTexts.CALENDAR)
        startWorkoutWith(squat, sets = 1)
        assertNothingAsked("in a new workout")
        finishSet(squat, 1)
        assertNothingAsked("after a set")
        saveWorkout()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)

        // Then the app and the phone ask nothing about notifications
        assertNothingAsked("at the end")
        assertNull(app.alert.scheduled, "no rest alert is scheduled")
        assertEquals(emptyList(), app.alert.scheduleCalls, "no rest alert was asked for")
    }

    private suspend fun ComposeUiTest.neverAsksAgain(answer: RestAlertState) {
        // Given a phone on which Fiare has already asked for notifications, with the answer shown
        val app = openOnPhone(api(timerOn = true), answer)
        startWorkoutWith(squat, sets = 1)
        waitForRestTimer(true)
        finishSet(squat, 1)
        assertNothingAskedAgain(app)

        // When the user turns the rest timer off and on again and opens another new workout
        turnRestTimer(false)
        turnRestTimer(true)
        saveWorkout()
        waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        startNewWorkout()
        waitForRestTimer(true)

        // Then the app and the phone don't ask again
        assertNothingAskedAgain(app)
    }

    private fun ComposeUiTest.assertNothingAskedAgain(app: RestartableApp) {
        assertTrue(!explanationShown(), "the app does not explain the notifications again")
        assertEquals(0, app.alert.asked, "the phone does not ask again")
    }

    @Test
    fun `tst_006_tc_5_3_3 after the answer allowed the app and the phone don't ask again`() = runComposeUiTest {
        neverAsksAgain(RestAlertState.Allowed)
    }

    @Test
    fun `tst_006_tc_5_3_3 after the answer refused the app and the phone don't ask again`() = runComposeUiTest {
        neverAsksAgain(RestAlertState.Refused)
    }

    // ---- US-5.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_5_4_1 with notifications refused a line says no alert while closed, the countdown runs and Rest over flashes`() =
        runComposeUiTest {
            // Given a phone on which the user refused notifications
            val api = api()
            val clock = SetClock(RestNow.AT)
            val app = openOnPhone(api, RestAlertState.Refused, clock = clock)

            // When they open a current workout with the rest timer on, finish a set of Dumbbell Fly and wait 1:00 with the app on screen
            startWorkoutWith(fly, sets = 2)
            waitForRestTimer(true)
            finishSet(fly, 1)

            // Then a line says that there is no alert while the app is closed, with a link that opens the phone's settings
            assertShownText(RestEndTexts.REFUSED_LINE)
            assertShownText(RestEndTexts.OPEN_PHONE_SETTINGS)

            // The countdown runs
            assertEquals("1:00", waitForRestTimeLeft(), "the rest of Dumbbell Fly starts at 1:00")
            moveClock(clock, 30.seconds)
            waitForTimeLeft("0:30")
            assertEquals("0:30", restTimeLeft(), "the countdown runs")

            // and "Rest over" is shown and flashes
            val zero = clock.now() + 30.seconds
            moveClock(clock, 30.seconds)
            waitForRestOver()
            val sampled = sampleRest(clock, flashing = { restOverNode() }, steps = 50)
            assertFlashWithinLimits(sampled.flashing, start = zero)
            assertTrue(shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is shown")

            // The link opens the phone's settings
            assertEquals(0, app.alert.settingsOpened, "the settings are not open yet")
            chooseLink(RestEndTexts.OPEN_PHONE_SETTINGS)
            assertEquals(1, app.alert.settingsOpened, "the link opens the phone's settings")
        }

    @Test
    fun `tst_006_tc_5_4_2 the line is gone when the user allows notifications in the phone's settings and returns to the app`() =
        runComposeUiTest {
            // Given the line of TC-5.4.1 is shown
            val api = api()
            val clock = SetClock(RestNow.AT)
            val app = openOnPhone(api, RestAlertState.Refused, clock = clock)
            startWorkoutWith(fly, sets = 2)
            finishSet(fly, 1)
            assertShownText(RestEndTexts.REFUSED_LINE)

            // When the user allows notifications in the phone's settings and returns to the app
            chooseLink(RestEndTexts.OPEN_PHONE_SETTINGS)
            app.alert.state = RestAlertState.Allowed
            returnToWorkout(app, api, clock, fly)

            // Then the line is gone
            assertNotShownText(RestEndTexts.REFUSED_LINE)
            assertNotShownText(RestEndTexts.OPEN_PHONE_SETTINGS)
        }

    // ---- Not a case: ARCH-006 D-3 -----------------------------------------------------------------------------------------------

    @Test
    fun `tst_006 the line for alerts that may be late is shown when the phone may show them late, and goes with the permission`() =
        runComposeUiTest {
            // Given an Android phone with notifications allowed that may show the alert late, and a current workout with the rest timer on
            val api = api()
            val clock = SetClock(RestNow.AT)
            val app = openOnPhone(api, RestAlertState.AllowedMaybeLate, clock = clock)
            startWorkoutWith(squat, sets = 2)
            finishSet(squat, 1)

            // Then a line says the phone may show the alert some minutes late, with a link, and the line of refused notifications is not shown
            assertShownText(RestEndTexts.LATE_LINE)
            assertShownText(RestEndTexts.ALLOW_ON_TIME)
            assertNotShownText(RestEndTexts.REFUSED_LINE)
            assertNotShownText(RestEndTexts.OPEN_PHONE_SETTINGS)

            // The link leads to the phone's settings
            chooseLink(RestEndTexts.ALLOW_ON_TIME)
            assertEquals(1, app.alert.settingsOpened, "the link opens the phone's settings")

            // When the user allows alerts on time and returns to the app, the line is gone
            app.alert.state = RestAlertState.Allowed
            returnToWorkout(app, api, clock, squat)
            assertNotShownText(RestEndTexts.LATE_LINE)
            assertNotShownText(RestEndTexts.ALLOW_ON_TIME)
            assertNotShownText(RestEndTexts.REFUSED_LINE)
        }
}

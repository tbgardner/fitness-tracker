@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.rest

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.DropTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestTexts
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SKIP
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnsavedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertDiscardQuestionShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestAlert
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestFor
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoRestShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.assertScheduledCalls
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.bringAppBack
import io.github.tbgardner.fitness.acceptance.ui.support.chooseLogOut
import io.github.tbgardner.fitness.acceptance.ui.support.closeKeyboard
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.fillAll
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasSet
import io.github.tbgardner.fitness.acceptance.ui.support.leaveReps
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWeight
import io.github.tbgardner.fitness.acceptance.ui.support.markAsDrop
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressDialogButton
import io.github.tbgardner.fitness.acceptance.ui.support.pressInQuestion
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.pressWorkoutButton
import io.github.tbgardner.fitness.acceptance.ui.support.putAppInBackground
import io.github.tbgardner.fitness.acceptance.ui.support.putCursorIn
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.typeKey
import io.github.tbgardner.fitness.acceptance.ui.support.waitForRestTimeLeft
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * The rest starts by itself (CP-006/US-2; TST-006 TC-2.1.1, TC-2.2.1, TC-2.3.1, TC-2.4.1, TC-2.5.1, TC-2.6.1, TC-2.7.1, TC-2.7.2,
 * TC-2.8.1, TC-2.8.2, TC-2.8.3; level ui), on the shared screens with a faked API that keeps rest settings per account, a set clock
 * (2026-12-28 18:00:00, UTC+2), a faked rest alert and a lifecycle the test moves. The words are those of ARCH-006 §3.2. The
 * implementing tasks of PLAN-006 build the rest timer; until they are merged these tests fail because the behaviour is missing. "No
 * rest alert" is asserted as nothing scheduled. A case with examples is one test per example row, each with the case ID in its name.
 */
class RestStartsByItselfUiTest {
    private val squat = Lift.BACK_SQUAT
    private val pullUp = Lift.PULL_UP
    private val lat = Lift(RestExercises.LAT_PULLDOWN)
    private val fly = Lift(RestExercises.DUMBBELL_FLY)
    private val account = RestNow.ACCOUNT

    private fun api(): DraftApi = DraftApi().also {
        it.extraExercises += listOf(RestExercises.latPulldown, RestExercises.dumbbellFly)
        it.rest.seed(account, timerOn = true)
    }

    private suspend fun ComposeUiTest.openApp(api: DraftApi, clock: SetClock): RestartableApp {
        val app = RestartableApp(this)
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** Opens the app with the timer on and a new workout with [lift] and [sets] empty sets (made with "Add set"). */
    private suspend fun ComposeUiTest.workoutWith(lift: Lift, sets: Int = 1): Triple<RestartableApp, SetClock, DraftApi> {
        val api = api()
        val clock = SetClock(RestNow.AT)
        val app = openApp(api, clock)
        startWorkoutWith(lift, sets)
        return Triple(app, clock, api)
    }

    // ---- US-2.AC-1 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.restStartsWhenTheFieldIsLeft(
        sets: Int,
        leave: (RestartableApp) -> Unit,
        backOnWorkout: Boolean = false,
    ) {
        // Given a current workout with the rest timer on and Back Squat, whose rest time is 3:00. Set 1 has 5 reps, and the cursor is in its weight field
        val (app, clock, _) = workoutWith(squat, sets)
        fill(squat, 1, "5", null)
        putCursorIn(squat.weight(1))

        // When the user types 1, 0 and 0 with one second between them
        // Then no rest starts while they type
        for ((i, key) in listOf("1", "0", "0").withIndex()) {
            if (i > 0) moveClock(clock, 1.seconds)
            typeKey(squat.weight(1), key)
            assertNoRestShown()
            assertNoRestAlert(app.alert)
        }

        // When they leave the field in the way shown
        leave(app)

        // Then a rest of 3:00 starts and counts down
        if (backOnWorkout) {
            openScreen(NavigationTexts.CALENDAR)
            pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        }
        assertEquals("3:00", waitForRestTimeLeft(), "a rest of 3:00 starts")
        moveClock(clock, 1.seconds)
        assertRestTimeLeft("2:59", "counts down")
    }

    @Test
    fun `tst_006_tc_2_1_1 the rest starts when the user moves to the reps field of set 2, not while they type 100`() = runComposeUiTest {
        restStartsWhenTheFieldIsLeft(sets = 2, leave = { putCursorIn(squat.reps(2)) })
    }

    @Test
    fun `tst_006_tc_2_1_1 the rest starts when the user closes the keyboard, not while they type 100`() = runComposeUiTest {
        restStartsWhenTheFieldIsLeft(sets = 1, leave = { closeKeyboard() })
    }

    @Test
    fun `tst_006_tc_2_1_1 the rest starts when the user opens PRs in the navigation, not while they type 100`() = runComposeUiTest {
        restStartsWhenTheFieldIsLeft(sets = 1, leave = { openScreen(NavigationTexts.PRS) }, backOnWorkout = true)
    }

    // ---- US-2.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_2_2_1 the rest starts when the app goes to the background, with the cursor still in the weight field`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on, Back Squat set 1 with 5 × 100 and the cursor still in the weight field
            val (app, clock, _) = workoutWith(squat)
            fill(squat, 1, "5", "100")

            // When the app goes to the background at 18:00:00 and returns at 18:01:00
            putAppInBackground(app)
            moveClock(clock, 1.minutes)
            bringAppBack(app)

            // Then the rest is running with 2:00 left
            assertEquals("2:00", waitForRestTimeLeft(), "the rest started at 18:00:00 and runs")
        }

    // ---- US-2.AC-3 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.correctionStartsNoRest(set: Int) {
        // Given a rest of 3:00 that started when set 2 of Back Squat was finished, with 2:00 left
        val (app, clock, _) = workoutWith(squat, sets = 2)
        finishSet(squat, 1, "5", "100")
        moveClock(clock, 30.seconds)
        finishSet(squat, 2, "5", "105")
        moveClock(clock, 1.minutes)
        assertRestTimeLeft("2:00", "of set 2")
        val scheduled = app.alert.scheduleCalls.size

        // When the user corrects the weight of the set shown to 102.5 and leaves the field
        fill(squat, set, null, "102.5")
        leaveWeight(squat, set)

        // Then the rest goes on with 2:00 left, and no other rest starts
        assertRestTimeLeft("2:00", "after the correction")
        assertScheduledCalls(app.alert, scheduled, "after the correction")
    }

    @Test
    fun `tst_006_tc_2_3_1 correcting the weight of set 1 during the rest of set 2 starts no other rest`() = runComposeUiTest {
        correctionStartsNoRest(set = 1)
    }

    @Test
    fun `tst_006_tc_2_3_1 correcting the weight of set 2 during its own rest starts no other rest`() = runComposeUiTest {
        correctionStartsNoRest(set = 2)
    }

    // ---- US-2.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_2_4_1 Pull-Up starts its rest at the reps and entering the added weight does not start it again`() = runComposeUiTest {
        // Given a current workout with the rest timer on and Pull-Up, whose rest time is 2:00, with an empty set 1
        val (app, clock, _) = workoutWith(pullUp)

        // When the user enters 8 reps, moves to the added weight, and 20 seconds later enters 10 and leaves the field
        fill(pullUp, 1, "8", null)
        leaveReps(pullUp, 1)
        // Then a rest of 2:00 starts when they leave the reps field
        assertEquals("2:00", waitForRestTimeLeft(), "the rest starts when the reps field is left")
        assertScheduledCalls(app.alert, 1, "when the reps field is left")
        moveClock(clock, 20.seconds)
        fill(pullUp, 1, null, "10")
        leaveWeight(pullUp, 1)

        // and after the added weight it goes on with 1:40 left
        assertRestTimeLeft("1:40", "after the added weight")
        assertScheduledCalls(app.alert, 1, "after the added weight")
    }

    // ---- US-2.AC-5 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.noRestFor(reps: String, weight: String?) {
        // Given a current workout with the rest timer on and Back Squat with an empty set 1
        val (app, clock, _) = workoutWith(squat)

        // When the user enters what is shown and leaves the field
        fill(squat, 1, reps, weight)
        leaveLastTyped(weight != null)

        // Then no rest starts
        assertNoRestShown()
        assertNoRestAlert(app.alert)
        moveClock(clock, 1.seconds)
        assertNoRestShown()
        assertNull(app.alert.scheduled, "nothing is scheduled")
    }

    private fun ComposeUiTest.leaveLastTyped(weightTyped: Boolean) = if (weightTyped) leaveWeight(squat, 1) else leaveReps(squat, 1)

    @Test
    fun `tst_006_tc_2_5_1 5 reps and no weight start no rest`() = runComposeUiTest { noRestFor("5", null) }

    @Test
    fun `tst_006_tc_2_5_1 0 reps and a weight of 100 start no rest`() = runComposeUiTest { noRestFor("0", "100") }

    // ---- US-2.AC-6 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_2_6_1 a set of Dumbbell Fly replaces the rest of Back Squat and only one rest alert comes, for Dumbbell Fly`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on. A rest of Back Squat has 1:10 left; Dumbbell Fly has a rest time of 1:00
            val api = api()
            val clock = SetClock(RestNow.AT)
            val app = openApp(api, clock)
            startNewWorkout()
            listOf(squat, fly).forEach {
                addExercise(it.name)
                if (!hasSet(it, 1)) addSet(it.name)
            }
            finishSet(squat, 1, "5", "100")
            moveClock(clock, 110.seconds)
            assertRestTimeLeft("1:10", "of Back Squat")

            // When the user finishes a set of Dumbbell Fly, 12 × 14, with the app then in the background for 2 minutes
            finishSet(fly, 1, "12", "14")
            val flyRestEnds = clock.now() + 60.seconds
            assertRestTimeLeft("1:00", "of Dumbbell Fly")
            putAppInBackground(app)
            // Then one rest alert comes, after 1:00, and says "Dumbbell Fly"
            moveClock(clock, 60.seconds)
            app.alert.showDue(clock.now())
            assertEquals(1, app.alert.everShown.size, "one rest alert came after 1:00")
            assertEquals("Dumbbell Fly", app.alert.everShown.single().exerciseName, "the alert says the exercise")
            assertEquals(flyRestEnds, app.alert.everShown.single().endsAt, "the alert is for the rest of Dumbbell Fly")
            // and none comes after 1:10
            moveClock(clock, 10.seconds)
            app.alert.showDue(clock.now())
            moveClock(clock, 50.seconds)
            app.alert.showDue(clock.now())
            assertEquals(1, app.alert.everShown.size, "no other rest alert came, none after 1:10")
            assertNull(app.alert.scheduled, "nothing is scheduled any more")
        }

    // ---- US-2.AC-7 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_2_7_1 marking set 2 as a drop ends the rest without a flash or an alert, finishing it starts a new rest`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on. A rest runs after set 1 of Lat Pulldown, and set 2 is empty
            val (app, clock, _) = workoutWith(lat, sets = 2)
            finishSet(lat, 1, "8", "60")
            assertRestTimeLeft("2:00", "after set 1")

            // When the user marks set 2 as a drop
            markAsDrop(lat.name, 2)

            // Then the rest ends when set 2 is marked, without a flash or a rest alert
            assertNoRestShown()
            assertNull(app.alert.scheduled, "no rest alert is scheduled once set 2 is marked")
            assertNoRestFor(clock, app.alert, steps = 2, step = 5.seconds)

            // When 10 seconds later (the steps above) the user finishes it with 10 × 45
            finishSet(lat, 2, "10", "45")

            // Then a new rest of 2:00 starts when set 2 is finished
            assertEquals("2:00", waitForRestTimeLeft(), "a new rest of 2:00 starts")
            assertEquals(clock.now() + 120.seconds, app.alert.scheduled?.endsAt, "its alert is for 2:00 after set 2")
        }

    @Test
    fun `tst_006_tc_2_7_2 marking a finished set 2 as a drop and taking the mark off changes no rest`() = runComposeUiTest {
        // Given a current workout with the rest timer on. Sets 1 and 2 of Lat Pulldown are finished, and the rest after set 2 has 1:30 left
        val (app, clock, _) = workoutWith(lat, sets = 2)
        finishSet(lat, 1, "8", "60")
        finishSet(lat, 2, "6", "40")
        moveClock(clock, 30.seconds)
        assertRestTimeLeft("1:30", "after set 2")
        val scheduled = app.alert.scheduleCalls.size

        // When the user marks set 2 as a drop, and then takes the mark off
        markAsDrop(lat.name, 2)
        // Then the rest goes on with 1:30 left in both cases
        assertRestTimeLeft("1:30", "after the mark")
        markAsDrop(lat.name, 2)
        assertRestTimeLeft("1:30", "after the mark is taken off")
        assertScheduledCalls(app.alert, scheduled, "after the mark and its removal")
    }

    // ---- US-2.AC-8 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.restEndsWhen(action: suspend ComposeUiTest.() -> Unit) {
        // Given a current workout with the rest timer on and a rest with 0:30 left
        val (app, clock, _) = workoutWith(squat)
        finishSet(squat, 1, "5", "100")
        moveClock(clock, 150.seconds)
        assertRestTimeLeft("0:30", "after set 1")

        // When the user does what is shown and waits 1 minute
        action()
        assertNoRestFor(clock, app.alert, steps = 12, step = 5.seconds)

        // Then the rest has ended: no flash, no "Rest over" and no rest alert (asserted at every step above)
        assertTrue(!shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is not shown")
    }

    @Test
    fun `tst_006_tc_2_8_1 saving the workout ends the rest without a flash, Rest over or a rest alert`() = runComposeUiTest {
        restEndsWhen {
            saveWorkout()
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        }
    }

    @Test
    fun `tst_006_tc_2_8_1 discarding the workout ends the rest without a flash, Rest over or a rest alert`() = runComposeUiTest {
        restEndsWhen {
            pressWorkoutButton(UnfinishedTexts.DISCARD_WORKOUT)
            assertDiscardQuestionShown()
            pressInQuestion(UnfinishedTexts.DISCARD_WORKOUT)
            waitForStartButton(UnfinishedTexts.LOG_WORKOUT)
        }
    }

    @Test
    fun `tst_006_tc_2_8_1 logging out ends the rest without a flash, Rest over or a rest alert`() = runComposeUiTest {
        restEndsWhen {
            chooseLogOut()
            assertShownText(UnsavedTexts.LOG_OUT_HEADING)
            pressDialogButton(UnsavedTexts.LOG_OUT_AND_DISCARD)
            waitUntil("the user is logged out", 5_000) { !shown(NavigationTexts.PROFILE) }
        }
    }

    @Test
    fun `tst_006_tc_2_8_2 removing set 2 leaves the rest running and Skip ends it`() = runComposeUiTest {
        // Given a current workout with the rest timer on and a rest after set 2 of Back Squat with 1:20 left
        val (_, clock, _) = workoutWith(squat, sets = 2)
        finishSet(squat, 1, "5", "100")
        finishSet(squat, 2, "5", "105")
        moveClock(clock, 100.seconds)
        assertRestTimeLeft("1:20", "after set 2")

        // When the user removes set 2
        pressControl(DropTexts.removeSet(squat.name, 2))

        // Then the rest goes on with 1:20 left, and "Skip" ends it
        assertRestTimeLeft("1:20", "after set 2 is removed")
        pressControl(SKIP)
        assertNoRestShown()
    }

    @Test
    fun `tst_006_tc_2_8_3 finishing set 50 starts a rest though no further set appears`() = runComposeUiTest {
        // Given a current workout with the rest timer on and Back Squat with 49 finished sets and set 50 empty
        val (_, clock, _) = workoutWith(squat, sets = 50)
        fillAll(squat, 1..49, reps = "5", weight = "100")
        leaveWeight(squat, 49)
        moveClock(clock, 1.minutes)
        assertRestTimeLeft("2:00", "after set 49")

        // When the user finishes set 50 with 5 × 60
        fill(squat, 50, "5", "60")
        leaveWeight(squat, 50)

        // Then a rest of 3:00 starts, though no further set appears
        assertEquals("3:00", waitForRestTimeLeft(), "a rest of 3:00 starts")
        assertTrue(!hasSet(squat, 51), "no set 51 appears")
    }
}

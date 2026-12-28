@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.settimes

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SavedLifts
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.SetTimeTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOff
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOn
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoTimeBetweenSets
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoTimesBetweenSetsOnScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertTimeBetweenSets
import io.github.tbgardner.fitness.acceptance.ui.support.backSquatOf
import io.github.tbgardner.fitness.acceptance.ui.support.dumbbellFlyOf
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.latPulldownOf
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWeight
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutOfTc711
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutWithSetTimes
import io.github.tbgardner.fitness.acceptance.ui.support.setOf
import io.github.tbgardner.fitness.acceptance.ui.support.setTime
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * See the time between sets afterwards (CP-006/US-7; TST-006 TC-7.1.1, TC-7.1.3, TC-7.2.1, TC-7.3.1, TC-7.3.2, TC-7.4.1, TC-7.5.1 and
 * TC-7.6.1, level ui), on the shared screens with a faked API that keeps rest settings per account, a set clock (2026-12-28 18:00,
 * UTC+2) and in-memory stores that outlive the app's composition. The words are those of ARCH-006 §3.2: "<m:ss> since set <n>" and
 * "<m:ss> since the last set of <exercise name>". Until the implementing tasks of PLAN-006 are merged these tests fail because the
 * behaviour is missing. A case with examples is one test per example row, each with the case ID in its name.
 *
 * The workout "saved before this change" is an answer of the faked API whose sets have no `finishedAt`: no new property is added
 * to it. A workout is "opened again" from the calendar's day view, as a user opens a saved one.
 */
class SetTimesUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    /** The API of a user whose rest timer is [timerOn]; it knows Dumbbell Fly and Lat Pulldown. */
    private fun api(timerOn: Boolean = true) = DraftApi().also {
        it.rest.seed(account, timerOn = timerOn)
        it.extraExercises += listOf(RestExercises.dumbbellFly, RestExercises.latPulldown)
    }

    private suspend fun ComposeUiTest.openApp(api: DraftApi, clock: SetClock, app: RestartableApp = RestartableApp(this)): RestartableApp {
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** The user saves the workout and waits until the app sent it. */
    private fun ComposeUiTest.saveAndWait(api: DraftApi) {
        saveWorkout()
        waitUntil("the workout is saved", 5_000) { api.saveCalls >= 1 }
    }

    /** The user opens the saved workout of 2026-12-28 at 18:00 from the calendar's day view. */
    private fun ComposeUiTest.openSavedWorkout(firstLift: Lift = squat) {
        openDay(day)
        openWorkoutAt(workoutTime)
        waitForField(firstLift.reps(1))
    }

    /** A current workout with Back Squat, 3 sets, in which set 1 is finished at 18:00:00, set 2 at 18:03:20 and set 3 at 18:06:50. */
    private fun ComposeUiTest.finishThreeSets(clock: SetClock) {
        startWorkoutWith(squat, 3)
        finishSet(squat, 1, "5", "100")
        moveClock(clock, 200.seconds)
        finishSet(squat, 2, "5", "105")
        moveClock(clock, 210.seconds)
        finishSet(squat, 3, "5", "110")
    }

    private fun ComposeUiTest.assertSquatTimesOfTc711() {
        assertNoTimeBetweenSets(squat, 1)
        assertTimeBetweenSets(squat, 2, SetTimeTexts.sinceSet("3:20", 1))
        assertTimeBetweenSets(squat, 3, SetTimeTexts.sinceSet("3:30", 2))
    }

    // ---- US-7.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_7_1_1 a saved workout says 3 20 since set 1 at set 2 and 3 30 since set 2 at set 3 and nothing at set 1`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on, in which the user finished set 1 of Back Squat at 18:00:00, set 2 at
            // 18:03:20 and set 3 at 18:06:50
            val clock = SetClock(RestNow.AT)
            val api = api()
            openApp(api, clock)
            finishThreeSets(clock)

            // When they save the workout and open it again
            saveAndWait(api)
            openSavedWorkout()

            // Then set 2 says "3:20 since set 1", set 3 says "3:30 since set 2", and set 1 says nothing
            assertSquatTimesOfTc711()
        }

    @Test
    fun `tst_006_tc_7_1_3 neither the calendar's day view nor the previous performance of Back Squat shows a time between sets`() =
        runComposeUiTest {
            // Given a saved workout of 2026-12-28 with set times, as in TC-7.1.1
            val api = api().also {
                it.derivePrevious = true
                it.workouts += savedWorkoutOfTc711("7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e71")
            }
            val clock = SetClock(LocalDateTime(2026, 12, 29, 18, 0).toInstant(FixedTime.UTC_PLUS_2))
            openApp(api, clock)

            // When the user looks at the previous performance of Back Squat in the next workout
            openDay("2026-12-29")
            startWorkoutWith(squat, 3)
            val previous = (1..3).map { textOfLabelled(ExerciseTexts.previousOfSet(it)) }
            assertTrue(previous.all { it.isNotBlank() }, "the previous performance of Back Squat is shown: $previous")

            // Then it shows no time between sets
            assertNoTimesBetweenSetsOnScreen()

            // When they look at the calendar's day view of 2026-12-28
            openScreen(HistoryTexts.CALENDAR)
            openDay(day)
            assertShownText(workoutTime)
            assertShownText(FakeExercises.BACK_SQUAT)

            // Then it shows no time between sets
            assertNoTimesBetweenSetsOnScreen()
        }

    // ---- US-7.AC-2 -------------------------------------------------------------------------------------------------------------

    private fun ComposeUiTest.assertWorkoutWithoutTimes(sets: List<Pair<String, String>>, dropOn: Int?) {
        assertEquals("2026-12-28 18:00", valueOf(WorkoutTexts.DATE_TIME), "the date and time")
        assertShownText(FakeExercises.BACK_SQUAT)
        sets.forEachIndexed { index, (reps, weight) ->
            val set = index + 1
            assertEquals(reps, repsOf(squat, set), "reps of set $set")
            assertEquals(weight, weightOf(squat, set), "weight of set $set")
            if (set >= 2) if (set == dropOn) assertDropOn(squat.name, set) else assertDropOff(squat.name, set)
        }
        assertNoTimesBetweenSetsOnScreen()
    }

    @Test
    fun `tst_006_tc_7_2_1 a workout logged with the rest timer off shows its date, exercises, sets, reps, weights, drops and no times`() =
        runComposeUiTest {
            // Given a workout logged with the rest timer off: Back Squat, 5 × 100 and 5 × 105
            val clock = SetClock(RestNow.AT)
            val api = api(timerOn = false)
            openApp(api, clock)
            startWorkoutWith(squat, 2)
            finishSet(squat, 1, "5", "100")
            moveClock(clock, 200.seconds)
            finishSet(squat, 2, "5", "105")
            saveAndWait(api)

            // When the user opens it
            openSavedWorkout()

            // Then it shows its date, exercises, sets, reps, weights and drops, and no times between sets
            assertWorkoutWithoutTimes(listOf("5" to "100", "5" to "105"), dropOn = null)
        }

    @Test
    fun `tst_006_tc_7_2_1 a workout saved before this change shows its date, exercises, sets, reps, weights and drops and no times`() =
        runComposeUiTest {
            // Given a workout saved before this change: its sets have no set times (an answer without any new property)
            val api = api().also {
                it.workouts += savedWorkoutWithSetTimes(
                    "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e72",
                    backSquatOf(setOf(100.0), setOf(105.0), setOf(80.0, drop = true)),
                )
            }
            openApp(api, SetClock(RestNow.AT))

            // When the user opens it
            openSavedWorkout()

            // Then it shows its date, exercises, sets, reps, weights and drops, and no times between sets
            assertWorkoutWithoutTimes(listOf("5" to "100", "5" to "105", "5" to "80"), dropOn = 3)
        }

    // ---- US-7.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_7_3_1 correcting the weight of set 2 at 18 05 keeps its set time and it still says 3 20 since set 1`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on, in which set 1 of Back Squat was finished at 18:00:00 and set 2 at 18:03:20
            val clock = SetClock(RestNow.AT)
            val api = api()
            openApp(api, clock)
            startWorkoutWith(squat, 2)
            finishSet(squat, 1, "5", "100")
            moveClock(clock, 200.seconds)
            finishSet(squat, 2, "5", "105")

            // When at 18:05:00 the user corrects the weight of set 2, saves the workout and opens it again
            moveClock(clock, 100.seconds)
            fill(squat, 2, null, "107.5")
            leaveWeight(squat, 2)
            saveAndWait(api)
            openSavedWorkout()

            // Then set 2 has the new weight and says "3:20 since set 1"
            assertEquals("107.5", weightOf(squat, 2), "the new weight of set 2")
            assertTimeBetweenSets(squat, 2, SetTimeTexts.sinceSet("3:20", 1))
        }

    @Test
    fun `tst_006_tc_7_3_2 an unfinished workout keeps its set times when the app is closed and opened again`() = runComposeUiTest {
        // Given an unfinished current workout whose set 1 was finished at 18:00:00 and set 2 at 18:03:20
        val clock = SetClock(RestNow.AT)
        val api = api()
        val app = openApp(api, clock)
        startWorkoutWith(squat, 2)
        finishSet(squat, 1, "5", "100")
        moveClock(clock, 200.seconds)
        finishSet(squat, 2, "5", "105")

        // When the user closes the app, opens it again, saves the workout and opens it
        app.close()
        openApp(api, clock, app)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)
        waitForField(squat.reps(2))
        saveAndWait(api)
        openSavedWorkout()

        // Then set 2 says "3:20 since set 1": the set times were kept with the unfinished workout
        assertTimeBetweenSets(squat, 2, SetTimeTexts.sinceSet("3:20", 1))
    }

    // ---- US-7.AC-4 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_7_4_1 the first set of Dumbbell Fly shows 3 10 since the last set of Back Squat`() = runComposeUiTest {
        // Given a saved workout whose last set of Back Squat was finished at 18:06:50 and whose first set of Dumbbell Fly was
        // finished at 18:10:00
        val api = api().also {
            it.workouts += savedWorkoutWithSetTimes(
                "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e74",
                backSquatOf(setOf(100.0, setTime(18, 0, 0)), setOf(105.0, setTime(18, 3, 20)), setOf(110.0, setTime(18, 6, 50))),
                dumbbellFlyOf(setOf(20.0, setTime(18, 10, 0))),
            )
        }
        openApp(api, SetClock(RestNow.AT))

        // When the user opens it
        openSavedWorkout()
        waitForField(SavedLifts.dumbbellFly.reps(1))

        // Then the first set of Dumbbell Fly shows 3:10 and says that it is since the last set of Back Squat
        assertTimeBetweenSets(SavedLifts.dumbbellFly, 1, SetTimeTexts.sinceLastSetOf("3:10", FakeExercises.BACK_SQUAT))
    }

    // ---- US-7.AC-5 -------------------------------------------------------------------------------------------------------------

    private suspend fun ComposeUiTest.dropAndSet3At(set3: Instant, expected: String?) {
        // Given a saved workout with Lat Pulldown: set 1 finished at 18:00:00, a drop at 18:00:40, and set 3 at [set3]
        val api = api().also {
            it.workouts += savedWorkoutWithSetTimes(
                "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e75",
                latPulldownOf(
                    setOf(60.0, setTime(18, 0, 0)),
                    setOf(50.0, setTime(18, 0, 40), drop = true),
                    setOf(60.0, set3),
                ),
            )
        }
        val lat = SavedLifts.latPulldown
        openApp(api, SetClock(RestNow.AT))

        // When the user opens it
        openSavedWorkout(lat)

        // Then the drop shows no time. Set 3 is as shown
        assertNoTimeBetweenSets(lat, 2)
        if (expected == null) assertNoTimeBetweenSets(lat, 3) else assertTimeBetweenSets(lat, 3, expected)
    }

    @Test
    fun `tst_006_tc_7_5_1 a drop shows no time and set 3 at 19 15 40, 75 minutes later, shows no time`() = runComposeUiTest {
        dropAndSet3At(setTime(19, 15, 40), expected = null)
    }

    @Test
    fun `tst_006_tc_7_5_1 a drop shows no time and set 3 at 19 00 41, 60 01 later, shows no time`() = runComposeUiTest {
        dropAndSet3At(setTime(19, 0, 41), expected = null)
    }

    @Test
    fun `tst_006_tc_7_5_1 a drop shows no time and set 3 at 19 00 40, 60 00 later, shows 60 00 since set 2`() = runComposeUiTest {
        dropAndSet3At(setTime(19, 0, 40), expected = SetTimeTexts.sinceSet("60:00", 2))
    }

    // ---- US-7.AC-6 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_006_tc_7_6_1 changing a weight and adding set 4 keeps the set times of sets 2 and 3 and set 4 shows no time`() =
        runComposeUiTest {
            // Given the saved workout of TC-7.1.1, opened
            val api = api().also { it.workouts += savedWorkoutOfTc711("7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e76") }
            openApp(api, SetClock(RestNow.AT + 30.minutes))
            openSavedWorkout()
            assertSquatTimesOfTc711()

            // When the user changes the weight of set 2, adds set 4 with 5 × 100, saves and opens it again
            fill(squat, 2, null, "107.5")
            addSet(squat.name)
            fill(squat, 4, "5", "100")
            saveAndWait(api)
            openSavedWorkout()

            // Then sets 2 and 3 say "3:20 since set 1" and "3:30 since set 2" as before, and set 4 shows no time
            assertEquals("107.5", weightOf(squat, 2), "the new weight of set 2")
            assertEquals("100", weightOf(squat, 4), "the weight of set 4")
            assertSquatTimesOfTc711()
            assertNoTimeBetweenSets(squat, 4)
        }
}

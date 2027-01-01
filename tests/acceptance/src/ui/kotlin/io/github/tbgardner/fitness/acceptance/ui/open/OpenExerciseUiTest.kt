@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.open

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.BENCH
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.EarlierBuildDraftStore
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.ROW
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SQUAT
import io.github.tbgardner.fitness.acceptance.ui.support.SavedExercise
import io.github.tbgardner.fitness.acceptance.ui.support.SavedLifts
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.TopBarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.UnfinishedTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WindowHeight
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.addExerciseByAction
import io.github.tbgardner.fitness.acceptance.ui.support.addExerciseWithSets
import io.github.tbgardner.fitness.acceptance.ui.support.assertCalendarShownAtOnce
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseClosed
import io.github.tbgardner.fitness.acceptance.ui.support.assertExerciseOpen
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.backSquatOf
import io.github.tbgardner.fitness.acceptance.ui.support.buttonCount
import io.github.tbgardner.fitness.acceptance.ui.support.closedCardMatcher
import io.github.tbgardner.fitness.acceptance.ui.support.dumbbellFlyOf
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBounds
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fieldShowsError
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.isExerciseClosed
import io.github.tbgardner.fitness.acceptance.ui.support.isNameInSight
import io.github.tbgardner.fitness.acceptance.ui.support.latPulldownOf
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openExercisePlus
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutInDayPanelByAction
import io.github.tbgardner.fitness.acceptance.ui.support.pressBackIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressSaveIcon
import io.github.tbgardner.fitness.acceptance.ui.support.pressStart
import io.github.tbgardner.fitness.acceptance.ui.support.reachable
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutWithSetTimes
import io.github.tbgardner.fitness.acceptance.ui.support.selectDay
import io.github.tbgardner.fitness.acceptance.ui.support.setOf
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.tapClosedExercise
import io.github.tbgardner.fitness.acceptance.ui.support.valueOf
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.waitForStartButton
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.acceptance.ui.support.workoutWithSets
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Only the current exercise is open (CP-010/US-8; TST-010 TC-8.1.1, TC-8.1.2, TC-8.2.1, TC-8.3.1, TC-8.4.1, TC-8.4.2, TC-8.5.1 and
 * TC-8.6.1, level ui), on the shared screens on a phone of 440 × 740 dp (a window of 1280 × 800 dp in TC-8.6.1), with the API faked,
 * a set clock, in-memory stores that outlive the app's composition and every hint shown. A closed exercise is a card with the state
 * "Collapsed" that says "<n> sets · <reps> × <kg>, ..." (ARCH-010 §3.2); an open one has its sets and its plus. TC-8.4.2 reads a
 * workout stored as the build before this change wrote it. Until the implementing tasks of PLAN-010 are merged these tests fail
 * because the behaviour is missing. A case with examples is one test per example row, each with the case ID in its name.
 */
class OpenExerciseUiTest {
    private val bench = Lift(FakeExercises.BENCH_PRESS)
    private val fly = SavedLifts.dumbbellFly
    private val lat = SavedLifts.latPulldown
    private val squat = Lift.BACK_SQUAT

    /** The phone's height as far as the test's root allows (768 dp), as in TC-9.1.1. */
    private val phoneHeight = 740
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    private fun api() = DraftApi().also { it.extraExercises += listOf(RestExercises.dumbbellFly, RestExercises.latPulldown) }

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        app: RestartableApp = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = phoneHeight),
        clock: SetClock = SetClock(),
    ): RestartableApp {
        app.openAndLogIn(DraftUsers.cognito(), api.client(), clock = clock)
        return app
    }

    // ---- US-8.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_8_1_1 adding Dumbbell Fly opens it and closes Barbell Bench Press with its sets in one line`() = runComposeUiTest {
        // Given a new workout on a phone with Barbell Bench Press and the sets 10 × 82.5 and 8 × 92.5
        openApp(api())
        startWorkoutWith(bench, 2)
        fill(bench, 1, "10", "82.5")
        fill(bench, 2, "8", "92.5")

        // When the user adds Dumbbell Fly
        addExerciseByAction(fly.name)

        // Then Dumbbell Fly is open
        assertExerciseOpen(fly.name)
        // Barbell Bench Press is closed and says "2 sets · 10 × 82.5, 8 × 92.5"
        assertExerciseClosed(bench.name, says = "2 sets · 10 × 82.5, 8 × 92.5")
    }

    private fun closedExerciseSays(first: Lift, build: ComposeUiTest.() -> Unit, text: String) = runComposeUiTest {
        // Given a workout with the exercise shown, and Dumbbell Fly open
        openApp(api())
        build()
        addExerciseByAction(fly.name)
        assertExerciseOpen(fly.name)

        // When the user looks at the closed exercise
        // Then it says what is shown
        assertExerciseClosed(first.name, says = text)
    }

    @Test
    fun `tst_010_tc_8_1_2 Lat Pulldown with one empty set says No sets yet`() = closedExerciseSays(
        lat,
        { startWorkoutWith(lat, 1) },
        "No sets yet",
    )

    @Test
    fun `tst_010_tc_8_1_2 Lat Pulldown with 10 × 60 and an empty set says 1 set · 10 × 60`() = closedExerciseSays(
        lat,
        {
            startWorkoutWith(lat, 2)
            fill(lat, 1, "10", "60")
        },
        "1 set · 10 × 60",
    )

    @Test
    fun `tst_010_tc_8_1_2 Pull-Up with 8 reps and no added weight says 1 set · 8 reps`() = closedExerciseSays(
        Lift.PULL_UP,
        {
            startWorkoutWith(Lift.PULL_UP, 1)
            fill(Lift.PULL_UP, 1, "8", null)
        },
        "1 set · 8 reps",
    )

    // ---- US-8.AC-2 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_8_2_1 tapping Barbell Bench Press opens it, closes Dumbbell Fly and keeps the tapped name in sight`() =
        runComposeUiTest {
            // Given the workout of TC-8.1.1 with 6 sets in Dumbbell Fly, scrolled so that both names are visible
            openApp(api())
            startWorkoutWith(bench, 2)
            fill(bench, 1, "10", "82.5")
            fill(bench, 2, "8", "92.5")
            addExerciseWithSets(fly, 6, "12", "20")
            assertExerciseOpen(fly.name)
            // the list is scrolled up to Barbell Bench Press, the first exercise, as a user does to see both names
            if (reachable(closedCardMatcher(bench.name))) {
                onAllNodes(closedCardMatcher(bench.name))[0].performScrollTo()
                waitForIdle()
            }
            assertTrue(isNameInSight(bench.name), "the name ${bench.name} is visible")
            assertTrue(isNameInSight(fly.name), "the name ${fly.name} is visible")

            // When the user taps Barbell Bench Press
            tapClosedExercise(bench.name)

            // Then it is open with both sets
            assertExerciseOpen(bench.name)
            assertEquals("10" to "82.5", repsOf(bench, 1) to weightOf(bench, 1), "set 1 of ${bench.name}")
            assertEquals("8" to "92.5", repsOf(bench, 2) to weightOf(bench, 2), "set 2 of ${bench.name}")
            // Dumbbell Fly is closed
            assertExerciseClosed(fly.name)
            // and the name Barbell Bench Press is still on the screen
            assertTrue(isNameInSight(bench.name), "the name ${bench.name} is still on the screen")
        }

    // ---- US-8.AC-3 -------------------------------------------------------------------------------------------------------------

    private fun openSavedWorkoutAndGoBack(exercises: List<SavedExercise>, verifyShown: ComposeUiTest.() -> Unit) = runComposeUiTest {
        // Given a saved workout on a phone with the exercises shown
        val api = api().also { it.workouts += savedWorkoutWithSetTimes("00000000-0000-4000-8000-000000000831", *exercises.toTypedArray()) }
        val app = openApp(api, clock = SetClock(RestNow.AT))

        // When the user opens it
        openDay(day)
        openWorkoutAt(workoutTime)
        waitUntil("the workout is shown", 5_000) {
            reachable(closedCardMatcher(exercises[0].name)) ||
                reachable(openExercisePlus(exercises[0].name))
        }
        // Then the exercises are as shown
        verifyShown()
        // and goes back
        pressBackIcon()

        // Then the workout has no unsaved changes: Calendar is shown at once with no question, and nothing was kept or sent
        assertCalendarShownAtOnce()
        assertEquals(0, buttonCount(UnfinishedTexts.CONTINUE_WORKOUT), "Calendar does not offer \"${UnfinishedTexts.CONTINUE_WORKOUT}\"")
        val drafts = app.store.read(DraftUsers.FIRST_ID)
        assertNull(drafts.edit, "no draft of changes to the saved workout was kept")
        assertNull(drafts.new, "no draft of a new workout was kept")
        assertEquals(0, api.saveCalls, "no request with the workout was sent")
    }

    @Test
    fun `tst_010_tc_8_3_1 a saved workout with 4 exercises opens with all 4 closed, each with its name and its sets`() =
        openSavedWorkoutAndGoBack(
            listOf(
                backSquatOf(setOf(100.0), setOf(105.0)),
                dumbbellFlyOf(setOf(20.0), setOf(25.0)),
                latPulldownOf(setOf(60.0), setOf(65.0)),
                SavedExercise("barbell-bench-press", FakeExercises.BENCH_PRESS, MuscleGroup.CHEST, listOf(setOf(80.0), setOf(85.0))),
            ),
        ) {
            assertExerciseClosed(FakeExercises.BACK_SQUAT, says = "2 sets · 5 × 100, 5 × 105")
            assertExerciseClosed(RestExercises.DUMBBELL_FLY, says = "2 sets · 5 × 20, 5 × 25")
            assertExerciseClosed(RestExercises.LAT_PULLDOWN, says = "2 sets · 5 × 60, 5 × 65")
            assertExerciseClosed(FakeExercises.BENCH_PRESS, says = "2 sets · 5 × 80, 5 × 85")
        }

    @Test
    fun `tst_010_tc_8_3_1 a saved workout with 1 exercise opens with it open`() =
        openSavedWorkoutAndGoBack(listOf(backSquatOf(setOf(100.0), setOf(105.0)))) {
            assertExerciseOpen(FakeExercises.BACK_SQUAT)
            waitForField(squat.reps(2))
            assertEquals("5" to "100", repsOf(squat, 1) to weightOf(squat, 1), "set 1 of ${squat.name}")
            assertEquals("5" to "105", repsOf(squat, 2) to weightOf(squat, 2), "set 2 of ${squat.name}")
        }

    // ---- US-8.AC-4 -------------------------------------------------------------------------------------------------------------

    /** A new workout with Barbell Bench Press, Dumbbell Fly and Lat Pulldown, one set each, in which the user opened Dumbbell Fly. */
    private fun ComposeUiTest.enterThreeExercisesWithFlyOpen() {
        startWorkoutWith(bench, 1)
        fill(bench, 1, "8", "60")
        addExerciseWithSets(fly, 1, "12", "20")
        addExerciseWithSets(lat, 1, "10", "50")
        tapClosedExercise(fly.name)
        assertExerciseOpen(fly.name)
        assertExerciseClosed(bench.name)
        assertExerciseClosed(lat.name)
    }

    private fun ComposeUiTest.assertOnlyFlyIsOpen() {
        waitUntil("the workout is shown", 5_000) { reachable(openExercisePlus(fly.name)) }
        assertExerciseOpen(fly.name)
        assertExerciseClosed(bench.name)
        assertExerciseClosed(lat.name)
    }

    @Test
    fun `tst_010_tc_8_4_1 going back to Calendar and choosing Continue workout opens Dumbbell Fly only`() = runComposeUiTest {
        // Given a new workout with Barbell Bench Press, Dumbbell Fly and Lat Pulldown, in which Dumbbell Fly is open
        openApp(api())
        enterThreeExercisesWithFlyOpen()

        // When the user goes back to Calendar and chooses "Continue workout"
        pressBackIcon()
        waitForStartButton(UnfinishedTexts.CONTINUE_WORKOUT)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then Dumbbell Fly is open and the others are closed
        assertOnlyFlyIsOpen()
    }

    @Test
    fun `tst_010_tc_8_4_1 closing and opening the app and choosing Continue workout opens Dumbbell Fly only`() = runComposeUiTest {
        // Given a new workout with Barbell Bench Press, Dumbbell Fly and Lat Pulldown, in which Dumbbell Fly is open
        val api = api()
        val app = openApp(api)
        enterThreeExercisesWithFlyOpen()

        // When the user closes the app and opens it again, and chooses "Continue workout"
        app.close()
        openApp(api, app)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then Dumbbell Fly is open and the others are closed
        assertOnlyFlyIsOpen()
    }

    @Test
    fun `tst_010_tc_8_4_2 a workout kept by the build before this change opens with its last exercise open`() = runComposeUiTest {
        // Given an unfinished workout with two exercises that was kept by the app version before this change: the document that
        // build wrote for the user, which has no field for the open exercise
        val earlierBuild = """{"format":1,"drafts":[{"kind":"new","workoutId":"00000000-0000-4000-8000-000000000842",""" +
            """"date":"2026-12-25","time":"18:05","openedAt":1798214700000,"exercises":[""" +
            """{"id":"back-squat","name":"Back Squat","muscleGroups":["legs"],"bodyweight":false,"sets":[""" +
            """{"reps":"5","weight":"100"},{"reps":"5","weight":"105"}]},""" +
            """{"id":"dumbbell-fly","name":"Dumbbell Fly","muscleGroups":["chest"],"bodyweight":false,"sets":[""" +
            """{"reps":"12","weight":"20"}]}],"status":"editing"}]}"""
        val app = RestartableApp(
            this,
            store = EarlierBuildDraftStore(DraftUsers.FIRST_ID, earlierBuild),
            widthDp = PhoneScreen.LARGE_WIDTH,
            heightDp = phoneHeight,
        )

        // When the user updates the app and chooses "Continue workout"
        openApp(api(), app)
        pressStart(UnfinishedTexts.CONTINUE_WORKOUT)

        // Then the workout is there as entered, with its last exercise open
        waitUntil("the workout is shown", 5_000) {
            reachable(openExercisePlus(fly.name))
        }
        assertExerciseOpen(fly.name)
        assertEquals("12" to "20", repsOf(fly, 1) to weightOf(fly, 1), "set 1 of ${fly.name}")
        assertExerciseClosed(squat.name, says = "2 sets · 5 × 100, 5 × 105")
        val squatTop = onNodeTop(squat.name)
        val flyTop = onNodeTop(fly.name)
        assertTrue(squatTop < flyTop, "Back Squat, the first exercise, stands above Dumbbell Fly: $squatTop and $flyTop")
    }

    private fun ComposeUiTest.onNodeTop(exercise: String): Float = onAllNodes(
        hasText(exercise) or hasContentDescription(exercise),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().minOf { it.boundsInRoot.top }

    // ---- US-8.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_8_5_1 saving with a set of 0 reps in a closed exercise opens it and shows the set and its message`() =
        runComposeUiTest {
            // Given Back Squat, closed, with a set of 0 reps, and Lat Pulldown open
            val api = api()
            openApp(api)
            startWorkoutWith(squat, 1)
            fill(squat, 1, "0", "100")
            addExerciseWithSets(lat, 1, "10", "50")
            assertExerciseClosed(squat.name)
            assertExerciseOpen(lat.name)

            // When the user chooses "Save workout"
            pressSaveIcon()

            // Then Back Squat is open
            assertExerciseOpen(squat.name)
            // and that set and its message are on the screen
            assertTrue(fieldBox(squat.reps(1)) != null, "the reps field of set 1 of ${squat.name} is on the screen")
            assertEquals("0", valueOf(squat.reps(1)), "the set has 0 reps")
            assertTrue(fieldShowsError(squat.reps(1)), "the field shows an error")
            assertShownText(TopBarTexts.REPS_MESSAGE)
            assertEquals(0, api.saveCalls, "nothing was saved")
        }

    // ---- US-8.AC-6 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_8_6_1 in a window 1280 wide a workout with 3 exercises shows all three open with their sets`() = runComposeUiTest {
        // Given a browser window 1280 px wide
        val date = "2026-12-25"
        val api = api().also { it.workouts += workoutWithSets(1, date, listOf(BENCH, SQUAT, ROW)) }
        val app = RestartableApp(this, widthDp = WindowWidth.WIDER, heightDp = WindowHeight.WIDE)
        app.openAndLogIn(DraftUsers.cognito(), api.client())

        // When the user opens a workout with 3 exercises
        selectDay(date, byAction = true)
        openWorkoutInDayPanelByAction(FakeExercises.BENCH_PRESS)

        // Then all three are open with their sets
        val lifts = listOf(bench, squat, Lift(FakeExercises.BARBELL_ROW))
        waitUntil("the sets are shown", 5_000) { lifts.all { fieldBounds(it.reps(3)) != null } }
        lifts.forEach { lift ->
            assertTrue(!isExerciseClosed(lift.name), "${lift.name} is not a closed card")
            listOf("10" to "60", "8" to "65", "6" to "70").forEachIndexed { i, (reps, weight) ->
                assertTrue(fieldBounds(lift.reps(i + 1)) != null, "set ${i + 1} of ${lift.name} is on the screen")
                assertEquals(reps to weight, valueOf(lift.reps(i + 1)) to valueOf(lift.weight(i + 1)), "set ${i + 1} of ${lift.name}")
            }
        }
    }
}

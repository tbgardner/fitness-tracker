@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.workouts

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertAddExerciseIsAButtonWithPlus
import io.github.tbgardner.fitness.acceptance.ui.support.assertAddSetIsAButtonWithPlus
import io.github.tbgardner.fitness.acceptance.ui.support.assertBelow
import io.github.tbgardner.fitness.acceptance.ui.support.assertOnWorkoutScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.fieldShowsError
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.fillAll
import io.github.tbgardner.fitness.acceptance.ui.support.leaveLastTyped
import io.github.tbgardner.fitness.acceptance.ui.support.leaveReps
import io.github.tbgardner.fitness.acceptance.ui.support.leaveWeight
import io.github.tbgardner.fitness.acceptance.ui.support.newMessagesAfter
import io.github.tbgardner.fitness.acceptance.ui.support.noSetsMessage
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.shared.api.SetDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The rows of a workout's sets (CP-005/US-2 and US-4.AC-6; TST-005 TC-2.1.1 to TC-2.9.1 and TC-4.6.1, level ui), on the shared
 * screens with the API faked and the clock at 2026-12-25 18:05. The words are those of ARCH-005 §3.2. The implementing tasks are
 * PLAN-005/TASK-16 (rows and buttons, the weight rule) and TASK-17 (the next set, empty sets); until they are merged these tests
 * fail because the behaviour is missing.
 *
 * "The user leaves the field" is the cursor going to the other field of the same set. A case with examples is one test per
 * example row, each with the case ID in its name.
 */
class SetRowsUiTest {
    /** A set as it is saved: every set of a current workout has the time at which it was finished, here the one time of the clock (FLC-169). */
    private fun finished(reps: Int, weightKg: Double) = SetDto(reps, weightKg, finishedAt = FixedTime.DRAFT_NOW)

    private suspend fun ComposeUiTest.openApp(api: DraftApi): RestartableApp {
        val app = RestartableApp(this)
        app.openAndLogIn(DraftUsers.cognito(), api.client())
        return app
    }

    private fun ComposeUiTest.waitForSave(api: DraftApi) =
        waitUntil("the workout was saved: a request with its sets reached the API", 5_000) {
            api.created.isNotEmpty()
        }

    private fun ComposeUiTest.assertNoMessageFor(action: () -> Unit) {
        val messages = newMessagesAfter(action)
        assertTrue(messages.isEmpty(), "no message is shown, but these appeared: $messages")
    }

    // ---- US-2.AC-1, AC-2: the next set appears --------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_2_1_1 leaving the weight of a complete set adds an empty set below it`() = runComposeUiTest {
        // Given Back Squat with one set: reps 5, and 100 typed in the weight field
        val lift = Lift.BACK_SQUAT
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 1)
        fill(lift, 1, reps = "5", weight = "100")
        assertSetShown(lift, 2, shown = false)

        // When the user leaves the weight field
        leaveWeight(lift, 1)

        // Then set 2 appears below set 1, with empty reps and an empty weight
        assertSetShown(lift, 2)
        assertBelow(lift, below = 2, above = 1)
        assertEquals("", repsOf(lift, 2), "set 2 has empty reps")
        assertEquals("", weightOf(lift, 2), "set 2 has an empty weight")
        assertEquals("5", repsOf(lift, 1), "set 1 keeps its reps")
        assertEquals("100", weightOf(lift, 1), "set 1 keeps its weight")
    }

    @Test
    fun `tst_005_tc_2_2_1 leaving the reps of a bodyweight set adds an empty set and the set has added weight 0`() = runComposeUiTest {
        // Given Pull-Up with one set, and 8 typed in the reps field
        val lift = Lift.PULL_UP
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 1)
        fill(lift, 1, reps = "8", weight = null)
        assertSetShown(lift, 2, shown = false)

        // When the user leaves the reps field
        leaveReps(lift, 1)

        // Then an empty set 2 appears below, and set 1 has added weight 0
        assertSetShown(lift, 2)
        assertBelow(lift, below = 2, above = 1)
        assertEquals("", repsOf(lift, 2), "set 2 has empty reps")
        assertEquals("8", repsOf(lift, 1), "set 1 keeps its 8 reps")
        assertEquals("0", weightOf(lift, 1), "set 1 has added weight 0")
    }

    // ---- US-2.AC-3: an incomplete set adds nothing ------------------------------------------------------------------------------------

    private fun ComposeUiTest.noSetAppears(reps: String?, weight: String?) {
        // Given Back Squat with one set that holds the values shown
        val lift = Lift.BACK_SQUAT
        startWorkoutWith(lift, sets = 1)
        fill(lift, 1, reps, weight)

        // When the user leaves the field
        leaveLastTyped(lift, 1, weightTyped = weight != null)

        // Then no set appears
        assertSetShown(lift, 1)
        assertSetShown(lift, 2, shown = false)
    }

    @Test
    fun `tst_005_tc_2_3_1 reps 5 with an empty weight adds no set`() = runComposeUiTest {
        openApp(DraftApi())
        noSetAppears(reps = "5", weight = null)
    }

    @Test
    fun `tst_005_tc_2_3_1 reps 0 with weight 100 adds no set`() = runComposeUiTest {
        openApp(DraftApi())
        noSetAppears(reps = "0", weight = "100")
    }

    @Test
    fun `tst_005_tc_2_3_1 empty reps with weight 100 adds no set`() = runComposeUiTest {
        openApp(DraftApi())
        noSetAppears(reps = null, weight = "100")
    }

    // ---- US-2.AC-4: correcting an earlier set adds nothing ----------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_2_4_1 correcting set 1 while set 4 is empty adds no set`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 100 and 5 × 100, and an empty set 4
        val lift = Lift.BACK_SQUAT
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 4)
        fillAll(lift, 1..3, reps = "5", weight = "100")

        // When the user corrects set 1 to 6 × 100 and leaves the field
        fill(lift, 1, reps = "6", weight = "100")
        leaveWeight(lift, 1)

        // Then there are still four sets, and set 4 is empty
        assertEquals("6", repsOf(lift, 1), "set 1 is corrected")
        assertSetShown(lift, 4)
        assertSetShown(lift, 5, shown = false)
        assertEquals("", repsOf(lift, 4), "set 4 has empty reps")
        assertEquals("", weightOf(lift, 4), "set 4 has an empty weight")
    }

    // ---- US-2.AC-5: the 50 sets -------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_2_5_1 filling set 50 adds no set and shows no message`() = runComposeUiTest {
        // Given Back Squat with 49 filled sets and an empty set 50
        val lift = Lift.BACK_SQUAT
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 50)
        fillAll(lift, 1..49, reps = "5", weight = "100")

        // When the user enters 5 × 100 in set 50 and leaves the field
        assertNoMessageFor {
            fill(lift, 50, reps = "5", weight = "100")
            leaveWeight(lift, 50)
        }

        // Then there are 50 sets, and no message is shown
        assertSetShown(lift, 50)
        assertSetShown(lift, 51, shown = false)
        assertTrue(!shown(WorkoutTexts.TOO_MANY_SETS), "the message about the 50 sets is not shown")
    }

    // TST-005 TC-2.5.2 (check_change.py finds a case that only TST-005 has by its bare ID, so the ID is also written here)
    @Test
    fun `tst_005_tc_2_5_2 filling set 49 adds an empty set 50`() = runComposeUiTest {
        // Given Back Squat with 48 filled sets and an empty set 49
        val lift = Lift.BACK_SQUAT
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 49)
        fillAll(lift, 1..48, reps = "5", weight = "100")
        assertSetShown(lift, 50, shown = false)

        // When the user enters 5 × 100 in set 49 and leaves the field
        fill(lift, 49, reps = "5", weight = "100")
        leaveWeight(lift, 49)

        // Then an empty set 50 appears
        assertSetShown(lift, 50)
        assertEquals("", repsOf(lift, 50), "set 50 has empty reps")
        assertEquals("", weightOf(lift, 50), "set 50 has an empty weight")
    }

    // ---- US-2.AC-6 (and US-4.AC-6): a set being entered must be valid -------------------------------------------------------------------

    /** The set is not an empty set and is wrong: the field shows an error and the workout is not saved. */
    private suspend fun ComposeUiTest.wrongSet(lift: Lift, reps: String?, weight: String?, errorOn: (Lift) -> String) {
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets = 1)
        fill(lift, 1, reps, weight)

        saveWorkout()
        waitForIdle()

        assertTrue(fieldShowsError(errorOn(lift)), "the field \"${errorOn(lift)}\" shows an error")
        assertEquals(0, api.saveCalls, "the workout is not saved: no request was sent")
        assertOnWorkoutScreen()
    }

    private val onReps = { lift: Lift -> lift.reps(1) }
    private val onWeight = { lift: Lift -> lift.weight(1) }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with 0 reps shows an error on reps`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "0", weight = "100", errorOn = onReps)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with 101 reps shows an error on reps`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "101", weight = "100", errorOn = onReps)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with a fraction as reps shows an error on reps`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "5.5", weight = "100", errorOn = onReps)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with empty reps and weight 100 shows an error on reps`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = null, weight = "100", errorOn = onReps)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with reps 5 and an empty weight shows an error on weight`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "5", weight = null, errorOn = onWeight)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with a weight over 1000 kg shows an error on weight`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "5", weight = "1000.01", errorOn = onWeight)
    }

    @Test
    fun `tst_005_tc_2_6_1 Back Squat with three decimals in the weight shows an error on weight`() = runComposeUiTest {
        wrongSet(Lift.BACK_SQUAT, reps = "5", weight = "82.255", errorOn = onWeight)
    }

    @Test
    fun `tst_005_tc_2_6_1 Pull-Up with an added weight over 1000 kg shows an error on added weight`() = runComposeUiTest {
        wrongSet(Lift.PULL_UP, reps = "5", weight = "1000.01", errorOn = onWeight)
    }

    @Test
    fun `tst_005_tc_2_6_1 Pull-Up with three decimals in the added weight shows an error on added weight`() = runComposeUiTest {
        wrongSet(Lift.PULL_UP, reps = "5", weight = "2.255", errorOn = onWeight)
    }

    // ---- US-2.AC-7: empty sets are left out when saving -----------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_2_7_1 an empty set 3 is left out of the saved workout without an error`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and an empty set 3
        val lift = Lift.BACK_SQUAT
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets = 3)
        fill(lift, 1, reps = "5", weight = "100")
        fill(lift, 2, reps = "5", weight = "105")

        // When the user saves the workout
        saveWorkout()
        waitForSave(api)

        // Then the workout is saved with two sets, 5 × 100 and 5 × 105, and no error is shown for set 3
        val saved = api.created.single().exercises.single()
        assertEquals(FakeExercises.all.first { it.name == lift.name }.id, saved.exerciseId)
        assertEquals(listOf(finished(5, 100.0), finished(5, 105.0)), saved.sets, "the two sets are saved")
        assertTrue(!fieldShowsError(lift.reps(3)) && !fieldShowsError(lift.weight(3)), "no error is shown for set 3")
    }

    @Test
    fun `tst_005_tc_2_7_2 an empty set between two filled ones is left out and the others are numbered 1 and 2`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, an empty set 2 and 5 × 105 as set 3
        val lift = Lift.BACK_SQUAT
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets = 3)
        fill(lift, 1, reps = "5", weight = "100")
        fill(lift, 3, reps = "5", weight = "105")

        // When the user saves the workout and opens it again
        saveWorkout()
        waitForSave(api)
        assertEquals(
            listOf(finished(5, 100.0), finished(5, 105.0)),
            api.created.single().exercises.single().sets,
            "the workout is saved with the two sets in the order shown",
        )
        openDay("2026-12-25")
        openWorkoutAt("18:05")

        // Then it has set 1, 5 × 100, and set 2, 5 × 105 (BR-3)
        assertEquals("5", repsOf(lift, 1), "set 1 has 5 reps")
        assertEquals("100", weightOf(lift, 1), "set 1 has weight 100")
        assertEquals("5", repsOf(lift, 2), "set 2 has 5 reps")
        assertEquals("105", weightOf(lift, 2), "set 2 has weight 105")
    }

    @Test
    fun `tst_005_tc_2_7_3 a bodyweight set with no reps and no added weight is an empty set`() = runComposeUiTest {
        // Given Pull-Up with 8 reps and added weight 0, then a set 2 with empty reps and added weight 0
        val lift = Lift.PULL_UP
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets = 2)
        fill(lift, 1, reps = "8", weight = "0")
        assertEquals("", repsOf(lift, 2), "set 2 has empty reps")
        assertEquals("0", weightOf(lift, 2), "set 2 has added weight 0")

        // When the user saves the workout
        saveWorkout()
        waitForSave(api)

        // Then the workout is saved with one set of 8 reps: a set with no reps and no added weight is an empty set
        val saved = api.created.single().exercises.single()
        assertEquals(listOf(finished(8, 0.0)), saved.sets, "one set of 8 reps is saved")
    }

    // ---- US-2.AC-8: an exercise that holds only empty sets ---------------------------------------------------------------------------

    private suspend fun ComposeUiTest.onlyEmptySets(lift: Lift, sets: Int) {
        // Given a workout with the exercise shown, which holds only empty sets
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets)
        assertEquals("", repsOf(lift, 1), "set 1 has empty reps")
        if (lift.bodyweight) assertEquals("0", weightOf(lift, 1), "set 1 has added weight 0")

        // When the user saves the workout
        saveWorkout()
        waitForIdle()

        // Then saving is blocked with the message for an exercise with no sets, and nothing is stored
        val message = noSetsMessage(lift.name)
        assertTrue(shown(message), "the message \"$message\" is shown")
        assertEquals(0, api.saveCalls, "nothing was sent to the API")
        assertTrue(api.created.isEmpty() && api.workouts.isEmpty(), "nothing is stored")
        assertOnWorkoutScreen()
    }

    @Test
    fun `tst_005_tc_2_8_1 Back Squat with one empty set blocks saving`() = runComposeUiTest {
        onlyEmptySets(Lift.BACK_SQUAT, sets = 1)
    }

    @Test
    fun `tst_005_tc_2_8_1 Back Squat with three empty sets blocks saving`() = runComposeUiTest {
        onlyEmptySets(Lift.BACK_SQUAT, sets = 3)
    }

    @Test
    fun `tst_005_tc_2_8_1 Pull-Up with one set with empty reps and added weight 0 blocks saving`() = runComposeUiTest {
        onlyEmptySets(Lift.PULL_UP, sets = 1)
    }

    // ---- US-2.AC-9: the add buttons ---------------------------------------------------------------------------------------------------

    @Test
    fun `tst_005_tc_2_9_1 Add set and Add exercise are buttons with a plus icon, and Add set adds an empty set`() = runComposeUiTest {
        // Given a new workout with Back Squat and one empty set
        val lift = Lift.BACK_SQUAT
        openApp(DraftApi())
        startWorkoutWith(lift, sets = 1)

        // When the user looks at "Add set" and "Add exercise"
        // Then both have a plus icon and the shape of a button
        assertAddSetIsAButtonWithPlus(lift.name)
        assertAddExerciseIsAButtonWithPlus()

        // And when they choose "Add set", an empty set 2 appears
        assertSetShown(lift, 2, shown = false)
        addSet(lift.name)
        assertSetShown(lift, 2)
        assertEquals("", repsOf(lift, 2), "set 2 has empty reps")
        assertEquals("", weightOf(lift, 2), "set 2 has an empty weight")
    }

    // ---- US-4.AC-6: weight 0 is for a bodyweight exercise only --------------------------------------------------------------------------

    private suspend fun ComposeUiTest.weightZeroIsRefused(lift: Lift) {
        // Given a new workout with the exercise shown
        val api = DraftApi()
        openApp(api)
        startWorkoutWith(lift, sets = 1)

        // When the user enters 5 reps and weight 0, and saves
        fill(lift, 1, reps = "5", weight = "0")
        saveWorkout()
        waitForIdle()

        // Then the weight field shows an error and the workout is not saved
        assertTrue(fieldShowsError(lift.weight(1)), "the weight field shows an error")
        assertEquals(0, api.saveCalls, "the workout is not saved: no request was sent")
        assertOnWorkoutScreen()
    }

    @Test
    fun `tst_005_tc_4_6_1 Back Squat with weight 0 shows an error on weight`() = runComposeUiTest {
        weightZeroIsRefused(Lift.BACK_SQUAT)
    }

    @Test
    fun `tst_005_tc_4_6_1 the custom exercise Belt Squat with weight 0 shows an error on weight`() = runComposeUiTest {
        weightZeroIsRefused(Lift.BELT_SQUAT)
    }
}

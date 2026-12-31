@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.sets

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.Device
import io.github.tbgardner.fitness.acceptance.ui.support.DraftApi
import io.github.tbgardner.fitness.acceptance.ui.support.DraftUsers
import io.github.tbgardner.fitness.acceptance.ui.support.DropTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.Lift
import io.github.tbgardner.fitness.acceptance.ui.support.Phone
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.RestExercises
import io.github.tbgardner.fitness.acceptance.ui.support.RestNow
import io.github.tbgardner.fitness.acceptance.ui.support.RestartableApp
import io.github.tbgardner.fitness.acceptance.ui.support.SavedLifts
import io.github.tbgardner.fitness.acceptance.ui.support.SetClock
import io.github.tbgardner.fitness.acceptance.ui.support.SetTimeTexts
import io.github.tbgardner.fitness.acceptance.ui.support.SetsWithoutNumbersTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.anyDropControlShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOff
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOn
import io.github.tbgardner.fitness.acceptance.ui.support.assertLinkIconIsAButton
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoDropControl
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoNumberAtSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoTimeBetweenSets
import io.github.tbgardner.fitness.acceptance.ui.support.assertSameBox
import io.github.tbgardner.fitness.acceptance.ui.support.assertSetShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertTimeBetweenSets
import io.github.tbgardner.fitness.acceptance.ui.support.backSquatOf
import io.github.tbgardner.fitness.acceptance.ui.support.chooseButtonNamed
import io.github.tbgardner.fitness.acceptance.ui.support.closeHintIfShown
import io.github.tbgardner.fitness.acceptance.ui.support.dumbbellFlyOf
import io.github.tbgardner.fitness.acceptance.ui.support.fieldBox
import io.github.tbgardner.fitness.acceptance.ui.support.fill
import io.github.tbgardner.fitness.acceptance.ui.support.finishSet
import io.github.tbgardner.fitness.acceptance.ui.support.hasButtonNamed
import io.github.tbgardner.fitness.acceptance.ui.support.limeToSetAbove
import io.github.tbgardner.fitness.acceptance.ui.support.lineStripOf
import io.github.tbgardner.fitness.acceptance.ui.support.markAsDrop
import io.github.tbgardner.fitness.acceptance.ui.support.moveClock
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openExerciseIfClosed
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.previousBox
import io.github.tbgardner.fitness.acceptance.ui.support.repsOf
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkoutWithSetTimes
import io.github.tbgardner.fitness.acceptance.ui.support.setCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.setOf
import io.github.tbgardner.fitness.acceptance.ui.support.setTime
import io.github.tbgardner.fitness.acceptance.ui.support.startWorkoutWith
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.acceptance.ui.support.weightOf
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Sets without numbers, drops that show where they belong (CP-010/US-9), and the names of the link icon and the plus (CP-010/US-5.AC-5,
 * US-6.AC-5); TST-010 TC-5.5.1, TC-6.5.1, TC-9.1.1, TC-9.2.1, TC-9.2.2, TC-9.3.1 and TC-9.3.2, level ui: the shared screens, a faked API,
 * a set clock, in-memory stores that outlive the app's composition and every hint shown, except in TC-6.5.1 (a case of US-6). The words
 * are those of ARCH-010 §3.2. What is drawn (no number, a line to the set above, the indent) is read from the window's pixels and the
 * places of the nodes. Until the implementing tasks of PLAN-010 are merged these tests fail because the behaviour is missing. A case
 * with examples is one test per example row, each with the case ID in its name.
 */
class SetsWithoutNumbersUiTest {
    private val squat = Lift.BACK_SQUAT
    private val account = RestNow.ACCOUNT
    private val day = "2026-12-28"
    private val workoutTime = "18:00"

    private fun api() = DraftApi().also {
        it.rest.seed(account, timerOn = true)
        it.extraExercises += listOf(RestExercises.dumbbellFly, RestExercises.latPulldown)
    }

    private suspend fun ComposeUiTest.openApp(
        api: DraftApi,
        clock: SetClock = SetClock(RestNow.AT),
        width: Int? = null,
        height: Int? = null,
        phone: Phone = Phone(),
    ): RestartableApp {
        val app = RestartableApp(this, widthDp = width, heightDp = height)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), api.client(account), clock = clock)
        return app
    }

    /** The user saves the workout and waits until the app sent it. */
    private fun ComposeUiTest.saveAndWait(api: DraftApi) {
        saveWorkout()
        waitUntil("the workout is saved", 5_000) { api.saveCalls >= 1 }
    }

    /** The user opens the saved workout of 2026-12-28 at 18:00 from the calendar's day view, and the exercise [lift]. */
    private fun ComposeUiTest.openSavedWorkout(lift: Lift = squat) {
        openDay(day)
        openWorkoutAt(workoutTime)
        openExerciseIfClosed(lift.name)
        waitForField(lift.reps(1))
    }

    // ---- US-5.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_5_5_1 the plus below the sets is named Add set to Back Squat and adds a third, empty set`() = runComposeUiTest {
        // Given Back Squat with 2 sets, without the keyboard
        openApp(api())
        startWorkoutWith(squat, 2)
        assertEquals(2, setCountOf(squat.name), "the sets of Back Squat")

        // When the user chooses the plus below the sets
        // Then its name is "Add set to Back Squat"
        val name = WorkoutTexts.addSet(squat.name)
        assertTrue(hasButtonNamed(name), "the plus below the sets is a button named \"$name\"")
        chooseButtonNamed(name)

        // And Back Squat has a third, empty set
        assertEquals(3, setCountOf(squat.name), "the sets of Back Squat")
        assertSetShown(squat, 3)
        assertEquals("", repsOf(squat, 3), "reps of set 3")
        assertEquals("", weightOf(squat, 3), "weight of set 3")
    }

    // ---- US-6.AC-5 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_6_5_1 a screen reader reads the link icon of set 2 as a button, first off, then on`() = runComposeUiTest {
        // Given Back Squat with 2 sets (a phone on which no hint was shown: TST-010 strategy ui, the cases of US-6)
        openApp(api(), phone = Phone.withoutHints())
        startWorkoutWith(squat, 2)
        val name = DropTexts.dropOf(squat.name, 2)
        assertEquals("Back Squat set 2 is a drop of set 1", name)

        // When a screen reader reads the link icon of the second set, before it is chosen
        // Then it reads "Back Squat set 2 is a drop of set 1", a button, off
        closeHintIfShown(SetsWithoutNumbersTexts.DROP_HINT)
        assertLinkIconIsAButton(squat, 2, on = false)

        // When it is chosen and the screen reader reads it again
        markAsDrop(squat.name, 2)

        // Then it reads "Back Squat set 2 is a drop of set 1", a button, on
        assertLinkIconIsAButton(squat, 2, on = true)
    }

    // ---- US-9.AC-1 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_9_1_1 the sets of a saved workout are shown in the order they were entered, without a number`() = runComposeUiTest {
        // Given Back Squat with 5 × 100, 5 × 105 and 5 × 110
        val api = api()
        openApp(api, width = PhoneScreen.LARGE_WIDTH, height = 740)
        startWorkoutWith(squat, 3)
        fill(squat, 1, "5", "100")
        fill(squat, 2, "5", "105")
        fill(squat, 3, "5", "110")

        // When the user saves the workout and opens it and the exercise again
        saveAndWait(api)
        openSavedWorkout()

        // Then the sets are shown in this order
        assertEquals(listOf("5" to "100", "5" to "105", "5" to "110"), (1..3).map { repsOf(squat, it) to weightOf(squat, it) }, "the sets")
        val tops = (1..3).map { fieldBox(squat.reps(it))!!.top.value }
        assertTrue(tops[0] < tops[1] && tops[1] < tops[2], "set 1, set 2 and set 3 are drawn from the top down: $tops")
        // without a number
        (1..3).forEach { assertNoNumberAtSet(squat, it) }
        // a screen reader reads "Back Squat set 2 reps" for the second one
        val readAs = "Back Squat set 2 reps"
        assertTrue(
            onAllNodes(hasSetTextAction()).fetchSemanticsNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(readAs) ||
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == readAs }
            },
            "a field is read as \"$readAs\"",
        )
        assertEquals("5", repsOf(squat, 2), "the field read as \"$readAs\" holds the reps of the second set")
    }

    // ---- US-9.AC-2 -------------------------------------------------------------------------------------------------------------

    /** The user's earlier workout of Back Squat: 8 × 60 and 6 × 40, so that each set has a previous performance to move. */
    private fun apiWithEarlierSets() = api().also {
        it.derivePrevious = true
        it.workouts += savedWorkout(
            "00000000-0000-4000-8000-000000000912",
            "2026-12-08T08:00:00+02:00",
            Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
            sets = listOf(SetDto(8, 60.0), SetDto(6, 40.0)),
        )
    }

    private fun tapTheLinkIconTwice(width: Int, height: Int) = runComposeUiTest {
        // Given an exercise with the sets 8 × 60 and 6 × 40 on a phone of the width shown
        openApp(apiWithEarlierSets(), width = width, height = height)
        startWorkoutWith(squat, 2)
        fill(squat, 1, "8", "60")
        fill(squat, 2, "6", "40")
        waitUntil("the previous performance of set 2 is shown", 5_000) {
            onAllNodes(hasContentDescription(ExerciseTexts.previousOfSet(2)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val previousBefore = previousBox(2)
        val strip = lineStripOf(2)
        val fieldsBefore = listOf(1, 2).flatMap { listOf(fieldBox(squat.reps(it))!!, fieldBox(squat.weight(it))!!) }
        assertDropOff(squat.name, 2)
        val limeBefore = limeToSetAbove(squat, 2, strip)

        // When the user taps the link icon of the second set
        markAsDrop(squat.name, 2)

        // Then its previous performance stands further right
        assertTrue(
            previousBox(2).left > previousBefore.left,
            "the previous performance of set 2 stands further right: it stood at ${previousBefore.left} and stands at ${previousBox(
                2,
            ).left}",
        )
        // a line joins it to the first set
        assertTrue(
            limeToSetAbove(squat, 2, strip) > limeBefore,
            "a line of the accent colour joins set 2 to set 1: ${limeToSetAbove(
                squat,
                2,
                strip,
            )} pixels in the gap, where there were $limeBefore",
        )
        // the icon is shown as on
        assertDropOn(squat.name, 2)
        // and the fields of both sets start at the same places as before
        val fieldsOn = listOf(1, 2).flatMap { listOf(fieldBox(squat.reps(it))!!, fieldBox(squat.weight(it))!!) }
        fieldsBefore.zip(fieldsOn).forEachIndexed { i, (before, now) -> assertSameBox(before, now, "field ${i + 1} of the two sets") }

        // When they tap it again
        markAsDrop(squat.name, 2)

        // Then all is as at first
        assertEquals(previousBefore, previousBox(2), "the previous performance of set 2 stands where it stood")
        assertEquals(limeBefore, limeToSetAbove(squat, 2, strip), "the line between set 2 and set 1 is gone again")
        assertDropOff(squat.name, 2)
        val fieldsOff = listOf(1, 2).flatMap { listOf(fieldBox(squat.reps(it))!!, fieldBox(squat.weight(it))!!) }
        fieldsBefore.zip(fieldsOff).forEachIndexed { i, (before, now) -> assertSameBox(before, now, "field ${i + 1} of the two sets") }
    }

    @Test
    fun `tst_010_tc_9_2_1 on a phone 440 dp wide the link icon indents the previous performance and joins it to the set above`() =
        tapTheLinkIconTwice(PhoneScreen.LARGE_WIDTH, PhoneScreen.LARGE_HEIGHT)

    @Test
    fun `tst_010_tc_9_2_1 on a phone 360 dp wide the link icon indents the previous performance and joins it to the set above`() =
        tapTheLinkIconTwice(PhoneScreen.SMALL_WIDTH, PhoneScreen.SMALL_HEIGHT)

    @Test
    fun `tst_010_tc_9_2_2 the first set of an exercise with one set has no link icon`() = runComposeUiTest {
        // Given an exercise with one set
        openApp(api())
        startWorkoutWith(squat, 1)
        assertEquals(1, setCountOf(squat.name), "the sets of Back Squat")

        // When the user looks for a link icon
        // Then the first set has none
        assertNoDropControl(squat.name, 1)
        assertEquals(false, anyDropControlShown(), "a link icon is shown")
    }

    // ---- US-9.AC-3 -------------------------------------------------------------------------------------------------------------

    @Test
    fun `tst_010_tc_9_3_1 a saved workout says 3 20 since the last set at set 2 and 3 30 since the last set at set 3, nothing at set 1`() =
        runComposeUiTest {
            // Given a current workout with the rest timer on, in which the user finished set 1 of Back Squat at 18:00:00, set 2 at
            // 18:03:20 and set 3 at 18:06:50
            val clock = SetClock(RestNow.AT)
            val api = api()
            openApp(api, clock)
            startWorkoutWith(squat, 3)
            finishSet(squat, 1, "5", "100")
            moveClock(clock, 200.seconds)
            finishSet(squat, 2, "5", "105")
            moveClock(clock, 210.seconds)
            finishSet(squat, 3, "5", "110")

            // When they save the workout and open it again
            saveAndWait(api)
            openSavedWorkout()

            // Then "3:20 since the last set" stands between the first and the second set, "3:30 since the last set" between the
            // second and the third, and nothing above the first
            assertNoTimeBetweenSets(squat, 1)
            assertTimeBetweenSets(squat, 2, SetTimeTexts.sinceTheLastSet("3:20"))
            assertTimeBetweenSets(squat, 3, SetTimeTexts.sinceTheLastSet("3:30"))
        }

    @Test
    fun `tst_010_tc_9_3_2 the first set of Dumbbell Fly shows 3 10 since the last set of Back Squat`() = runComposeUiTest {
        // Given a saved workout whose last set of Back Squat was finished at 18:06:50 and whose first set of Dumbbell Fly was
        // finished at 18:10:00
        val api = api().also {
            it.workouts += savedWorkoutWithSetTimes(
                "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e92",
                backSquatOf(setOf(100.0, setTime(18, 0, 0)), setOf(105.0, setTime(18, 3, 20)), setOf(110.0, setTime(18, 6, 50))),
                dumbbellFlyOf(setOf(20.0, setTime(18, 10, 0))),
            )
        }
        openApp(api)

        // When the user opens Dumbbell Fly in it
        openDay(day)
        openWorkoutAt(workoutTime)
        openExerciseIfClosed(SavedLifts.dumbbellFly.name)
        waitForField(SavedLifts.dumbbellFly.reps(1))

        // Then the set shows 3:10 and says that it is since the last set of Back Squat
        assertTimeBetweenSets(SavedLifts.dumbbellFly, 1, SetTimeTexts.sinceLastSetOf("3:10", FakeExercises.BACK_SQUAT))
    }
}

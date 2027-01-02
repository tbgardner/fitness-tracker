@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.drops

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.CardApi
import io.github.tbgardner.fitness.acceptance.ui.support.DropTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.PhoneScreen
import io.github.tbgardner.fitness.acceptance.ui.support.SwipeDistance
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.anyDropControlShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertBinShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOff
import io.github.tbgardner.fitness.acceptance.ui.support.assertDropOn
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoDropControl
import io.github.tbgardner.fitness.acceptance.ui.support.assertSet
import io.github.tbgardner.fitness.acceptance.ui.support.enterSets
import io.github.tbgardner.fitness.acceptance.ui.support.loadAppMessages
import io.github.tbgardner.fitness.acceptance.ui.support.markAsDrop
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.setCountOf
import io.github.tbgardner.fitness.acceptance.ui.support.startCardApp
import io.github.tbgardner.fitness.acceptance.ui.support.startHistoryApp
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.swipeSet
import io.github.tbgardner.fitness.acceptance.ui.support.waitForField
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime

/**
 * Drop sets on the log-workout screen (CP-005/US-5.AC-1, AC-3, AC-4, AC-5, AC-6), on the shared screens with the API faked
 * (TST-005 strategy ui). The clock is 2026-12-25 18:05. A new workout has no control that removes a set, so the removal cases
 * (TC-5.5.1, TC-5.6.1) start from the saved workout of the drop set and edit it, where "Remove <exercise> set <n>" is. On a phone
 * that is the bin behind the set's row, reached with a short swipe to the left (ARCH-010 D-6).
 */
class DropSetUiTest {
    private val lat = "Lat Pulldown"

    /** A new workout with Lat Pulldown and the sets [sets] (weight to reps). */
    private suspend fun androidx.compose.ui.test.ComposeUiTest.newWorkoutWith(sets: List<Pair<Int, Int>>) {
        startCardApp(CardApi())
        startNewWorkout()
        addExercise(lat)
        enterSets(lat, sets)
    }

    /** A saved Lat Pulldown of 2026-12-01 with 8 × 60, 6 × 40 and 5 × 30 as a drop set, opened for editing. */
    private suspend fun androidx.compose.ui.test.ComposeUiTest.openSavedDropSet() {
        val api = FakeHistoryApi(
            workouts = mutableListOf(
                savedWorkout(
                    "00000000-0000-4000-8000-000000000501",
                    "2026-12-01T17:00:00+02:00",
                    Triple("lat-pulldown", lat, MuscleGroup.BACK),
                    sets = listOf(SetDto(8, 60.0), SetDto(6, 40.0, drop = true), SetDto(5, 30.0, drop = true)),
                ),
            ),
        )
        loadAppMessages()
        startHistoryApp(api, FixedTime.DRAFT_NOW, widthDp = PhoneScreen.LARGE_WIDTH)
        openScreen(HistoryTexts.CALENDAR)
        openDay("2026-12-01")
        openWorkoutAt("17:00")
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
        waitForField(WorkoutTexts.reps(lat, 3))
    }

    /**
     * The bin of set [set] is drawn after the short swipe. Until PLAN-010/TASK-25 is merged the app has no bin: then the only control of
     * that name is the text button under the set, and this accepts it (FLC-204). Once a bin is in the accessibility tree, where D-6 keeps
     * it for every set, it must be drawn. After TASK-25 this can be [assertBinShown] alone.
     */
    private fun androidx.compose.ui.test.ComposeUiTest.assertBinOrTextButtonShown(set: Int) {
        val name = DropTexts.removeSet(lat, set)
        val bins = onAllNodes(hasContentDescription(name), useUnmergedTree = true).fetchSemanticsNodes()
        val textButtons = onAllNodes(hasText(name), useUnmergedTree = true).fetchSemanticsNodes()
        if (bins.isEmpty() && textButtons.size == 1) return
        assertBinShown(lat, set)
    }

    @Test
    fun `tst_005_tc_5_3_1 taking the mark off set 2 makes it a set of its own with 6 × 40`() = runComposeUiTest {
        // Given 8 × 60 and its drop 6 × 40
        newWorkoutWith(listOf(60 to 8, 40 to 6))
        markAsDrop(lat, 2)
        assertDropOn(lat, 2)

        // When the user takes the mark off set 2
        markAsDrop(lat, 2)

        // Then set 2 is a set of its own with 6 × 40
        assertDropOff(lat, 2)
        assertEquals(2, setCountOf(lat), "the sets of $lat")
        assertSet(lat, 2, 6, 40)
        assertSet(lat, 1, 8, 60)
    }

    @Test
    fun `tst_005_tc_5_4_1 the first set of an exercise has no way to mark it as a drop`() = runComposeUiTest {
        // Given Lat Pulldown with one set, 8 × 60
        newWorkoutWith(listOf(60 to 8))

        // When the user looks at set 1
        // Then there is no way to mark it as a drop
        assertEquals(1, setCountOf(lat), "the sets of $lat")
        assertNoDropControl(lat, 1)
        assertEquals(false, anyDropControlShown(), "a drop button is shown")
    }

    @Test
    fun `tst_005_tc_5_5_1 removing set 2 of a drop set makes the former set 3 set 2 and a drop of set 1`() = runComposeUiTest {
        // Given a drop set of 8 × 60, 6 × 40 and 5 × 30
        openSavedDropSet()

        // When the user swipes set 2 a little and taps its bin
        swipeSet(lat, 2, SwipeDistance.SHORT)
        assertBinOrTextButtonShown(2)
        pressControl(DropTexts.removeSet(lat, 2))

        // Then the sets are 8 × 60 and, as set 2 and a drop of set 1, 5 × 30
        assertEquals(2, setCountOf(lat), "the sets of $lat")
        assertSet(lat, 1, 8, 60)
        assertSet(lat, 2, 5, 30)
        assertNoDropControl(lat, 1)
        assertDropOn(lat, 2)
    }

    @Test
    fun `tst_005_tc_5_6_1 removing set 1 of a drop set makes the former set 2 set 1 and no drop`() = runComposeUiTest {
        // Given a drop set of 8 × 60, 6 × 40 and 5 × 30
        openSavedDropSet()

        // When the user swipes set 1 a little and taps its bin
        swipeSet(lat, 1, SwipeDistance.SHORT)
        assertBinOrTextButtonShown(1)
        pressControl(DropTexts.removeSet(lat, 1))

        // Then set 1 is 6 × 40 and no drop
        assertEquals(2, setCountOf(lat), "the sets of $lat")
        assertSet(lat, 1, 6, 40)
        assertNoDropControl(lat, 1)
        // Set 2 is 5 × 30 and a drop of it
        assertSet(lat, 2, 5, 30)
        assertDropOn(lat, 2)
    }
}

@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.ScreenWithTopBar
import io.github.tbgardner.fitness.app.ui.TopBarMenuEntry
import io.github.tbgardner.fitness.app.ui.TopBarSpec
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Smoke tests of the shared helpers of PLAN-010/TASK-6 (no case id): they press each control wherever the screen has it. First on the
 * workout screen, where "Discard workout" and "Delete workout" are entries of the top bar's menu and "Remove <exercise>" is the
 * exercise's control; then on a small screen of the test's own with the top bar of UXD-010, where the exercise is first closed.
 */
class WorkoutControlsSmokeTest {
    private val bench = FakeExercises.BENCH_PRESS
    private val now = Instant.parse("2027-03-10T16:00:00Z")

    private fun savedApi() = FakeHistoryApi(
        workouts = mutableListOf(
            savedWorkout(
                "00000000-0000-4000-8000-000000000101",
                "2027-03-03T17:00:00+02:00",
                Triple("barbell-bench-press", bench, MuscleGroup.CHEST),
                sets = listOf(SetDto(reps = 10, weightKg = 60.0)),
            ),
        ),
    )

    @Test
    fun `harness smoke test the helpers press today's buttons`() = runComposeUiTest {
        startHistoryApp(savedApi(), now)

        // A saved workout: Remove <exercise> is the exercise's control, Delete workout an entry of the top bar's menu; the helpers
        // press each one wherever the screen has it
        openScreen(HistoryTexts.CALENDAR)
        openDay("2027-03-03")
        openWorkoutAt("17:00")
        pressRemoveExercise(bench)
        assertEquals(0, onAllNodes(named(WorkoutTexts.addSet(bench))).fetchSemanticsNodes().size, "the exercise was removed")
        pressDeleteWorkout()
        assertShownText(HistoryTexts.deletionDate(3, "March", 2027))

        // Discard workout of a new one
        pressControl(HistoryTexts.CANCEL)
        openScreen(HistoryTexts.CALENDAR)
        startNewWorkout()
        addExercise(bench)
        pressDiscardWorkout()
        assertDiscardQuestionShown()
    }

    private class Taken {
        val presses = mutableListOf<String>()
    }

    @Test
    fun `harness smoke test the helpers open a menu or a closed exercise first`() = runComposeUiTest {
        val taken = Taken()
        setContent {
            ProvideAppTheme {
                var open by remember { mutableStateOf(false) }
                val menu = listOf("Discard workout", "Delete workout", "Discard changes").map { entry ->
                    TopBarMenuEntry(AppIcon.Back, entry, { taken.presses += entry }, removesForGood = entry == "Delete workout")
                }
                ScreenWithTopBar(TopBarSpec(title = "Edit workout", onBack = { taken.presses += "Back" }, menu = menu)) {
                    Column {
                        if (!open) {
                            // A closed exercise: a card that is a button and says that it is collapsed
                            BasicText(
                                bench,
                                Modifier.clickable(role = Role.Button) { open = true }.semantics { stateDescription = "Collapsed" },
                            )
                        } else {
                            IconButton(AppIcon.More, WorkoutControlTexts.moreFor(bench), { taken.presses += "More for" })
                        }
                    }
                }
            }
        }
        waitForIdle()
        assertTrue(isExerciseClosed(bench), "the exercise is closed")

        pressDiscardWorkout()
        pressDeleteWorkout()
        pressDiscardChanges()
        assertEquals(listOf("Discard workout", "Delete workout", "Discard changes"), taken.presses, "each entry of the menu was pressed")

        openExerciseIfClosed(bench)
        assertTrue(!isExerciseClosed(bench), "the closed exercise was opened")
        assertTrue(hasControl(WorkoutControlTexts.moreFor(bench)), "its menu icon is there")

        pressBackIcon()
        assertEquals("Back", taken.presses.last())
    }
}

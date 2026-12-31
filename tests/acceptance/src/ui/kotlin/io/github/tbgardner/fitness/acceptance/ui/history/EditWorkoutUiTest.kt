@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeExercises
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.TopBarTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.addSet
import io.github.tbgardner.fitness.acceptance.ui.support.assertButtonShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageShownAs
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.enterSet
import io.github.tbgardner.fitness.acceptance.ui.support.fieldShowsError
import io.github.tbgardner.fitness.acceptance.ui.support.hasControl
import io.github.tbgardner.fitness.acceptance.ui.support.newMessagesAfter
import io.github.tbgardner.fitness.acceptance.ui.support.openDay
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.openWorkoutAt
import io.github.tbgardner.fitness.acceptance.ui.support.pressAlertOk
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.pressDeleteWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.pressRemoveExercise
import io.github.tbgardner.fitness.acceptance.ui.support.replaceValue
import io.github.tbgardner.fitness.acceptance.ui.support.saveWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startHistoryApp
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Editing and deleting a saved workout (SPEC-001/US-10.AC-1, AC-3, US-11.AC-2), on the shared screens with the Cognito client
 * and the API faked (TST-001 levels: ui). Time is 10 March 2027, 18:00 at UTC+2. The saved workout is dated 3 March 2027, 17:00.
 * The date field takes "yyyy-MM-dd HH:mm" (PLAN-001/TASK-21 Q-TASK-21-1 proposal). The labels are in HistoryTexts.
 */
class EditWorkoutUiTest {
    private val now = Instant.parse("2027-03-10T16:00:00Z")
    private val bench = FakeExercises.BENCH_PRESS

    private fun api() = FakeHistoryApi(
        workouts =
        mutableListOf(
            savedWorkout(
                "00000000-0000-4000-8000-000000000101",
                "2027-03-03T17:00:00+02:00",
                Triple("barbell-bench-press", bench, MuscleGroup.CHEST),
                sets = listOf(SetDto(reps = 10, weightKg = 60.0)),
            ),
        ),
    )

    private fun androidx.compose.ui.test.ComposeUiTest.openSavedWorkout() {
        openScreen(HistoryTexts.CALENDAR)
        openDay("2027-03-03")
        openWorkoutAt("17:00")
        assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
    }

    @Test
    fun `tc_10_1_2 editing a set to 101 reps or moving the date to tomorrow blocks saving with the messages of logging`() =
        runComposeUiTest {
            // Given a saved workout
            val api = api()
            startHistoryApp(api, now)
            openSavedWorkout()

            // When a set is edited to 101 reps
            val repsField = WorkoutTexts.reps(bench, 1)
            // (without the two texts that any unsaved change to a saved workout brings up, UXD-005 §3: they are no messages of the save)
            val editRepsMessages = newMessagesAfter {
                replaceValue(repsField, "101")
                saveWorkout()
            } - setOf("This workout has unsaved changes.", "Discard changes")
            // Then saving is blocked: the field shows an error and nothing is sent
            assertTrue(fieldShowsError(repsField), "the reps field shows an error")
            assertEquals(0, api.updateCalls, "nothing was sent to the API for 101 reps")

            // When the reps are put right and the date is moved to tomorrow (11 March 2027, 18:00)
            replaceValue(repsField, "10")
            replaceValue(WorkoutTexts.DATE_TIME, "2027-03-11 18:00")
            saveWorkout()

            // Then saving is blocked with "Workouts can't be dated in the future" and nothing is sent
            assertMessageShownAs(HistoryTexts.FUTURE_DATE)
            assertEquals(0, api.updateCalls, "nothing was sent to the API for a date in the future")
            // an alert that says it is closed first (CP-010/US-3.AC-4)
            if (hasControl(TopBarTexts.OK)) pressAlertOk()

            // And the messages are the same as when logging: the new-workout screen shows the same for the same input
            openScreen(HistoryTexts.CALENDAR)
            startNewWorkout()
            addExercise(bench)
            addSet(bench)
            val logRepsMessages = newMessagesAfter {
                enterSet(bench, 1, 101, "60")
                saveWorkout()
            }
            assertTrue(fieldShowsError(repsField), "the reps field shows an error when logging")
            assertEquals(logRepsMessages, editRepsMessages, "101 reps gives the same messages when logging and when editing")
            replaceValue(WorkoutTexts.DATE_TIME, "2027-03-11 18:00")
            replaceValue(repsField, "10")
            saveWorkout()
            assertMessageShownAs(HistoryTexts.FUTURE_DATE)
        }

    @Test
    fun `tc_10_3_1 removing the only exercise blocks saving and offers to delete the workout`() = runComposeUiTest {
        // Given a saved workout with one exercise
        val api = api()
        startHistoryApp(api, now)
        openSavedWorkout()

        // When the user removes that exercise
        pressRemoveExercise(bench)
        assertTrue(!shown(HistoryTexts.DELETE_INSTEAD), "the offer to delete instead is not there before saving")
        saveWorkout()

        // Then saving is blocked: nothing is sent to the API
        assertEquals(0, api.updateCalls, "nothing was sent to the API")
        // and the user is offered to delete the workout instead: an offer that the blocked save brought up
        assertButtonShown(HistoryTexts.DELETE_INSTEAD)
        assertEquals(0, api.deleteCalls, "the workout was only offered for deletion, not deleted")
    }

    @Test
    fun `tc_11_2_1 Delete workout asks for a confirmation showing the date and Cancel keeps the workout`() = runComposeUiTest {
        // Given a workout dated 3 March
        val api = api()
        startHistoryApp(api, now)
        openSavedWorkout()

        // When the user chooses Delete workout
        pressDeleteWorkout()

        // Then a confirmation showing 3 March appears, and nothing is deleted yet
        val date = HistoryTexts.deletionDate(3, "March", 2027)
        assertShownText(date)
        assertButtonShown(HistoryTexts.CANCEL)
        assertEquals(0, api.deleteCalls, "nothing is deleted before the user confirms")

        // When the user chooses Cancel
        pressControl(HistoryTexts.CANCEL)

        // Then the confirmation is gone and the workout still exists: Cancel deleted nothing
        waitUntil("the confirmation is closed", 5_000) {
            onAllNodes(hasText(HistoryTexts.CANCEL) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(0, api.deleteCalls, "Cancel did not delete the workout")
    }
}

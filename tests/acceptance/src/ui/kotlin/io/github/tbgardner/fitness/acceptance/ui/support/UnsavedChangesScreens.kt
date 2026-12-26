@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.draft.UserDrafts
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of unsaved changes, "Log out", two users on one device and account deletion (CP-005/US-1.AC-5 to AC-10,
 * US-3.AC-8; TST-005 TC-1.5.1 to TC-1.10.1, TC-3.8.1, TC-3.8.2) find things. Every word is one of ARCH-005 §3.2: the day cell's
 * part ", Unsaved changes", "Discard changes" with its confirmation "Discard your changes?", "Save your other changes first?" with
 * "Save changes", "Discard changes" and "Cancel", and "Log out and discard your workout?" with "Log out and discard". The words of
 * the deletion dialog are those of AccountTexts.
 *
 * Every Given is built through the screens: the unfinished workout is entered and left, the unsaved change is typed into a saved
 * workout and left. Nothing is written to the draft store by the tests; they only read it afterwards (NFR-4).
 */
object UnsavedTexts {
    const val UNSAVED_CHANGES = "Unsaved changes"
    const val DISCARD_CHANGES = "Discard changes"
    const val SAVE_CHANGES = "Save changes"
    const val DISCARD_CHANGES_HEADING = "Discard your changes?"
    const val OTHER_CHANGES_HEADING = "Save your other changes first?"
    const val LOG_OUT_HEADING = "Log out and discard your workout?"
    const val LOG_OUT_AND_DISCARD = "Log out and discard"
    const val CANCEL = "Cancel"
    const val CONFIRM_DELETION = "Confirm deletion" // the confirmation of "Delete workout" (DES-001 §3.2)
    const val CHANGED_SET = "5 × 105"
    const val SAVED_SET = "5 × 100"
    const val DATE_TIME_OF_UNFINISHED = "2026-12-25 18:05"
}

private val BACK_SQUAT = Lift.BACK_SQUAT

/** A saved Back Squat workout of [date] at [time] (UTC+2) with one set of [reps] × [weight]. */
fun savedBackSquat(id: String, date: String, time: String, reps: Int, weight: Double): WorkoutDto = savedWorkout(
    id,
    "${date}T$time:00+02:00",
    Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
    sets = listOf(SetDto(reps = reps, weightKg = weight)),
)

/** An unfinished workout with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05, entered and left (the user goes to PRs and back). */
fun ComposeUiTest.enterUnfinishedWorkoutAndLeave() {
    startWorkoutWith(BACK_SQUAT, sets = 2)
    fill(BACK_SQUAT, 1, "5", "100")
    fill(BACK_SQUAT, 2, "5", "105")
    replaceValue(WorkoutTexts.DATE_TIME, UnsavedTexts.DATE_TIME_OF_UNFINISHED)
    leaveWorkout()
}

/** The user leaves the workout screen by choosing "PRs" and then "Calendar" in the navigation bar. */
fun ComposeUiTest.leaveWorkout() {
    openScreen(HistoryTexts.PRS)
    openScreen(HistoryTexts.CALENDAR)
}

/** Chooses "Continue workout" on the calendar. */
fun ComposeUiTest.continueWorkout() {
    waitUntil("the \"${SaveTexts.CONTINUE_WORKOUT}\" button is shown", 5_000) {
        onAllNodes(hasText(SaveTexts.CONTINUE_WORKOUT) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    }
    onNode(hasText(SaveTexts.CONTINUE_WORKOUT) and hasClickAction()).performClick()
    waitForIdle()
    scanAccessibility()
}

/** The workout of the unfinished-workout cases is open with Back Squat, 5 × 100 and 5 × 105, dated 2026-12-25 18:05. */
fun ComposeUiTest.assertUnfinishedWorkoutOpen() {
    assertOnWorkoutScreen()
    assertShownText(FakeExercises.BACK_SQUAT)
    waitForField(BACK_SQUAT.reps(2))
    assertEquals("5", repsOf(BACK_SQUAT, 1), "reps of set 1")
    assertEquals("100", weightOf(BACK_SQUAT, 1), "weight of set 1")
    assertEquals("5", repsOf(BACK_SQUAT, 2), "reps of set 2")
    assertEquals("105", weightOf(BACK_SQUAT, 2), "weight of set 2")
    assertEquals(UnsavedTexts.DATE_TIME_OF_UNFINISHED, valueOf(WorkoutTexts.DATE_TIME), "the date and time")
}

/** Opens the saved workout of [date] at [time] from the calendar. */
fun ComposeUiTest.openSavedWorkoutOf(date: String, time: String) {
    openDay(date)
    openWorkoutAt(time)
    assertButtonShown(WorkoutTexts.SAVE_WORKOUT)
}

/** Opens the saved Back Squat workout of [date] at [time], changes its set to [reps] × [weight], and leaves it without saving. */
fun ComposeUiTest.changeSavedSetAndLeave(date: String, time: String, reps: String, weight: String) {
    openSavedWorkoutOf(date, time)
    fill(BACK_SQUAT, 1, reps, weight)
    leaveWorkout()
}

/** Presses a button of the dialog that is open: when the screen has another button with that text, the dialog's is the last. */
fun ComposeUiTest.pressDialogButton(label: String) {
    waitUntil("the dialog's \"$label\" is shown", 5_000) {
        onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    }
    onAllNodes(hasText(label) and hasClickAction()).onLast().performClick()
    waitForIdle()
    scanAccessibility()
}

/** Chooses "Log out" on Profile; the question that asks to confirm is then shown. */
fun ComposeUiTest.chooseLogOut() {
    openScreen(NavigationTexts.PROFILE)
    pressControl(AuthTexts.LOG_OUT)
}

/** Waits until the screen shows [text]. */
fun ComposeUiTest.waitForText(text: String) {
    waitUntil("\"$text\" is shown", 5_000) { shown(text) }
}

/** The day [isoDate] says that its workout has unsaved changes: in its cell's label and in the text above its sets. */
fun ComposeUiTest.assertSaysUnsavedChanges(isoDate: String) {
    assertTrue(
        cellStateParts(isoDate).orEmpty().contains(UnsavedTexts.UNSAVED_CHANGES),
        "the cell of $isoDate says \"${UnsavedTexts.UNSAVED_CHANGES}\": ${cellStateParts(isoDate)}",
    )
    assertTrue(textCount(UnsavedTexts.UNSAVED_CHANGES) >= 1, "the day shows \"${UnsavedTexts.UNSAVED_CHANGES}\" above its sets")
}

/** No day of the calendar says that its workout has unsaved changes. */
fun ComposeUiTest.assertNoDaySaysUnsavedChanges() {
    val days = dayCellParts().filterValues { it.contains(UnsavedTexts.UNSAVED_CHANGES) }.keys
    assertTrue(days.isEmpty(), "no day says \"${UnsavedTexts.UNSAVED_CHANGES}\": $days")
    assertEquals(0, textCount(UnsavedTexts.UNSAVED_CHANGES), "no text says \"${UnsavedTexts.UNSAVED_CHANGES}\"")
}

/** The draft store holds nothing of [userId]: no unfinished workout and no unsaved changes. */
suspend fun RestartableApp.assertNothingKept(userId: String) {
    val drafts: UserDrafts = store.read(userId)
    assertNull(drafts.new, "no unfinished workout of $userId is kept")
    assertNull(drafts.edit, "no unsaved changes of $userId are kept")
}

@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the ui cases of "Go back" (CP-010/US-2; TST-010 TC-2.x.x) find things. Every word is one of ARCH-010 §3.2 or of the earlier
 * Architectures that §3.2 keeps: the icon "Back", the calendar's "Log workout" / "Continue workout", "Unsaved changes" and the line
 * "This workout has unsaved changes." (ARCH-005 §3.2), the questions "Discard this workout?" and "Confirm deletion". Where a screen is
 * "shown" is read from what only that screen has: Calendar has its month title and its start button, PRs has its entry marked in the
 * navigation bar, the workout has "Save workout".
 */
object GoingBackTexts {
    /** The line of a saved workout that holds unsaved changes (ARCH-005 §3.2, "Heading of an edit draft"). */
    const val WORKOUT_HAS_UNSAVED_CHANGES = "This workout has unsaved changes."
    const val DECEMBER_2026 = "December 2026"
}

/**
 * The icon of the top bar: a button named exactly "Back" (ARCH-010 §3.2). Only its accessibility label counts: the muscle group
 * "Back" is a filter named "Back filter" whose text is also "Back", and a picker row may list it as a group.
 */
private fun backIcon() = hasContentDescription(WorkoutControlTexts.BACK) and hasClickAction()

fun ComposeUiTest.hasBackIcon(): Boolean = onAllNodes(backIcon()).fetchSemanticsNodes().isNotEmpty()

/** The user chooses the back button of the top bar, and the screen settles. */
fun ComposeUiTest.pressTopBarBack() {
    assertTrue(hasBackIcon(), "the icon \"${WorkoutControlTexts.BACK}\" is on the screen")
    onNode(backIcon()).performClick()
    waitForIdle()
}

/** The workout screen is not on the screen: it has no "Save workout". */
fun ComposeUiTest.assertWorkoutScreenGone() {
    assertTrue(
        onAllNodes(named(WorkoutTexts.SAVE_WORKOUT)).fetchSemanticsNodes().isEmpty(),
        "the workout screen is gone: \"${WorkoutTexts.SAVE_WORKOUT}\" is not shown",
    )
}

/** No question is shown that asks to discard or to leave something: going back asked nothing. */
fun ComposeUiTest.assertNoQuestion() {
    listOf(
        UnfinishedTexts.DISCARD_HEADING,
        UnsavedTexts.DISCARD_CHANGES_HEADING,
        UnsavedTexts.OTHER_CHANGES_HEADING,
        UnsavedTexts.LOG_OUT_HEADING,
    ).forEach { assertNotShownText(it) }
}

/**
 * Calendar is shown at once: its month title and its start button are there when the press has returned, with no wait, and neither
 * the workout screen nor a question is.
 */
fun ComposeUiTest.assertCalendarShownAtOnce(startButton: String? = null) {
    assertWorkoutScreenGone()
    assertShownText(GoingBackTexts.DECEMBER_2026)
    startButton?.let { assertTrue(buttonCount(it) > 0, "Calendar's start button says \"$it\"") }
    assertNoQuestion()
}

/** PRs is shown: its entry is the marked one of the navigation bar, and the workout screen is gone. */
fun ComposeUiTest.assertPrsShown() {
    assertWorkoutScreenGone()
    assertMarkedEntry(NavigationTexts.PRS)
}

/** Whether the filter of [group] in the exercise picker is on (its state in the accessibility tree). */
fun ComposeUiTest.isFilterOn(group: MuscleGroup): Boolean =
    onAllNodes(hasContentDescription(ExerciseTexts.filter(group)), useUnmergedTree = false).fetchSemanticsNodes()
        .any { it.config.getOrNull(SemanticsProperties.Selected) == true }

/** The picker is shown with its search text [search] and the filter [group] on, and no exercise was added. */
fun ComposeUiTest.assertPickerAsLeft(search: String, group: MuscleGroup) {
    assertTrue(
        onAllNodes(hasSetTextAction() and hasContentDescriptionOrText(WorkoutTexts.SEARCH_EXERCISES)).fetchSemanticsNodes().isNotEmpty(),
        "the exercise picker's field \"${WorkoutTexts.SEARCH_EXERCISES}\" is shown",
    )
    assertTrue(hasBackIcon(), "the picker's top bar has the icon \"${WorkoutControlTexts.BACK}\"")
    assertEquals(search, valueOf(WorkoutTexts.SEARCH_EXERCISES), "the picker's search is as it was")
    assertTrue(isFilterOn(group), "the filter \"${ExerciseTexts.filter(group)}\" is still on")
}

/** The workout of the cases is on the screen: Back Squat only, set 1 of 5 × 100 (reps and weight). */
fun ComposeUiTest.assertBackSquatWorkoutUnchanged(exercisesAbsent: List<String> = emptyList()) {
    val lift = Lift.BACK_SQUAT
    assertOnWorkoutScreen()
    assertSetShown(lift, 1)
    assertEquals("5", repsOf(lift, 1), "set 1 has 5 reps")
    assertEquals("100", weightOf(lift, 1), "set 1 has 100 kg")
    assertSetShown(lift, 2, shown = false)
    exercisesAbsent.forEach { assertEntryCountOf(it, 0) }
}

/** The set of the cases, "5 × 105", is drawn in the workout the user changed. */
fun ComposeUiTest.assertSet105(lift: Lift = Lift.BACK_SQUAT) {
    assertEquals("5", repsOf(lift, 1), "set 1 has 5 reps")
    assertEquals("105", weightOf(lift, 1), "set 1 has 105 kg")
}

private fun hasContentDescriptionOrText(label: String) = hasText(label) or hasContentDescription(label)

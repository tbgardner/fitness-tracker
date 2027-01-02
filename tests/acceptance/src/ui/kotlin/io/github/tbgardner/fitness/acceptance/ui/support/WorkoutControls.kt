@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertTrue

/*
 * One place for every control of the workout screen that CP-010 moves (PLAN-010/TASK-6, ARCH-010 §3.2 and §8). A test names what
 * it wants to do; the helper finds out where the control is:
 *
 *  - "Discard workout", "Discard changes" and "Delete workout" are buttons of the screen today and entries of the top bar's menu
 *    ("More") after this change: the helper opens the menu first when there is one, else presses today's button;
 *  - "Remove <exercise>" is a button today and "Remove exercise" in the menu "More for <exercise>" of the open exercise after it;
 *  - an exercise that is closed (a card with the state "Collapsed") is opened first, so that the helper works on its sets.
 *
 * The existing tests keep their own calls until PLAN-010/TASK-7 moves them here; no helper reads a word that only the new
 * screen has without first checking that it is there.
 */
object WorkoutControlTexts {
    const val BACK = "Back"
    const val MORE = "More"
    const val REMOVE_SETS = "Remove sets"
    const val REMOVE_EXERCISE = "Remove exercise"
    const val DONE = "Done"
    const val COLLAPSED = "Collapsed"
    const val EXPANDED = "Expanded"
    const val UNDO = "Undo"

    fun moreFor(exercise: String) = "More for $exercise"
}

/** A control or text whose words are [label], as its text or as its accessibility label (an icon has only the label). */
internal fun named(label: String): SemanticsMatcher = hasText(label) or hasContentDescription(label)

/** Whether a control named [label] that can be pressed is on the screen now (the tree as a user's reader sees it). */
fun ComposeUiTest.hasControl(label: String): Boolean = onAllNodes(named(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

/** The card of a closed [exercise]: a button with its name and the state "Collapsed" (ARCH-010 §3.2). */
private fun closedExercise(exercise: String): SemanticsMatcher = named(exercise) and hasClickAction() and !hasSetTextAction() and
    SemanticsMatcher("is collapsed") { it.config.getOrNull(SemanticsProperties.StateDescription) == WorkoutControlTexts.COLLAPSED }

/** Whether the card of [exercise] is shown closed. The screen of today has no such card, so it is never true there. */
fun ComposeUiTest.isExerciseClosed(exercise: String): Boolean = onAllNodes(closedExercise(exercise)).fetchSemanticsNodes().isNotEmpty()

/** Opens [exercise] when it is shown closed; does nothing when it is open or the screen has no closed exercises. */
fun ComposeUiTest.openExerciseIfClosed(exercise: String) {
    if (!isExerciseClosed(exercise)) return
    // As a user scrolls to a card that lies below the fold before tapping it: a click outside the window reaches nothing.
    val card = onAllNodes(closedExercise(exercise))[0]
    try {
        card.performScrollTo()
    } catch (_: AssertionError) {
        // nothing around it scrolls: it is in view
    }
    card.performClick()
    waitForIdle()
}

/** Opens the closed exercise whose sets hold the field [label] ("<exercise name> set <n> reps"), when there is one. */
fun ComposeUiTest.openExerciseOfFieldIfClosed(label: String) {
    val name = label.substringBefore(" set ", missingDelimiterValue = "")
    if (name.isNotEmpty()) openExerciseIfClosed(name)
}

/**
 * Presses the entry [entry] of the menu that is open. A menu is drawn over the screen, so its entries are the last nodes with that
 * text.
 */
fun ComposeUiTest.pressMenuEntry(entry: String) {
    waitUntil("the menu entry \"$entry\" is shown", 5_000) {
        onAllNodes(named(entry) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    }
    onAllNodes(named(entry) and hasClickAction()).onLast().performClick()
    waitForIdle()
    scanAccessibility()
}

/** Opens the menu of the top bar, "More". Returns false and does nothing when the screen has no such icon (the screen of today). */
fun ComposeUiTest.openWorkoutMenu(): Boolean {
    if (!hasControl(WorkoutControlTexts.MORE)) return false
    onNode(named(WorkoutControlTexts.MORE) and hasClickAction()).performClick()
    waitForIdle()
    return true
}

/** Opens the menu of the open [exercise], "More for <exercise>"; false and nothing when the screen has none. */
fun ComposeUiTest.openExerciseMenu(exercise: String): Boolean {
    openExerciseIfClosed(exercise)
    val icon = WorkoutControlTexts.moreFor(exercise)
    if (!hasControl(icon)) return false
    onNode(named(icon) and hasClickAction()).performClick()
    waitForIdle()
    return true
}

/** Chooses [entry] in the top bar's menu, or presses the button of that name that the screen of today has. */
private fun ComposeUiTest.pressInBarMenuOrScreen(entry: String) {
    if (openWorkoutMenu()) pressMenuEntry(entry) else pressControl(entry)
}

/** "Discard workout" of a new workout. A question that asks to confirm is answered by the caller ([pressInQuestion]). */
fun ComposeUiTest.pressDiscardWorkout() = pressInBarMenuOrScreen(UnfinishedTexts.DISCARD_WORKOUT)

/** "Discard changes" of a saved workout being edited. */
fun ComposeUiTest.pressDiscardChanges() = pressInBarMenuOrScreen(UnsavedTexts.DISCARD_CHANGES)

/** "Delete workout" of a saved workout being edited. */
fun ComposeUiTest.pressDeleteWorkout() = pressInBarMenuOrScreen(HistoryTexts.DELETE_WORKOUT)

/** Removes [exercise] from the workout: "Remove exercise" in its menu, or today's button "Remove <exercise>". */
fun ComposeUiTest.pressRemoveExercise(exercise: String) {
    if (openExerciseMenu(exercise)) {
        pressMenuEntry(WorkoutControlTexts.REMOVE_EXERCISE)
    } else {
        pressControl(HistoryTexts.removeExercise(exercise))
    }
}

/** Presses the icon "Back" of the top bar. */
fun ComposeUiTest.pressBackIcon() {
    assertTrue(hasControl(WorkoutControlTexts.BACK), "the icon \"${WorkoutControlTexts.BACK}\" is on the screen")
    onNode(named(WorkoutControlTexts.BACK) and hasClickAction()).performClick()
    waitForIdle()
}

/**
 * The icon "Back" that leaves the exercise picker, today's button "Cancel" on the screen of today (ARCH-010 §3.2: "Back" replaces
 * "Cancel" in the picker and in "Create exercise").
 */
fun ComposeUiTest.pressLeaveExercisePicker() {
    if (hasControl(HistoryTexts.CANCEL)) pressControl(HistoryTexts.CANCEL) else pressBackIcon()
}

/** What the field [label] of a set of [exercise] holds; an exercise that is shown closed is opened first. */
fun ComposeUiTest.setValue(exercise: String, label: String): String {
    openExerciseIfClosed(exercise)
    return valueOf(label)
}

/**
 * Asserts that "Discard changes" is offered, wherever the screen puts it: the button of today, or the entry of the top bar's menu
 * ("More"), which is opened to see it and left open (a test that goes on presses its next control through a helper, which
 * opens the menu again only when "More" is on the screen).
 */
fun ComposeUiTest.assertDiscardChangesOffered() {
    if (openWorkoutMenu()) {
        waitUntil("the menu entry \"${UnsavedTexts.DISCARD_CHANGES}\" is shown", 5_000) { hasControl(UnsavedTexts.DISCARD_CHANGES) }
    } else {
        assertButtonShown(UnsavedTexts.DISCARD_CHANGES)
    }
}

/**
 * Asserts that the exercise picker is shown: its search field, which the workout screen does not have, and today's "Cancel" or the
 * icon "Back" of its top bar.
 */
fun ComposeUiTest.assertExercisePickerShown() {
    assertTrue(
        onAllNodes(named(WorkoutTexts.SEARCH_EXERCISES)).fetchSemanticsNodes().isNotEmpty(),
        "the exercise picker's field \"${WorkoutTexts.SEARCH_EXERCISES}\" is shown",
    )
    assertTrue(
        hasControl(HistoryTexts.CANCEL) || hasControl(WorkoutControlTexts.BACK),
        "the exercise picker has \"${HistoryTexts.CANCEL}\" or the icon \"${WorkoutControlTexts.BACK}\"",
    )
}

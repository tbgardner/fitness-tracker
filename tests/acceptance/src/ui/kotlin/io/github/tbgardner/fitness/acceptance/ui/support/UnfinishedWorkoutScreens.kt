@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "Keep a workout that isn't saved yet" (CP-005/US-1, TST-005 TC-1.x.x and TC-8.5.2) find the calendar's start
 * button and the discard question. Every word is one of ARCH-005 §3.2: "Log workout" or "Continue workout" on Calendar, the
 * buttons "Discard workout" and "Cancel", and the heading "Discard this workout?".
 */
object UnfinishedTexts {
    const val LOG_WORKOUT = "Log workout"
    const val CONTINUE_WORKOUT = "Continue workout"
    const val DISCARD_WORKOUT = "Discard workout"
    const val DISCARD_HEADING = "Discard this workout?"
    const val CANCEL = "Cancel"
}

private fun startButton(text: String) = hasText(text) and hasClickAction() and
    !hasAnyAncestor(hasContentDescription(NavigationTexts.EMPTY_MONTH)) and
    !hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL))

/** How many buttons on the screen say [text] (the merged tree, as a user sees them: in the day panel and the empty month too). */
fun ComposeUiTest.buttonCount(text: String): Int = onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().size

/** Waits until Calendar's start button says [text]. */
fun ComposeUiTest.waitForStartButton(text: String) {
    waitUntil("the calendar's \"$text\" button is shown", 5_000) { onAllNodes(startButton(text)).fetchSemanticsNodes().isNotEmpty() }
}

/** Chooses Calendar's start button, which must say [text]. */
fun ComposeUiTest.pressStart(text: String) {
    waitForStartButton(text)
    val node = onNode(startButton(text))
    try {
        node.performScrollTo()
    } catch (_: AssertionError) {
        // nothing to scroll in: the button is in view
    }
    node.performClick()
    waitForIdle()
    scanAccessibility()
}

/** Presses the button [text] of the workout screen, scrolling to it when needed. */
fun ComposeUiTest.pressWorkoutButton(text: String) {
    assertTrue(reachable(hasText(text) and hasClickAction()), "the \"$text\" button is on the screen")
    val node = onNode(hasText(text) and hasClickAction())
    try {
        node.performScrollTo()
    } catch (_: AssertionError) {
        // in view already
    }
    node.performClick()
    waitForIdle()
    scanAccessibility()
}

private fun SemanticsNode.pathFromRoot(): List<Int> = generateSequence(this) { it.parent }.map { it.id }.toList().reversed()

/**
 * Presses the button [text] of the question that is open. The screen under the question may have a button with the same text
 * ("Discard workout"): the one pressed is the one next to the question's "Cancel" button, that is, with the deepest common ancestor.
 */
fun ComposeUiTest.pressInQuestion(text: String) {
    val matcher = hasText(text) and hasClickAction()
    waitUntil("the button \"$text\" of the question is shown", 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    val nodes = onAllNodes(matcher).fetchSemanticsNodes()
    val cancel = onAllNodes(hasText(UnfinishedTexts.CANCEL) and hasClickAction()).fetchSemanticsNodes().firstOrNull()
    val index = if (nodes.size == 1 || cancel == null) {
        0
    } else {
        val own = cancel.pathFromRoot()
        nodes.indices.maxByOrNull { i -> nodes[i].pathFromRoot().zip(own).takeWhile { (a, b) -> a == b }.size } ?: 0
    }
    onAllNodes(matcher)[index].performClick()
    waitForIdle()
    scanAccessibility()
}

/** The question "Discard this workout?" is shown. */
fun ComposeUiTest.assertDiscardQuestionShown() {
    waitUntil("the question \"${UnfinishedTexts.DISCARD_HEADING}\" is shown", 5_000) { shown(UnfinishedTexts.DISCARD_HEADING) }
}

/** No set of any exercise is on the screen: no field "<exercise> set <n> reps" and no button "Add set to <exercise>". */
fun ComposeUiTest.assertNoExercises() {
    assertEquals(
        0,
        onAllNodes(hasSetTextAction() and (hasText(" reps", substring = true) or hasContentDescription(" reps", substring = true)))
            .fetchSemanticsNodes().size,
        "no set field is shown",
    )
    assertEquals(
        0,
        onAllNodes(hasText("Add set to ", substring = true) or hasContentDescription("Add set to ", substring = true))
            .fetchSemanticsNodes().size,
        "no exercise has an \"Add set\" button",
    )
}

/** Nothing with the workout was sent: no createWorkout and no updateWorkout reached the API (CP-005/NFR-4). */
fun assertNoWorkoutRequest(api: DraftApi) {
    assertEquals(emptyList(), api.saveRequests, "no request with the workout was sent before \"${WorkoutTexts.SAVE_WORKOUT}\"")
}

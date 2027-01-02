@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/*
 * How the ui cases of "Remove an exercise" and of the line with "Undo" (CP-010/US-4.AC-3, AC-5; TST-010 TC-4.3.x, TC-4.5.x) find things.
 * The line after an exercise was removed is "<exercise name> removed", the line after a set "<reps> × <kg> removed" ([RemovingTexts]),
 * and both hold the button "Undo" (ARCH-010 §3.2).
 */

/** The line after the exercise [name] was removed (ARCH-010 §3.2). */
fun exerciseRemovedLine(name: String) = "$name removed"

/** [name] is no longer in the workout: no card, no set field, no plus, no menu icon. The line "<name> removed" is not the exercise. */
fun ComposeUiTest.assertExerciseGone(name: String) {
    assertTrue(onAllNodes(closedCardMatcher(name)).fetchSemanticsNodes().isEmpty(), "$name is gone: it is no closed card")
    assertTrue(!hasAnySetField(name), "$name is gone: none of its sets is on the screen")
    assertTrue(!hasControl(WorkoutTexts.addSet(name)), "$name is gone: its plus \"${WorkoutTexts.addSet(name)}\" is not on the screen")
    assertTrue(!hasControl(WorkoutControlTexts.moreFor(name)), "$name is gone: its menu icon is not on the screen")
}

/** The top of the part of the screen that shows [name]: its card when it is closed, its first reps field when it is open. */
fun ComposeUiTest.topOfExercise(lift: Lift): Float {
    val closed = onAllNodes(closedCardMatcher(lift.name))
    if (closed.fetchSemanticsNodes().isNotEmpty()) return closed[0].getBoundsInRoot().top.value
    val field = onAllNodes(hasSetTextActionLabelled(lift.reps(1)))
    assertTrue(field.fetchSemanticsNodes().isNotEmpty(), "${lift.name} is on the screen, closed or open")
    return field[0].getBoundsInRoot().top.value
}

/** The exercises stand on the screen in this order, from top to bottom. */
fun ComposeUiTest.assertExercisesInOrder(vararg lifts: Lift) {
    val tops = lifts.map { topOfExercise(it) }
    val names = lifts.map { it.name }
    assertTrue(tops == tops.sorted() && tops.toSet().size == tops.size, "$names stand in this order: their tops are $tops")
}

private fun hasSetTextActionLabelled(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** Time passes on the clock of the test, [seconds] seconds, one second at a time, so that everything the app waits for in between happens. */
fun ComposeUiTest.passSeconds(clock: SetClock, seconds: Int) {
    repeat(seconds) { moveClock(clock, 1.seconds) }
}

/**
 * The place of the line "[text]" with its button "Undo": from the first to the last of their nodes (in the tree that is not merged,
 * where the text and the button are nodes of their own). Null when the line is not shown.
 */
fun ComposeUiTest.undoLineBox(text: String): DrawnBox? {
    val parts = listOf(
        onAllNodes(hasText(text, substring = true), useUnmergedTree = true),
        onAllNodes(hasText(WorkoutControlTexts.UNDO) or hasContentDescription(WorkoutControlTexts.UNDO), useUnmergedTree = true),
    )
    val boxes = parts.flatMap { nodes -> nodes.fetchSemanticsNodes().indices.map { nodes[it].getBoundsInRoot() } }
    if (boxes.size < 2 || parts.any { it.fetchSemanticsNodes().isEmpty() }) return null
    return DrawnBox(boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })
}

/** Whether the two places share any area (an edge that only touches does not count). */
fun DrawnBox.overlaps(other: DrawnBox): Boolean =
    left < other.right - 0.5.dp && other.left < right - 0.5.dp && top < other.bottom - 0.5.dp && other.top < bottom - 0.5.dp

@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.hint.Hint
import io.github.tbgardner.fitness.shared.hint.InMemoryHintStore
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the ui cases of the hints after the one about drop sets (CP-010/US-6.AC-3, AC-6, AC-7; TST-010 TC-6.3.3, TC-6.6.x, TC-6.7.x)
 * find things. A hint is a button over its whole area whose text is the hint's words (ARCH-010 §3.2, "Any hint"), so it is found by
 * its text among the nodes that can be pressed. Where it stands is read from the place of that node.
 */
object HintTexts {
    const val DROP = SetsWithoutNumbersTexts.DROP_HINT
    const val NEXT_FIELD = "Next field. From reps to weight, then on to the next set or exercise."
    const val ADD_SET = "Add set. Adds one more set to this exercise."
    const val SWIPE = "Swipe to remove. Pull a set to the left and it’s gone."
    const val CLOSE_KEYBOARD = "Set done. Closes the keyboard and, with the rest timer on, starts your rest."

    val ALL = listOf(DROP, NEXT_FIELD, ADD_SET, SWIPE, CLOSE_KEYBOARD)
}

/** A phone on which only the hint about drop sets was shown (TC-6.6.1, TC-6.6.2, TC-6.7.1 to TC-6.7.3). */
fun phoneWhereOnlyTheDropHintWasShown(): Phone = Phone(hints = InMemoryHintStore(setOf(Hint.Drop)))

private fun hintBubble(text: String): SemanticsMatcher = named(text) and hasClickAction()

/** Whether the hint with [text] is on the screen now. */
fun ComposeUiTest.isHintShown(text: String): Boolean = onAllNodes(hintBubble(text)).fetchSemanticsNodes().isNotEmpty()

/** The words of every hint that is on the screen now. */
fun ComposeUiTest.hintsShown(): List<String> = HintTexts.ALL.filter { isHintShown(it) }

/** Where the hint with [text] is drawn, or null when it is not shown. */
fun ComposeUiTest.hintBox(text: String): DrawnBox? {
    val nodes = onAllNodes(hintBubble(text))
    if (nodes.fetchSemanticsNodes().isEmpty()) return null
    return nodes[0].drawn()
}

/** The hint with [text] comes: it is on the screen within 5 seconds. */
fun ComposeUiTest.waitForHint(text: String) {
    waitUntil("the hint \"$text\" is shown", 5_000) { isHintShown(text) }
}

fun ComposeUiTest.assertHintNotShown(text: String, what: String) {
    assertTrue(!isHintShown(text), "the hint \"$text\" is not shown $what; these are shown: ${hintsShown()}")
}

/** The user closes the hints of the keyboard bar that are shown, one after the other, as they come. */
fun ComposeUiTest.closeHintsOfTheKeyboardBar() {
    repeat(3) {
        listOf(HintTexts.NEXT_FIELD, HintTexts.ADD_SET, HintTexts.CLOSE_KEYBOARD).forEach { closeHintIfShown(it) }
    }
}

/** The free space between two boxes one above the other, 0 when they touch or overlap. */
private fun DrawnBox.verticalGapTo(other: DrawnBox): Dp = maxOf(0.dp, maxOf(top, other.top) - minOf(bottom, other.bottom))

private const val NEAR_DP = 24

/**
 * The hint [text] is shown at [target], the place of the icon or set it belongs to: its bubble takes in the target's middle
 * from the side and stands no more than [NEAR_DP] dp from it.
 */
fun ComposeUiTest.assertHintAt(text: String, target: DrawnBox, what: String) {
    val hint = hintBox(text)
    assertTrue(hint != null, "the hint \"$text\" is shown $what")
    val middle = (target.left + target.right) / 2
    assertTrue(
        middle >= hint.left - 1.dp && middle <= hint.right + 1.dp,
        "the hint \"$text\" at $hint is at the middle of $what at $target",
    )
    assertTrue(hint.verticalGapTo(target) <= NEAR_DP.dp, "the hint \"$text\" at $hint stands close to $what at $target")
}

/** Where the icon or button named [name] is drawn. */
fun ComposeUiTest.iconBox(name: String): DrawnBox = onAllNodes(named(name) and hasClickAction())[0].drawn()

/** Where the plus below the sets of [exercise] is drawn. */
fun ComposeUiTest.plusBox(exercise: String): DrawnBox = onAllNodes(openExercisePlus(exercise))[0].drawn()

/** The cursor goes to the field [label] without a pointer (the window may be wider than the test's root): its focus is requested. */
fun ComposeUiTest.focusFieldByAction(label: String) {
    val field: SemanticsNodeInteraction = onAllNodes(hasSetTextAction() and named(label))[0]
    field.performSemanticsAction(SemanticsActions.RequestFocus)
    waitForIdle()
}

/** The sets of [lift], from 1 to [of], that are fully between the top bar and the bottom of the window now (no keyboard). */
fun ComposeUiTest.setsVisibleInWindow(lift: Lift, of: Int): List<Int> {
    val top = requireTopBar().bottom
    val bottom = windowSize().bottom
    return (1..of).filter { setRowBox(lift, it)?.isBetween(top, bottom) == true }
}

/** The hint store of the phone holds [hint]: a hint counts as shown, and is kept, when it appears (ARCH-010 D-7). */
suspend fun assertHintKept(phone: Phone, hint: Hint, kept: Boolean = true) {
    assertEquals(kept, hint in phone.hints.read(), "the hint $hint is ${if (kept) "" else "not "}kept as shown: ${phone.hints.read()}")
}

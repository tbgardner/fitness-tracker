@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the ui cases of "Icons that explain themselves" (CP-010/US-6.AC-1 to AC-4; TST-010 TC-6.1.1 to TC-6.4.1) look at the screen.
 * The words are those of ARCH-010 §3.2. The search for words in buttons (TC-6.1.1) goes through EVERY button of the screen, found by
 * its click action; only what CP-010/BR-2 and the screens it doesn't cover allow is left out, by what the button is, never by a list
 * of the buttons that are known:
 *  - a button that shows a value or a number ("3:00", "+15": BR-2, BRF-006);
 *  - the card of an exercise, which says "Collapsed" or "Expanded" (its words are the exercise's name, ARCH-010 §3.2);
 *  - the navigation bar or rail (a node inside it, or a tab), and the exercise picker of the wide layout (the column under its search
 *    field): screens built earlier, which "follow in a Brief of their own" (BR-2). They are left out by where they are, never by
 *    their words, so a button that says "Back" anywhere else fails.
 */

object HintTexts {
    const val DROP = SetsWithoutNumbersTexts.DROP_HINT
    const val NEXT_FIELD = "Next field. From reps to weight, then on to the next set or exercise."
    const val ADD_SET = "Add set. Adds one more set to this exercise."
    const val SWIPING = "Swipe to remove. Pull a set to the left and it’s gone."
    const val CLOSE_KEYBOARD = "Set done. Closes the keyboard and, with the rest timer on, starts your rest."
    val ALL = listOf(DROP, NEXT_FIELD, ADD_SET, SWIPING, CLOSE_KEYBOARD)

    /** The word shown when the link icon is held (ARCH-010 §3.2). */
    const val DROP_NAME = "Drop set"
}

/** How many hints are on the screen: the bubbles, each a button with its text. */
fun ComposeUiTest.hintCount(): Int = onAllNodes(HintTexts.ALL.map { hasText(it) }.reduce { a, b -> a or b } and hasClickAction())
    .fetchSemanticsNodes().size

/** The hint with [text] is on the screen. */
fun ComposeUiTest.hintShown(text: String): Boolean = onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

fun ComposeUiTest.waitForHint(text: String) {
    waitUntil("the hint \"$text\" is shown", 5_000) { hintShown(text) }
}

fun ComposeUiTest.assertNoHint(what: String) = assertEquals(0, hintCount(), "no hint is shown $what")

/** How far the box [a] is from the box [b] in dp: 0 when they touch or overlap. */
private fun gap(a: DrawnBox, b: DrawnBox): Float {
    val dx = maxOf(0f, maxOf(a.left.value - b.right.value, b.left.value - a.right.value))
    val dy = maxOf(0f, maxOf(a.top.value - b.bottom.value, b.top.value - a.bottom.value))
    return maxOf(dx, dy)
}

/** The hint [text] stands at the icon named [icon]: its bubble touches the icon or is less than [NEAR] dp from it. */
fun ComposeUiTest.assertHintAtIcon(text: String, icon: String) {
    // At once: the screen is settled, and the hint is there; it is not waited for.
    waitForIdle()
    assertTrue(hintShown(text), "the hint \"$text\" is shown at once")
    val bubble = onAllNodes(hasText(text) and hasClickAction())[0].drawn()
    val at = onAllNodes(hasContentDescriptionAndClick(icon))[0].drawn()
    assertTrue(gap(bubble, at) <= NEAR, "the hint at $bubble is at the icon \"$icon\" at $at")
}

private const val NEAR = 48f

private fun hasContentDescriptionAndClick(name: String) = androidx.compose.ui.test.hasContentDescription(name) and hasClickAction()

/** How many frames are watched after a tap: no frame shows two hints. */
private const val FRAMES_WATCHED = 12

/** Runs [action] and looks at every frame after it: at most one hint at any time. */
fun ComposeUiTest.watchingThatNeverTwoHintsShow(action: () -> Unit) {
    assertTrue(hintCount() <= 1, "at most one hint before")
    mainClock.autoAdvance = false
    try {
        action()
        repeat(FRAMES_WATCHED) { frame ->
            mainClock.advanceTimeByFrame()
            assertTrue(hintCount() <= 1, "at most one hint in frame ${frame + 1}, and there are ${hintCount()}")
        }
    } finally {
        mainClock.autoAdvance = true
    }
    waitForIdle()
}

// ---- Words in buttons ----------------------------------------------------------------------------------------------------------

private val VALUE = Regex("""^[+\-−–]?\d+([:.,]\d+)*$""")

private fun SemanticsNode.words(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map {
    it.text
}.filter { it.isNotBlank() }

private fun SemanticsNode.names(): List<String> = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().filter {
    it.isNotBlank()
}

private fun SemanticsNode.isExerciseCard(): Boolean = config.getOrNull(SemanticsProperties.StateDescription)
    .let { it == WorkoutControlTexts.COLLAPSED || it == WorkoutControlTexts.EXPANDED }

/** Whether the node is inside the navigation bar or rail, or is one of its tabs: found by where it is, not by its words. */
private fun SemanticsNode.isInNavigation(): Boolean = generateSequence(this) { it.parent }.any {
    it.config.getOrNull(SemanticsProperties.Role) == Role.Tab ||
        it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(NavigationTexts.BAR)
}

/** What a button of the screen is, for the message of a failed check. */
class ButtonOnScreen(val words: List<String>, val names: List<String>) {
    override fun toString() = "a button with the words $words and the name $names"
}

/** Every button of the screen that the rule of BR-2 applies to: whatever can be pressed and is not a field. */
fun ComposeUiTest.buttonsOfTheScreen(): List<ButtonOnScreen> {
    // The wide layout's exercise picker is the column under its search field (earlier screen, BR-2): found by where it is.
    // Where a node stands, not what is visible of it: boundsInRoot is empty for a card that the column has scrolled out of sight.
    fun SemanticsNode.placed() = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))
    val search = onAllNodes(hasSetTextAction() and named(WorkoutTexts.SEARCH_EXERCISES)).fetchSemanticsNodes().firstOrNull()?.placed()
    return onAllNodes(hasClickAction() and !hasSetTextAction()).fetchSemanticsNodes()
        .filterNot { node ->
            val at = node.placed()
            node.isExerciseCard() ||
                node.isInNavigation() ||
                (search != null && at.left >= search.left - 1f && at.right <= search.right + 1f && at.top >= search.top - 1f)
        }
        .map { ButtonOnScreen(it.words(), it.names()) }
}

/** No button shows words, except one that shows a value; every button has a name (its label, or the value it shows). */
fun ComposeUiTest.assertButtonsAreIconsWithNames(where: String) {
    val buttons = buttonsOfTheScreen()
    assertTrue(buttons.isNotEmpty(), "$where: the screen has buttons")
    val withWords = buttons.filter { b -> b.words.any { !VALUE.matches(it.trim()) } }
    assertTrue(withWords.isEmpty(), "$where: no button shows words, and these do: $withWords")
    val withoutName = buttons.filter { it.names.isEmpty() && it.words.isEmpty() }
    assertTrue(withoutName.isEmpty(), "$where: every button has a name, and these have none: $withoutName")
}

// ---- The name of an icon ----------------------------------------------------------------------------------------------------------

/** How many text nodes say [name] now: the name shown when an icon is held is one more. */
fun ComposeUiTest.nameTextCount(name: String): Int = onAllNodes(hasText(name)).fetchSemanticsNodes().size

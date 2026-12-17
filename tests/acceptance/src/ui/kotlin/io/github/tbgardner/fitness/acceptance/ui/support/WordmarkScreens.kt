@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui tests of PLAN-002/TASK-9 (SPEC-002/US-8) find the wordmark: the node with the accessibility label "Liftbook"
 * (DES-002 §3.2, "Any screen that shows the wordmark"). The screens are those UXD-002 §4 names: Log in, Sign up, Verify your
 * email, Password reset, and the rail of the wide layout (the web, 1024 px or more).
 */

object WordmarkTexts {
    const val LABEL = "Liftbook"
}

/** The wordmark: the node whose accessibility label is "Liftbook". */
fun ComposeUiTest.wordmark(): SemanticsNodeInteraction =
    onNode(hasContentDescription(WordmarkTexts.LABEL), useUnmergedTree = true)

/** The wordmark is shown once on the screen [screen], with the text alternative "Liftbook". */
fun ComposeUiTest.assertWordmarkShown(screen: String) {
    onAllNodes(hasContentDescription(WordmarkTexts.LABEL), useUnmergedTree = true).assertCountEquals(1)
    wordmark().assertExists("the wordmark with the text alternative \"${WordmarkTexts.LABEL}\" is shown on $screen")
}

/** The wordmark is on top of the rail: in the rail's column, above its first entry ("Calendar"). */
fun ComposeUiTest.assertWordmarkOnTopOfRail() {
    assertWordmarkShown("the rail")
    assertBarAtLeft()
    val mark = wordmark().getBoundsInRoot()
    val bar = navigationBar().getBoundsInRoot()
    val first = navigationEntry(NavigationTexts.CALENDAR).getBoundsInRoot()
    assertTrue(mark.left >= bar.left - 2.dp && mark.right <= bar.right + 2.dp, "the wordmark is inside the rail (mark $mark, rail $bar)")
    assertTrue(mark.bottom <= first.top + 2.dp, "the wordmark is above the first entry of the rail (mark $mark, entry $first)")
}

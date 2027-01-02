@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the ui cases of "Sets without numbers, drops that show where they belong" (CP-010/US-9; TST-010 TC-9.x.x) and the cases
 * about the names of the link icon and the plus (TC-5.5.1, TC-6.5.1) find things. The words are those of ARCH-010 §3.2; the
 * look (no number, a drop's previous performance 20 dp further in with a line of the accent colour #C8F03C to the set above) is
 * UXD-010 §5 and UXD-010-theme.yaml (workout_screen.drop). What is drawn is read from the window's pixels.
 */
object SetsWithoutNumbersTexts {
    /** The hint at the first link icon (ARCH-010 §3.2, "Hint, drop"). */
    const val DROP_HINT = "Drop set. Links this set to the one above, when you go on with less weight and no rest."
}

/** Closes the hint with [text] with a tap on it when it is shown, as a user does before they go on; nothing when it isn't. */
fun ComposeUiTest.closeHintIfShown(text: String) {
    val bubble = named(text) and hasClickAction()
    if (onAllNodes(bubble).fetchSemanticsNodes().isEmpty()) return
    onAllNodes(bubble)[0].performClick()
    waitForIdle()
}

/** Whether the accessibility tree has a button named exactly [name] that can be chosen (the name is the label, not a text). */
fun ComposeUiTest.hasButtonNamed(name: String): Boolean =
    onAllNodes(hasContentDescription(name) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

/** The user chooses the button named [name]. */
fun ComposeUiTest.chooseButtonNamed(name: String) {
    assertTrue(reachable(hasContentDescription(name) and hasClickAction()), "the button named \"$name\" is on the screen")
    scrollToAndClick(hasContentDescription(name) and hasClickAction())
}

/** The link icon of set [set] of [lift] is named as ARCH-010 §3.2 says, is a button, and is on or off as [on] says. */
fun ComposeUiTest.assertLinkIconIsAButton(lift: Lift, set: Int, on: Boolean) {
    val name = DropTexts.dropOf(lift.name, set)
    assertTrue(reachable(hasContentDescription(name)), "the link icon \"$name\" is on the screen")
    val node = onAllNodes(hasContentDescription(name)).fetchSemanticsNodes().first()
    assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role), "\"$name\" is read as a button")
    if (on) assertDropOn(lift.name, set) else assertDropOff(lift.name, set)
}

/** Where the previous performance of set [set] is drawn: the unmerged node that carries its label. */
fun ComposeUiTest.previousBox(set: Int): DrawnBox =
    onNode(hasContentDescription(ExerciseTexts.previousOfSet(set)), useUnmergedTree = true).drawn()

private class Window(val pixels: androidx.compose.ui.graphics.PixelMap, val perDp: Float) {
    /** The pixels inside [box] (dp from the window's top left) for which [match] is true. */
    fun count(left: Dp, top: Dp, right: Dp, bottom: Dp, match: (Color) -> Boolean): Int {
        val x0 = (left.value * perDp).roundToInt().coerceIn(0, pixels.width)
        val x1 = (right.value * perDp).roundToInt().coerceIn(0, pixels.width)
        val y0 = (top.value * perDp).roundToInt().coerceIn(0, pixels.height)
        val y1 = (bottom.value * perDp).roundToInt().coerceIn(0, pixels.height)
        var n = 0
        for (x in x0 until x1) for (y in y0 until y1) if (match(pixels[x, y])) n++
        return n
    }
}

private fun ComposeUiTest.window(): Window {
    val image = onNodeWithTag(TEST_WINDOW_TAG).captureToImage()
    return Window(image.toPixelMap(), image.width / windowWidth().value)
}

/** Text of the muted or the normal colour: every channel is bright (the card is #181B20, its outline #2C313A, the accent has a low blue). */
private fun Color.isTextInk(): Boolean = red >= 0.38f && green >= 0.38f && blue >= 0.38f

/** The accent colour #C8F03C, the lime of the line and of the frame of a link icon that is on. */
private fun Color.isLime(): Boolean = red >= 0.56f && green >= 0.69f && blue <= 0.56f && green - blue >= 0.3f

/** How far left of its previous performance the number of a set stood (20 dp, and the gap of 8 dp, UXD-005); looked at, 32 dp. */
private val NUMBER_STRIP = 32.dp

/**
 * No number is drawn at the left of the row of set [set] of [lift]: the strip left of its previous performance, level with its
 * reps field, holds no text (a number is text in the card's colours; nothing else stands there).
 */
fun ComposeUiTest.assertNoNumberAtSet(lift: Lift, set: Int) {
    val reps = fieldBox(lift.reps(set)) ?: error("the reps field of set $set of ${lift.name} is on the screen")
    val previous = previousBox(set)
    val ink = window().count(previous.left - NUMBER_STRIP, reps.top, previous.left, reps.bottom) { it.isTextInk() }
    assertEquals(0, ink, "no number is drawn at the left of set $set of ${lift.name} ($ink pixels of text there)")
}

/** The strip in which a line to the set above is looked for: from [LINE_BEFORE] left of where the previous performance stands unindented, to [LINE_AFTER] right of it. */
class LineStrip(val left: Dp, val right: Dp)

private val LINE_BEFORE = 8.dp
private val LINE_AFTER = 24.dp

/** The strip of set [set] as the previous performance stands now: call it while the set is not a drop, and keep it for the look after. */
fun ComposeUiTest.lineStripOf(set: Int): LineStrip = previousBox(set).left.let { LineStrip(it - LINE_BEFORE, it + LINE_AFTER) }

/**
 * How many pixels of the accent colour [strip] holds in the gap between the row of set [set - 1] and the row of set [set] of [lift]
 * (from the bottom of the reps field above to the top of this one). A line that joins the set to the one above adds pixels there;
 * what stood there before (the screen of today has a little accent in the gap, as its focus ring) is the count to compare with.
 */
fun ComposeUiTest.limeToSetAbove(lift: Lift, set: Int, strip: LineStrip): Int {
    val above = fieldBox(lift.reps(set - 1)) ?: error("the reps field of set ${set - 1} of ${lift.name} is on the screen")
    val own = fieldBox(lift.reps(set)) ?: error("the reps field of set $set of ${lift.name} is on the screen")
    return window().count(strip.left, above.bottom, strip.right, own.top) { it.isLime() }
}

@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * What the ui cases of CP-010/US-1 "More room for the sets" (TST-010 TC-1.x) share (PLAN-010/TASK-9). Everything is measured on the
 * drawn screen: where a node is drawn, how a text lays out, and the pixels of a field or of the window. No size is read from
 * UXD-010-theme.yaml. A control is found by the names of ARCH-010 §3.2: the top bar by its icon "Back", the keyboard bar by its icon
 * "Close keyboard".
 */

/** The names that ARCH-010 §3.2 gives to the icons of the keyboard bar. */
object KeyboardBarTexts {
    const val CLOSE_KEYBOARD = "Close keyboard"
}

/** The date of the earlier workout of the cases that show a previous performance, and the text that the screen shows for it. */
object RoomForSets {
    const val PREVIOUS_DATE = "2026-12-24"
    const val PREVIOUS_DATE_TEXT = "24 December"

    /** A short phone: the sets need scrolling, with the keyboard open and also without it (TC-1.3.1). */
    const val SHORT_PHONE_HEIGHT = 640
}

// ---- Where the bars are drawn ----------------------------------------------------------------------------------------------

/**
 * The bar that holds the icon named [icon]: the smallest node that holds it and is as wide as the window, as a bar is. Null when
 * the screen has no such icon.
 */
private fun ComposeUiTest.barHolding(icon: String): DrawnBox? {
    val window = windowSize()
    val holders = onAllNodes(hasAnyDescendant(hasContentDescription(icon)), useUnmergedTree = true)
    val boxes = holders.fetchSemanticsNodes().indices.map { index ->
        holders[index].getBoundsInRoot().let { DrawnBox(it.left, it.top, it.right, it.bottom) }
    }
    return boxes.filter { it.width >= window.width - 1.dp }.minByOrNull { it.height }
}

/** The top bar: the bar that holds the icon "Back". It is null on a screen without a top bar (the screen of today). */
fun ComposeUiTest.topBarBox(): DrawnBox? = barHolding(WorkoutControlTexts.BACK)

/** The keyboard bar: the bar that holds the icon "Close keyboard". Null when none is shown. */
fun ComposeUiTest.keyboardBarBox(): DrawnBox? = barHolding(KeyboardBarTexts.CLOSE_KEYBOARD)

fun ComposeUiTest.requireTopBar(): DrawnBox =
    assertNotNull(topBarBox(), "the top bar is shown: a bar holds the icon \"${WorkoutControlTexts.BACK}\"")

fun ComposeUiTest.requireKeyboardBar(): DrawnBox =
    assertNotNull(keyboardBarBox(), "the keyboard bar is shown: a bar holds the icon \"${KeyboardBarTexts.CLOSE_KEYBOARD}\"")

fun assertSameBox(expected: DrawnBox, actual: DrawnBox, what: String) {
    val same = listOf(
        expected.left - actual.left,
        expected.top - actual.top,
        expected.right - actual.right,
        expected.bottom - actual.bottom,
    )
        .all { abs(it.value) <= 0.5f }
    assertTrue(same, "$what: it stood at $expected and stands at $actual")
}

// ---- Where a set is drawn --------------------------------------------------------------------------------------------------

private fun fieldMatcher(label: String): SemanticsMatcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** The place of the field [label], or null when it isn't composed. */
fun ComposeUiTest.fieldBox(label: String): DrawnBox? {
    val nodes = onAllNodes(fieldMatcher(label))
    if (nodes.fetchSemanticsNodes().isEmpty()) return null
    return nodes[0].getBoundsInRoot().let { DrawnBox(it.left, it.top, it.right, it.bottom) }
}

/** The place of the row of set [set] of [lift]: from the reps field to the weight field. Null when the row isn't composed. */
fun ComposeUiTest.setRowBox(lift: Lift, set: Int): DrawnBox? {
    val reps = fieldBox(lift.reps(set)) ?: return null
    val weight = fieldBox(lift.weight(set)) ?: return null
    return DrawnBox(
        minOf(reps.left, weight.left),
        minOf(reps.top, weight.top),
        maxOf(reps.right, weight.right),
        maxOf(reps.bottom, weight.bottom),
    )
}

/** Whether [box] lies fully between [top] and [bottom], measured from the top of the window. */
fun DrawnBox.isBetween(top: Dp, bottom: Dp): Boolean = this.top >= top - 0.5.dp && this.bottom <= bottom + 0.5.dp

/** The sets of [lift], from 1 to [of], that are fully visible between the top bar and the keyboard bar now. */
fun ComposeUiTest.setsFullyVisible(lift: Lift, of: Int): List<Int> {
    val top = requireTopBar().bottom
    val bottom = requireKeyboardBar().top
    return (1..of).filter { setRowBox(lift, it)?.isBetween(top, bottom) == true }
}

// ---- Scrolling -------------------------------------------------------------------------------------------------------------

/** Where the list of the sets is scrolled to: its start, its middle or its end. */
enum class ScrollPosition { Top, Middle, End }

private fun ComposeUiTest.setsScrollers(lift: Lift) = onAllNodes(
    SemanticsMatcher("a vertical scroller") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) } and
        hasAnyDescendant(fieldMatcher(lift.reps(1))),
)

/** Scrolls the list that holds the sets of [lift] to [position]; a list that doesn't scroll stays where it is. */
fun ComposeUiTest.scrollSetsTo(lift: Lift, position: ScrollPosition) {
    val scrollers = setsScrollers(lift)
    if (scrollers.fetchSemanticsNodes().isEmpty()) return
    val scroller = scrollers[0]
    val range = scroller.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    val target = when (position) {
        ScrollPosition.Top -> 0f
        ScrollPosition.Middle -> range.maxValue() / 2
        ScrollPosition.End -> range.maxValue()
    }
    val by = target - range.value()
    scroller.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
    waitForIdle()
}

/** Scrolls the field [label] into view, as a user does with a finger. */
fun ComposeUiTest.scrollFieldIntoView(label: String) {
    onNode(fieldMatcher(label)).performScrollTo()
    waitForIdle()
}

/** Puts the cursor in the field [label] with a tap at its place. */
fun ComposeUiTest.tapField(label: String) {
    onNode(fieldMatcher(label)).performClick()
    waitForIdle()
}

// ---- What a text shows -----------------------------------------------------------------------------------------------------

private fun SemanticsNode.layouts(): List<TextLayoutResult> {
    val results = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    return results
}

/**
 * The text of the node is drawn in full: it has a layout, nothing of it is cut off or ellipsised, every character is in a visible line,
 * and its longest line is no wider than the node. [maxLines] bounds the lines it may take.
 */
fun ComposeUiTest.assertTextDrawnInFull(node: SemanticsNode, what: String, maxLines: Int = Int.MAX_VALUE) {
    val layout = node.layouts().firstOrNull() ?: error("$what has a text layout")
    assertTrue(!layout.didOverflowWidth && !layout.didOverflowHeight, "$what is not cut off")
    val last = layout.lineCount - 1
    assertTrue((0..last).none { layout.isLineEllipsized(it) }, "$what is not ellipsised")
    assertEquals(layout.layoutInput.text.length, layout.getLineEnd(last, visibleEnd = true), "$what shows every character")
    assertTrue(layout.lineCount <= maxLines, "$what stands on at most $maxLines line(s), not ${layout.lineCount}")
    val widest = (0..last).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
    assertTrue(widest <= node.size.width + 1f, "$what ($widest px) is no wider than its box (${node.size.width} px)")
}

/** The one node, in the unmerged tree, whose text is [text]. */
fun ComposeUiTest.textNode(text: String): SemanticsNode {
    val nodes = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, nodes.size, "\"$text\" is shown once")
    return nodes.single()
}

/** The one node, in the unmerged tree, with the accessibility label [label]. */
fun ComposeUiTest.labelledNode(label: String): SemanticsNode {
    val nodes = onAllNodes(hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, nodes.size, "one node is labelled \"$label\"")
    return nodes.single()
}

// ---- What is drawn: pixels -------------------------------------------------------------------------------------------------

private fun Color.sum(): Int = ((red + green + blue) * 255).roundToInt()

/** The vertical extent of the ink of the text in the field [label], in dp from the top of the field, and the field's height. */
class Ink(val top: Dp, val bottom: Dp, val left: Dp, val right: Dp, val fieldHeight: Dp, val fieldWidth: Dp) {
    val centre: Dp get() = (top + bottom) / 2
}

/**
 * Where the text of the field [label] is drawn inside it, from its pixels: the rows and columns that hold the text colour
 * (UXD-010-theme.yaml: text #F2F4F5 on the field's #22262D). Fails when the field shows no text.
 */
fun ComposeUiTest.inkOf(label: String): Ink {
    val node = onNode(fieldMatcher(label))
    val box = node.getBoundsInRoot()
    val image: ImageBitmap = node.captureToImage()
    val pixels = image.toPixelMap()
    val perDpY = image.height / (box.bottom - box.top).value
    val perDpX = image.width / (box.right - box.left).value
    // Text is near white (sum 720); the field and its outline are dark (below 200); the threshold keeps the core of a glyph
    // Only near-white counts: the accent cursor (#C8F03C) has a dark blue channel and is not ink
    val isInk = { x: Int, y: Int -> pixels[x, y].let { it.red > 0.78f && it.green > 0.78f && it.blue > 0.78f } }
    val xs = (0 until image.width).filter { x -> (0 until image.height).any { y -> isInk(x, y) } }
    val ys = (0 until image.height).filter { y -> (0 until image.width).any { x -> isInk(x, y) } }
    assertTrue(xs.isNotEmpty() && ys.isNotEmpty(), "the field \"$label\" shows text")
    return Ink(
        top = (ys.first() / perDpY).dp,
        bottom = ((ys.last() + 1) / perDpY).dp,
        left = (xs.first() / perDpX).dp,
        right = ((xs.last() + 1) / perDpX).dp,
        fieldHeight = (box.bottom - box.top),
        fieldWidth = (box.right - box.left),
    )
}

/**
 * The space between the window's edges and the first thing drawn on the row at height [y] (dp from the top of the window): the
 * left and the right margin of what stands there, in dp. The window is the app's background colour at its edges (#0E1013).
 */
fun ComposeUiTest.marginsAt(y: Dp): Pair<Dp, Dp> {
    val window = onNodeWithTag(TEST_WINDOW_TAG)
    val image = window.captureToImage()
    val pixels = image.toPixelMap()
    val perDp = image.width / windowWidth().value
    val row = (y.value * perDp).roundToInt().coerceIn(0, image.height - 1)
    val background = intArrayOf(0x0E, 0x10, 0x13)
    val isBackground = { x: Int ->
        val c = pixels[x, row]
        listOf(c.red, c.green, c.blue).mapIndexed { i, v -> abs((v * 255).roundToInt() - background[i]) <= 3 }.all { it }
    }
    val left = (0 until image.width).firstOrNull { !isBackground(it) } ?: image.width
    val right = (image.width - 1 downTo 0).firstOrNull { !isBackground(it) } ?: -1
    return (left / perDp).dp to ((image.width - 1 - right) / perDp).dp
}

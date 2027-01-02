@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the ui cases of "Remove a set or an exercise, and take it back" (CP-010/US-4; TST-010 TC-4.x.x) find things. The words are those of
 * ARCH-010 §3.2: the line "<reps> × <kg> removed" with the button "Undo", the bin "Remove <exercise name> set <n>", the menu entry "Remove
 * sets" and the check mark "Done". The distances of a swipe are those of ARCH-010 D-6 (see [SwipeDistance]): it is let go before 40 dp and
 * goes back, from 40 dp it stays open on the bin, from 180 dp the set is removed, and a swipe that starts less than 24 dp from the right
 * edge is left to the phone.
 *
 * Whether a bin is shown is read from the window's pixels: the bin is behind every row in the accessibility tree at all times (D-6), so
 * the tree can't tell; a bin that is drawn has the error colour of the theme (UXD-010: the bin of a swipe is on it; ARCH-010 D-6: "Remove
 * sets" and the wide layout draw the same bin in the row), and a bin that is covered by its row has not.
 */
object RemovingTexts {
    /** The line after a set was removed: "<reps> × <kg> removed", for example "5 × 105 removed" (ARCH-010 §3.2). */
    fun removed(reps: String, weightKg: String) = "$reps × $weightKg removed"
}

/** Exactly the distances of D-6: the row stays open from 40 dp, the set is removed from 180 dp, a start 24 dp from the right edge is the app's. */
object AtTheLimit {
    val OPENS = 40.dp
    val REMOVES = 180.dp
    val EDGE = 24.dp
}

/** Just below the distances of D-6: a few dp (below 40), and almost far enough to remove the set (below 180). */
object JustBelow {
    val OPENS = 39.dp
    val REMOVES = 179.dp

    /** A swipe that starts less than 24 dp from the right edge is left to the phone; this is 1 dp inside that edge. */
    val EDGE = 23.dp
}

/** The root of the app's window; a tooltip or a menu is a root of its own, drawn after it. */
private fun ComposeUiTest.appRoot() = onAllNodes(isRoot()).onFirst()

/**
 * The user marks set [set] of [exercise] as a drop and moves the mouse off the icon: while the mouse rests on it the icon's name is shown
 * in a window of its own, and no finger can be put on the screen then.
 */
fun ComposeUiTest.markAsDropAndMoveOn(exercise: String, set: Int) {
    markAsDrop(exercise, set)
    moveMouseAwayFrom(DropTexts.dropOf(exercise, set))
}

/** Where a finger starts on a row: [SwipeDistance.EDGE] plus a little from the right edge, as [swipeSet] does. */
private val ON_THE_ROW = SwipeDistance.EDGE + 8.dp

/**
 * Puts a finger on set [set] of [exercise], [fromRightEdge] from the window's right edge at the height of its reps field, and moves it
 * [left] to the left and [up] up, then lets go. The finger is on the window, so that it is a finger on the screen and not the movement
 * of one field. The cases run in a window of a width given ([PhoneScreen]).
 */
fun ComposeUiTest.moveFingerOnSet(exercise: String, set: Int, left: Dp, up: Dp = 0.dp, fromRightEdge: Dp = ON_THE_ROW) {
    val window = windowSize()
    val label = WorkoutTexts.reps(exercise, set)
    val reps = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
    // A set below the keyboard bar is out of the screen, where a finger finds nothing: the user scrolls to it first. Only when a
    // scroller holds it; a set that is not there is reported by drawnBounds below.
    val node = onNode(reps)
    var holder = node.fetchSemanticsNode().parent
    var scrolls = false
    while (holder != null) {
        if (SemanticsActions.ScrollBy in holder.config) scrolls = true
        holder = holder.parent
    }
    if (scrolls) node.performScrollTo()
    val row = drawnBounds(reps)
    onNodeWithTag(TEST_WINDOW_TAG).performTouchInput {
        val y = (row.top + row.bottom - window.top * 2).toPx() / 2
        val startX = (window.width - fromRightEdge).toPx()
        swipe(start = Offset(startX, y), end = Offset(startX - left.toPx(), (y - up.toPx()).coerceAtLeast(1f)))
    }
    waitForIdle()
}

// ---- The line with "Undo" ---------------------------------------------------------------------------------------------------

/** "Undo" is offered: a button with this name is on the screen. */
fun ComposeUiTest.undoOffered(): Boolean = hasControl(WorkoutControlTexts.UNDO)

/** The user chooses "Undo". */
fun ComposeUiTest.chooseUndo() {
    assertTrue(undoOffered(), "the button \"${WorkoutControlTexts.UNDO}\" is on the screen")
    pressControl(WorkoutControlTexts.UNDO)
}

/**
 * The sets of [lift] start with [sets], as (reps, weight) in this order, and every set after them is empty: the app adds an empty set
 * by itself when the user leaves the last set with all its fields filled, which is not what these cases look at.
 */
fun ComposeUiTest.assertSetsAre(lift: Lift, sets: List<Pair<String, String>>, what: String) {
    val count = setCountOf(lift.name)
    assertTrue(count >= sets.size, "${lift.name} has at least ${sets.size} sets $what, and has $count")
    assertEquals(sets, sets.indices.map { repsOf(lift, it + 1) to weightOf(lift, it + 1) }, "the sets of ${lift.name} $what")
    (sets.size + 1..count).forEach {
        assertEquals("" to "", repsOf(lift, it) to weightOf(lift, it), "set $it of ${lift.name} $what is an empty set the app added")
    }
}

// ---- What has the focus --------------------------------------------------------------------------------------------------------

/** The words of the field that has the cursor: its label as a text or as a content description; null when no field has it. */
fun ComposeUiTest.fieldWithCursor(): List<String>? = onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().firstOrNull()
    ?.let { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

// ---- The bin -------------------------------------------------------------------------------------------------------------------

private fun Color.hasTheErrorColour(): Boolean {
    val error = AppTheme.error
    return listOf(red - error.red, green - error.green, blue - error.blue).all { abs(it * 255) <= 12 }
}

/** A bin counts as drawn from this many pixels of the error colour inside its place; a row drawn over it leaves none. */
private const val BIN_DRAWN = 20

/**
 * Whether the bin of set [set] of [exercise] is drawn now: a node of that name whose place, in the window's pixels, holds the error colour
 * (a bin of a screen reader that is behind its row is in the accessibility tree and not drawn).
 */
fun ComposeUiTest.binShown(exercise: String, set: Int): Boolean {
    val nodes = onAllNodes(hasContentDescription(DropTexts.removeSet(exercise, set)), useUnmergedTree = true).fetchSemanticsNodes()
    if (nodes.isEmpty()) return false
    val pixels = appRoot().captureToImage().toPixelMap()
    return nodes.any { node ->
        val place = node.boundsInRoot
        val x0 = place.left.toInt().coerceIn(0, pixels.width)
        val x1 = place.right.toInt().coerceIn(0, pixels.width)
        val y0 = place.top.toInt().coerceIn(0, pixels.height)
        val y1 = place.bottom.toInt().coerceIn(0, pixels.height)
        var count = 0
        for (x in x0 until x1) for (y in y0 until y1) if (pixels[x, y].hasTheErrorColour()) count++
        count >= BIN_DRAWN
    }
}

fun ComposeUiTest.assertBinShown(exercise: String, set: Int) =
    assertTrue(binShown(exercise, set), "the bin \"${DropTexts.removeSet(exercise, set)}\" is drawn")

fun ComposeUiTest.assertNoBinShown(exercise: String, set: Int) =
    assertTrue(!binShown(exercise, set), "the bin \"${DropTexts.removeSet(exercise, set)}\" is not drawn")

// ---- The rest row --------------------------------------------------------------------------------------------------------------

/** The rest row stands under set [set] of [lift]: below its row and above the reps field of set [set] + 1. */
fun ComposeUiTest.assertRestStandsUnder(lift: Lift, set: Int) {
    val rest = onAllNodes(hasContentDescription(RestTexts.REST_TIME_LEFT), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    assertTrue(rest != null, "the rest row \"${RestTexts.REST_TIME_LEFT}\" is on the screen")
    val density = rest.layoutInfo.density.density
    val top = rest.boundsInRoot.top / density
    val bottom = rest.boundsInRoot.bottom / density
    val own = setRowBox(lift, set) ?: error("set $set of ${lift.name} is on the screen")
    val next = fieldBox(lift.reps(set + 1)) ?: error("set ${set + 1} of ${lift.name} is on the screen")
    assertTrue(top >= own.bottom.value - 0.5f, "the rest row (from $top dp) is below set $set (to ${own.bottom})")
    assertTrue(bottom <= next.top.value + 0.5f, "the rest row (to $bottom dp) is above set ${set + 1} (from ${next.top})")
}

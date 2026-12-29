@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui cases of "See and change the running rest" (CP-006/US-3, TST-006 TC-3.x.x) find the rest row's buttons. The words are
 * those of ARCH-006 §3.2: the buttons of the rest row are drawn "−15" and "+15" and have the labels "15 seconds less" and "15 seconds
 * more"; two icons have the labels "Restart" and "Skip". TST-006's strategy calls the four buttons "Skip", "Restart", "−15 s" and
 * "+15 s": they are the buttons with these labels. The row under an exercise's name that changes its rest time has buttons with the
 * same two labels; they are inside the group "Rest time of <exercise name>" and are not those of the rest row. While the bar at the
 * bottom stands in for the row, the row is not in the accessibility tree, so each label is found once.
 */
object RestRowTexts {
    const val SKIP = "Skip"
    const val RESTART = "Restart"
    const val LESS = "15 seconds less"
    const val MORE = "15 seconds more"

    val ALL = listOf(SKIP, RESTART, LESS, MORE)
}

/** The buttons of the rest row labelled [label]: clickable nodes that are not inside the row that changes an exercise's rest time. */
private fun restRowButton(label: String): SemanticsMatcher = hasContentDescription(label) and hasClickAction() and
    !hasAnyAncestor(hasContentDescription("Rest time of ", substring = true))

/** Whether a button of the rest row has the label [label]. */
fun ComposeUiTest.restRowButtonShown(label: String): Boolean =
    onAllNodes(restRowButton(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** Waits for the rest row's button [label], and returns its node. */
private fun ComposeUiTest.waitForRestRowButton(label: String): SemanticsNode {
    waitUntil("the rest row's button \"$label\" is shown", 5_000) { restRowButtonShown(label) }
    return onAllNodes(restRowButton(label), useUnmergedTree = true).fetchSemanticsNodes().first()
}

/**
 * The user chooses the rest row's button [label]: the page is scrolled to it when it is in a list (the bar needs no scrolling), the
 * button is tapped, and the screen settles and is scanned.
 */
fun ComposeUiTest.tapRestRow(label: String) {
    waitForRestRowButton(label)
    val node = onAllNodes(restRowButton(label), useUnmergedTree = true).onFirst()
    var parent = node.fetchSemanticsNode().parent
    var scrolls = false
    while (parent != null) {
        if (SemanticsActions.ScrollBy in parent.config) scrolls = true
        parent = parent.parent
    }
    if (scrolls) node.performScrollTo()
    node.performClick()
    waitForIdle()
    scanAccessibility()
}

/** Whether the rest row's button [label] is enabled (it is shown, and has no disabled state). */
fun ComposeUiTest.restRowButtonEnabled(label: String): Boolean {
    val node = waitForRestRowButton(label)
    return SemanticsProperties.Disabled !in node.config
}

/** Whole seconds of a time shown as "<m:ss>": "1:20" is 80. */
fun secondsOf(mmss: String): Int {
    val (m, s) = mmss.split(":")
    return m.toInt() * 60 + s.toInt()
}

/** Waits until the rest row shows [left] ("<m:ss>"). */
fun ComposeUiTest.waitForTimeLeft(left: String) {
    waitUntil("the rest shows $left", 5_000) { restTimeLeft() == left }
}

/** Waits until "Rest over" is shown. */
fun ComposeUiTest.waitForRestOver() {
    waitUntil("\"${RestTexts.REST_OVER}\" is shown", 5_000) { shown(RestTexts.REST_OVER) }
}

/** The window the app is shown in: the test window when a width was given, else the whole root. */
private fun ComposeUiTest.windowRect(): Rect {
    val tagged = onAllNodes(hasTestTag(TEST_WINDOW_TAG)).fetchSemanticsNodes()
    return tagged.firstOrNull()?.boundsInRoot ?: onRoot().fetchSemanticsNode().boundsInRoot
}

private fun Rect.insideWindow(window: Rect) = width > 0f &&
    height > 0f &&
    left >= window.left - 0.5f &&
    right <= window.right + 0.5f &&
    top >= window.top - 0.5f &&
    bottom <= window.bottom + 0.5f

/** The group "Rest, time left" is on the screen, inside the window, and shows a time "<m:ss>". Returns the time. */
fun ComposeUiTest.assertTimeLeftVisible(): String {
    val left = restTimeLeft()
    assertTrue(left != null, "the time left is shown in the group \"${RestTexts.REST_TIME_LEFT}\"")
    val group = onAllNodes(hasContentDescription(RestTexts.REST_TIME_LEFT), useUnmergedTree = true).fetchSemanticsNodes().first()
    assertTrue(group.boundsInRoot.insideWindow(windowRect()), "the time left is inside the window: ${group.boundsInRoot}")
    return left
}

/** All four buttons of the rest row are on the screen, inside the window. */
fun ComposeUiTest.assertRestRowButtonsVisible() {
    RestRowTexts.ALL.forEach { label ->
        val bounds = waitForRestRowButton(label).boundsInRoot
        assertTrue(bounds.insideWindow(windowRect()), "the button \"$label\" is inside the window: $bounds")
    }
}

/**
 * Every set row of [lift] up to [sets] keeps its reps and weight columns (CP-002/US-4.AC-4): each field, scrolled out of view or not,
 * lies between the left and the right edge of the window, and a field that is in view is not cut off at the sides. Returns how many
 * set rows are wholly in view.
 */
fun ComposeUiTest.assertSetColumnsVisible(lift: Lift, sets: Int): Int {
    val window = windowRect()
    return (1..sets).count { set ->
        val fields = listOf("reps" to lift.reps(set), "weight" to lift.weight(set)).map { (column, label) ->
            val node = onAllNodes(hasSetField(label)).fetchSemanticsNodes().firstOrNull()
            assertTrue(node != null, "the $column column of set $set is on the screen")
            val left = node.positionInRoot.x
            val right = left + node.size.width
            assertTrue(
                node.size.width > 0 && left >= window.left - 0.5f && right <= window.right + 0.5f,
                "the $column column of set $set is inside the window: $left to $right",
            )
            // A field scrolled out of the list's view reports an empty rectangle (its bounds are clipped away): it is not in view.
            val shown = node.boundsInRoot
            assertTrue(shown.isEmpty || shown.width >= node.size.width - 1f, "the $column column of set $set is not cut off: $shown")
            !shown.isEmpty && shown.height >= node.size.height - 1f
        }
        fields.all { it }
    }
}

private fun hasSetField(label: String): SemanticsMatcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** The workout is scrolled to its very top (every scrolling list of the screen). */
fun ComposeUiTest.scrollWorkoutToTop() = scrollWorkoutBy(-1_000_000f)

/** The workout is scrolled to its very end. */
fun ComposeUiTest.scrollWorkoutToEnd() = scrollWorkoutBy(1_000_000f)

private fun ComposeUiTest.scrollWorkoutBy(dy: Float) {
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).fetchSemanticsNodes().indices.forEach { i ->
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))[i].performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, dy)
        }
    }
    waitForIdle()
}

private fun ComposeUiTest.scrollingLists() = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))

/** The vertical scroll offset of every scrolling list of the screen, in the tree's order (0 for a list without a vertical range). */
fun ComposeUiTest.workoutScrollOffsets(): List<Float> =
    scrollingLists().fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() ?: 0f }

/**
 * The workout is scrolled to the middle of its scrolling: each list goes to half of the offset it has at its end. Starts from the
 * top and leaves the lists in the middle. Returns the offsets at the end, so the test can tell a list that scrolls (end above 0)
 * from one that shows the whole workout.
 */
fun ComposeUiTest.scrollWorkoutToMiddle(): List<Float> {
    scrollWorkoutToEnd()
    val ends = workoutScrollOffsets()
    scrollWorkoutToTop()
    ends.forEachIndexed { i, end ->
        if (end > 0f) {
            scrollingLists()[i].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, end / 2) }
        }
    }
    waitForIdle()
    return ends
}

/** The rest is gone for the next [steps] steps of 15 seconds: no row, no "Rest over" (so nothing flashes) and no announcement. */
fun ComposeUiTest.assertRestGoneFor(clock: SetClock, steps: Int, step: Duration = 15.seconds) {
    repeat(steps) {
        assertNoRestShown()
        assertTrue(liveRegions().none { it.text.contains(RestTexts.REST_OVER) }, "\"${RestTexts.REST_OVER}\" is not announced")
        moveClock(clock, step)
    }
    assertNoRestShown()
}

/** The rest alert is gone: nothing is scheduled, and nothing is shown at the phone's time [now] or ever. */
fun assertRestAlertGone(alert: FakeRestAlert, now: Instant) {
    assertNull(alert.scheduled, "no rest alert is scheduled")
    alert.showDue(now)
    assertEquals(emptyList(), alert.shown, "no rest alert is shown")
    assertEquals(emptyList(), alert.everShown, "no rest alert was shown")
}

/** The rest row's button [label] is at least 48 dp high and wide (CP-006/NFR-3; UXD-006 §5: touch targets). */
fun ComposeUiTest.assertRestRowButtonAtLeast48dp(label: String) {
    waitForRestRowButton(label)
    val bounds = onAllNodes(restRowButton(label), useUnmergedTree = true).onFirst().getBoundsInRoot()
    val width = bounds.right - bounds.left
    val height = bounds.bottom - bounds.top
    assertTrue(width >= 48.dp && height >= 48.dp, "the button \"$label\" is at least 48 dp: $width × $height")
}

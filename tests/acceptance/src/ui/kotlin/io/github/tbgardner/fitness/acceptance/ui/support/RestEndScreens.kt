@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui cases of "Notice the end of the rest in the app" and "Notice the end of the rest with the phone locked" (CP-006/US-4 and
 * US-5, TST-006 TC-4.x.x and TC-5.x.x) find things. Every word is one of ARCH-006 §3.2. The line for alerts that may be late is
 * the proposal of ARCH-006 Q-1, which §3.2 lists. The flash is counted by drawing the row at steps of the set clock (TST-006
 * strategy ui); "no rest alert" is asserted as nothing scheduled and nothing shown on the faked alert.
 */
object RestEndTexts {
    const val EXPLANATION_HEADING = "Know when your rest is over"
    const val EXPLANATION_TEXT =
        "Fiare can send you a notification when a rest ends while your phone is locked or you use another app. " +
            "Your phone asks for permission next."
    const val CONTINUE = "Continue"
    const val REFUSED_LINE = "Notifications are off, so there is no alert while the app is closed."
    const val OPEN_PHONE_SETTINGS = "Open phone settings"
    const val LATE_LINE = "Your phone may show the alert some minutes late."
    const val ALLOW_ON_TIME = "Allow alerts on time"
}

/** The node that says "Rest over": the row of the workout, or the bar's button on another screen. */
fun ComposeUiTest.restOverNode(): SemanticsNodeInteraction =
    onAllNodes(hasText(RestTexts.REST_OVER) or hasContentDescription(RestTexts.REST_OVER)).onFirst()

/** The bar's button "Rest over" on Calendar, PRs, Profile or the exercise picker: a button, so a node that can be chosen. */
private fun restOverButton() = (hasText(RestTexts.REST_OVER) or hasContentDescription(RestTexts.REST_OVER)) and hasClickAction()

/** Waits until the bar's button "Rest over" is shown. */
fun ComposeUiTest.waitForRestOverButton() {
    waitUntil("the button \"${RestTexts.REST_OVER}\" is shown", 5_000) { onAllNodes(restOverButton()).fetchSemanticsNodes().isNotEmpty() }
}

/** The user chooses the bar's button "Rest over". */
fun ComposeUiTest.chooseRestOver() {
    waitForRestOverButton()
    onAllNodes(restOverButton()).onFirst().performClick()
    waitForIdle()
    scanAccessibility()
}

/** What [sampleRest] drew: the frames of the node that flashes, and the frames of each node that must stay as it is. */
class Sampled(val flashing: List<Frame>, val still: List<List<Frame>>, val outside: List<List<Int>> = emptyList())

private fun SemanticsNode.holdsLabel(label: String): Boolean =
    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == label } || children.any { it.holdsLabel(label) }

/** The row that flashes: the nearest group around [node] that holds the button "Restart" too, else the node itself. */
private fun rowAround(node: SemanticsNode): Rect {
    var up: SemanticsNode? = node
    while (up != null) {
        if (up.holdsLabel(RestRowTexts.RESTART)) return up.boundsInRoot
        up = up.parent
    }
    return node.boundsInRoot
}

/**
 * Draws [flashing] and each of [still] at steps of the set [clock]: the first frames at the clock's time now, then [steps] more, each
 * [step] after the one before. The frames of the nodes are drawn at the same moments.
 */
fun ComposeUiTest.sampleRest(
    clock: SetClock,
    flashing: () -> SemanticsNodeInteraction,
    still: List<SemanticsNodeInteraction> = emptyList(),
    step: Duration = 100.milliseconds,
    steps: Int = 50,
    outsideRow: Boolean = false,
): Sampled {
    fun colourOf(node: SemanticsNodeInteraction): Int {
        val image = node.captureToImage().toPixelMap()
        return image[image.width / 2, image.height / 2].toArgb()
    }
    val flash = mutableListOf<Frame>()
    val others = still.map { mutableListOf<Frame>() }
    val outside = mutableListOf<List<Int>>()
    val grid = 12
    repeat(steps + 1) { i ->
        if (i > 0) moveClock(clock, step)
        flash += Frame(clock.now(), colourOf(flashing()))
        still.forEachIndexed { n, node -> others[n] += Frame(clock.now(), colourOf(node)) }
        if (outsideRow) {
            // A grid of points of the whole screen that lie outside the flashing row (the row's own pixels may change).
            val row = rowAround(flashing().fetchSemanticsNode())
            val image = onRoot().captureToImage().toPixelMap()
            outside += (0 until grid).flatMap { gx ->
                (0 until grid).map { gy ->
                    val x = (image.width * (gx + 0.5f) / grid).toInt()
                    val y = (image.height * (gy + 0.5f) / grid).toInt()
                    val inRow = x >= row.left - 2 && x <= row.right + 2 && y >= row.top - 2 && y <= row.bottom + 2
                    if (inRow) 0 else image[x, y].toArgb()
                }
            }
        }
    }
    return Sampled(flash, others, outside)
}

/** The moments at which the colour of the node changed. */
fun List<Frame>.changeTimes(): List<Instant> = zipWithNext().filter { (a, b) -> a.colour != b.colour }.map { (_, b) -> b.at }

/**
 * The flashes a row made, from its changes of colour: a flash is two changes, to the flash and back. At most [maxPerSecond] in any
 * second and none later than [within] after [start] (CP-006/NFR-3: at most 3 seconds and at most 3 times in any second).
 */
fun assertFlashWithinLimits(frames: List<Frame>, start: Instant, within: Duration = 3.seconds, maxPerSecond: Int = 3) {
    val times = frames.changeTimes()
    assertTrue(times.isNotEmpty(), "the row flashes: its colour changes")
    val last = times.last()
    assertTrue(last - start <= within, "the flash ends within $within: the last change was ${last - start} after the rest ended")
    val mostChanges = times.maxOf { from -> times.count { it >= from && it < from + 1.seconds } }
    assertTrue(
        (mostChanges + 1) / 2 <= maxPerSecond,
        "at most $maxPerSecond flashes in any second: $mostChanges changes of colour within one second",
    )
}

/** Nothing flashes: the colour of the row never changes. */
fun assertNoFlash(frames: List<Frame>) {
    assertEquals(0, frames.changes(), "nothing flashes: the colour of the row stays the same")
}

/**
 * The rest of the screen stays as it is: each of the nodes drawn in [still] never changes its colour, and the points of the whole
 * screen outside the row stay the same in every frame (when they were sampled).
 */
fun assertRestOfScreenStill(sampled: Sampled) {
    sampled.outside.drop(1).forEachIndexed { i, points ->
        val first = sampled.outside.first()
        val changed = points.indices.filter { points[it] != first[it] && first[it] != 0 && points[it] != 0 }
        assertTrue(changed.isEmpty(), "the screen outside the row stays as it is: frame ${i + 1} differs at points $changed")
    }
    sampled.still.forEachIndexed { n, frames -> assertEquals(0, frames.changes(), "the rest of the screen stays as it is (part ${n + 1})") }
}

/** The number of requests the faked API got so far; [assertNoMoreSince] says that none came since. */
class RequestMark(private val api: DraftApi) {
    private val at = api.requests.size

    /** The faked API got no request because of an alert: none came since this mark. */
    fun assertNoMoreSince(what: String) {
        assertEquals(emptyList(), api.requests.drop(at), "the faked API got no request $what")
    }
}

/** The explanation of the notifications is shown, with its heading and its text and its button "Continue". */
fun ComposeUiTest.explanationShown(): Boolean = shown(RestEndTexts.EXPLANATION_HEADING)

/** Waits until the explanation of the notifications is shown. */
fun ComposeUiTest.waitForExplanation() {
    waitUntil("the explanation \"${RestEndTexts.EXPLANATION_HEADING}\" is shown", 5_000) { explanationShown() }
}

/** The user chooses "Continue" in the explanation. */
fun ComposeUiTest.chooseContinueInExplanation() {
    waitForExplanation()
    onAllNodes(hasText(RestEndTexts.CONTINUE) and hasClickAction()).onFirst().performClick()
    waitForIdle()
}

/** The app says nothing about notifications: no explanation, no line, no link. */
fun ComposeUiTest.assertNothingAboutNotifications() {
    listOf(
        RestEndTexts.EXPLANATION_HEADING,
        RestEndTexts.EXPLANATION_TEXT,
        RestEndTexts.REFUSED_LINE,
        RestEndTexts.LATE_LINE,
    ).forEach { assertNotShownText(it) }
}

/** The user chooses a link of the line on the "Rest timer" card. */
fun ComposeUiTest.chooseLink(text: String) {
    waitUntil("the link \"$text\" is shown", 5_000) { shown(text) }
    val link = hasText(text) or hasContentDescription(text)
    onAllNodes(link and hasClickAction()).onFirst().performClick()
    waitForIdle()
}

/** The user types [text] at the cursor of the set field [label], as typing goes on in the field the cursor is in. */
fun ComposeUiTest.typeMore(label: String, text: String) {
    onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).onFirst().performTextInput(text)
    waitForIdle()
}

/** Whether the set field [label] holds the cursor. */
fun ComposeUiTest.hasCursor(label: String): Boolean =
    onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrNull(SemanticsProperties.Focused) == true

private fun setReducedMotionOn(): Unit = js(
    "(function(){ if (!globalThis.__fiareMatchMedia) { globalThis.__fiareMatchMedia = globalThis.matchMedia.bind(globalThis); } " +
        "globalThis.matchMedia = function(q){ if (String(q).indexOf('prefers-reduced-motion') >= 0) { return { matches: true, " +
        "media: String(q), onchange: null, addListener: function(){}, removeListener: function(){}, " +
        "addEventListener: function(){}, removeEventListener: function(){}, dispatchEvent: function(){ return false; } }; } " +
        "return globalThis.__fiareMatchMedia(q); }; })()",
)

private fun setReducedMotionOff(): Unit = js(
    "(function(){ if (globalThis.__fiareMatchMedia) { globalThis.matchMedia = globalThis.__fiareMatchMedia; " +
        "globalThis.__fiareMatchMedia = undefined; } })()",
)

/** Runs [block] on a device that is set to reduce motion (the app reads the media query "prefers-reduced-motion"), then resets it. */
suspend fun <T> withReducedMotion(block: suspend () -> T): T {
    setReducedMotionOn()
    try {
        return block()
    } finally {
        setReducedMotionOff()
    }
}

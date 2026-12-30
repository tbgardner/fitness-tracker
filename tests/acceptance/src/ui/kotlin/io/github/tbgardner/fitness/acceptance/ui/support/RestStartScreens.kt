@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "The rest starts by itself" (CP-006/US-2, TST-006 TC-2.x.x) act and look. The words are those of ARCH-006
 * §3.2: the group "Rest, time left" whose value is "<m:ss>", "Skip", "Rest over"; the fields and the drop button are those of
 * ARCH-005 §3.2 (see [Lift] and [DropTexts]). "No rest alert" is asserted as nothing scheduled (TST-006 strategy ui).
 */

/** The button "Skip" of the rest row (an icon with this label, ARCH-006 §3.2). */
const val SKIP = "Skip"

private fun fieldOf(label: String): SemanticsMatcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** The user puts the cursor in the field with [label]: a tap at its place, after scrolling to it. */
fun ComposeUiTest.putCursorIn(label: String) {
    assertTrue(reachable(fieldOf(label)), "the field \"$label\" is on the screen")
    val node = onNode(fieldOf(label))
    try {
        node.performScrollTo()
    } catch (_: AssertionError) {
        // nothing to scroll in: the field is in view
    }
    node.performClick()
    waitForIdle()
}

/** The user types [text] key by key into the field with [label], where the cursor is (it is put there first when it is not). */
fun ComposeUiTest.typeKey(label: String, key: String) {
    assertTrue(reachable(fieldOf(label)), "the field \"$label\" is on the screen")
    onNode(fieldOf(label)).performTextInput(key)
    waitForIdle()
}

/** The user closes the keyboard: the "Done" key of the field that has the cursor. */
fun ComposeUiTest.closeKeyboard() {
    onNode(isFocused() and hasSetTextAction()).performImeAction()
    waitForIdle()
}

/** The app goes to the background, as when the user locks the phone or switches to another app. */
fun ComposeUiTest.putAppInBackground(app: RestartableApp) {
    runOnIdle { app.lifecycle.goToBackground() }
    waitForIdle()
}

/** The app comes back to the foreground. */
fun ComposeUiTest.bringAppBack(app: RestartableApp) {
    runOnIdle { app.lifecycle.comeBack() }
    waitForIdle()
}

/** The rest row shows [expected] ("m:ss") as the time left. */
fun ComposeUiTest.assertRestTimeLeft(expected: String, what: String) {
    assertEquals(expected, restTimeLeft(), "the time left of the rest $what")
}

/** One rest alert was asked for in all: [count] calls of `schedule` so far. */
fun assertScheduledCalls(alert: FakeRestAlert, count: Int, what: String) {
    assertEquals(count, alert.scheduleCalls.size, "how many rest alerts were scheduled $what")
}

/**
 * No rest is on the screen, and none flashes or is announced, for [steps] steps of [step] of the set clock; the faked phone shows
 * what is scheduled at each step. A rest that ended has no row, so nothing is drawn that could flash.
 */
fun ComposeUiTest.assertNoRestFor(clock: SetClock, alert: FakeRestAlert, steps: Int, step: Duration = 15.seconds) {
    repeat(steps) {
        assertNoRestShown()
        assertTrue(liveRegions().none { it.text.contains(RestTexts.REST_OVER) }, "\"${RestTexts.REST_OVER}\" is not announced")
        moveClock(clock, step)
        alert.showDue(clock.now())
    }
    assertNoRestShown()
    assertNull(alert.scheduled, "no rest alert is scheduled")
    assertEquals(emptyList(), alert.everShown, "no rest alert was shown")
}

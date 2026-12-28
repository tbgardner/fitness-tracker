@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui cases of "Turn the rest timer on or off" (CP-006/US-1, TST-006 TC-1.x.x) find the rest timer. Every word is one of
 * ARCH-006 §3.2: the switch "Rest timer" with an on/off state, the group "Rest, time left" whose value is "<m:ss>", and "Rest
 * over". "No rest alert" is asserted as nothing scheduled on the faked alert (TST-006 strategy ui).
 */
object RestTexts {
    const val REST_TIMER = "Rest timer"
    const val REST_TIME_LEFT = "Rest, time left"
    const val REST_OVER = "Rest over"
}

/** The time of the cases of US-1: 2026-12-28 18:00 in the zone of this harness, UTC+2 (TST-006 TC-1.3.1). */
object RestNow {
    val AT: Instant = LocalDateTime(2026, 12, 28, 18, 0).toInstant(FixedTime.UTC_PLUS_2)

    /** The account of the faked API: the same one on every device of a case. */
    const val ACCOUNT = DraftUsers.FIRST_ID
}

private fun restSwitch(): SemanticsMatcher =
    SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState) and
        (hasText(RestTexts.REST_TIMER) or hasContentDescription(RestTexts.REST_TIMER))

/** Whether the switch "Rest timer" is offered on the screen (scrolling to it when it is not composed yet). */
fun ComposeUiTest.restTimerOffered(): Boolean = reachable(restSwitch())

/** The state of the offered switch: true is on. */
fun ComposeUiTest.restTimerIsOn(): Boolean {
    assertTrue(restTimerOffered(), "the switch \"${RestTexts.REST_TIMER}\" is offered")
    return onAllNodes(restSwitch())[0].fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On
}

/** Waits until the switch is offered and has the state [on]. */
fun ComposeUiTest.waitForRestTimer(on: Boolean) {
    waitUntil("the switch \"${RestTexts.REST_TIMER}\" is ${if (on) "on" else "off"}", 3_000) {
        onAllNodes(restSwitch()).fetchSemanticsNodes().firstOrNull()
            ?.let { (it.config[SemanticsProperties.ToggleableState] == ToggleableState.On) == on } == true
    }
}

/** The user turns the rest timer to [on] with its switch (it must be offered and in the other state), and waits for the new state. */
fun ComposeUiTest.turnRestTimer(on: Boolean) {
    assertEquals(!on, restTimerIsOn(), "the rest timer is ${if (on) "off" else "on"} before it is turned ${if (on) "on" else "off"}")
    scrollToAndClick(restSwitch())
    waitForRestTimer(on)
    scanAccessibility()
}

private fun SemanticsNode.allTexts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.allTexts() }

private val MINUTES_SECONDS = Regex("""\d+:\d{2}""")

/** The time left that the rest row shows, "<m:ss>", or null when there is no rest row ("Rest, time left" is not in the tree). */
fun ComposeUiTest.restTimeLeft(): String? {
    val group = onAllNodes(hasContentDescription(RestTexts.REST_TIME_LEFT), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        ?: return null
    val value = group.config.getOrNull(SemanticsProperties.StateDescription)
        ?: group.allTexts().firstOrNull { MINUTES_SECONDS.matches(it) }
    return value
}

/** No rest is on the screen: no rest row and no "Rest over". */
fun ComposeUiTest.assertNoRestShown() {
    assertNull(restTimeLeft(), "no rest row is shown")
    assertTrue(!shown(RestTexts.REST_OVER), "\"${RestTexts.REST_OVER}\" is not shown")
}

/** No rest alert: nothing was asked to be scheduled, nothing is scheduled, nothing was shown (TST-006 strategy ui). */
fun assertNoRestAlert(alert: FakeRestAlert) {
    assertEquals(emptyList(), alert.scheduleCalls, "no rest alert was scheduled")
    assertNull(alert.scheduled, "nothing is scheduled")
    assertEquals(emptyList(), alert.everShown, "no rest alert was shown")
}

/** The set times of the sets of [workout], in the order of its exercises and sets. */
fun setTimesOf(workout: WorkoutInputDto): List<Instant?> = workout.exercises.flatMap { e -> e.sets.map { it.finishedAt } }

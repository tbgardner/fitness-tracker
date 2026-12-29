package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import kotlin.test.fail

/**
 * The rest row of the workout screen as the accessibility tree gives it (PLAN-006/TASK-18, ARCH-006 §3.2): the group "Rest, time left"
 * whose value is "<m:ss>", and "Rest over" once the rest has ended. Read by the words of §3.2 only.
 *
 * Android gives the parts of a group's merged label as nodes inside the group, never as one text (FLC-086): the name "Rest, time left"
 * is a node without children, and the time is the node next to it, under the same parent (FLC-104).
 */
class RestRow {
    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /**
     * The time left in seconds, read from the group's text, label and everything in it; waits until the group shows one. Each look reads
     * the screen itself: a kept copy of it can hold the time of some seconds ago (FLC-104).
     */
    fun timeLeftSeconds(timeout: Long = TIMEOUT): Int {
        val deadline = System.currentTimeMillis() + timeout
        while (true) {
            dropKeptScreen()
            val group = device.findObject(By.desc(GROUP)) ?: device.findObject(By.text(GROUP))
            val seconds = group?.let { runCatching { secondsIn(it) ?: secondsBeside(it) }.getOrNull() }
                ?: device.findObjects(By.descContains(GROUP)).firstNotNullOfOrNull { runCatching { secondsIn(it) }.getOrNull() }
            if (seconds != null) return seconds
            if (System.currentTimeMillis() > deadline) {
                device.saveScreen()
                fail("the rest row \"$GROUP\" shows no time left")
            }
            Thread.sleep(POLL)
        }
    }

    private fun secondsIn(node: UiObject2): Int? {
        val own = listOf(node.text, node.contentDescription).firstNotNullOfOrNull { clock(it) }
        return own ?: node.children.firstNotNullOfOrNull { secondsIn(it) }
    }

    /** The time next to the group's name [name], in the same group: only a node whose whole text is a time, so no other text counts. */
    private fun secondsBeside(name: UiObject2): Int? =
        name.parent?.children?.firstNotNullOfOrNull { node -> node.text?.takeIf { CLOCK.matches(it) }?.let { clock(it) } }

    private fun clock(text: String?): Int? =
        text?.let { CLOCK.find(it) }?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

    private companion object {
        const val GROUP = "Rest, time left"
        const val TIMEOUT = 10_000L
        const val POLL = 250L
        val CLOCK = Regex("""\b(\d+):(\d{2})\b""")
    }
}

/** Waits until [millis] (epoch ms) has come; returns at once when it has. */
fun sleepUntil(millis: Long) {
    val wait = millis - System.currentTimeMillis()
    if (wait > 0) Thread.sleep(wait)
}

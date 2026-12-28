package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import kotlin.test.fail

/**
 * The rest row of the workout screen as the accessibility tree gives it (PLAN-006/TASK-18, ARCH-006 §3.2): the group "Rest, time left"
 * whose value is "<m:ss>", and "Rest over" once the rest has ended. Read by the words of §3.2 only.
 */
class RestRow {
    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** The time left in seconds, read from the group's text, label and everything under it; waits until the group shows one. */
    fun timeLeftSeconds(timeout: Long = TIMEOUT): Int {
        val deadline = System.currentTimeMillis() + timeout
        while (true) {
            val group = device.findObject(By.desc(GROUP)) ?: device.findObject(By.text(GROUP))
            val seconds = group?.let { runCatching { secondsIn(it) }.getOrNull() }
                ?: device.findObjects(By.descContains(GROUP)).firstNotNullOfOrNull { runCatching { secondsIn(it) }.getOrNull() }
            if (seconds != null) return seconds
            if (System.currentTimeMillis() > deadline) fail("the rest row \"$GROUP\" shows no time left")
            Thread.sleep(POLL)
        }
    }

    private fun secondsIn(node: UiObject2): Int? {
        val own = listOf(node.text, node.contentDescription).firstNotNullOfOrNull { clock(it) }
        return own ?: node.children.firstNotNullOfOrNull { secondsIn(it) }
    }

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

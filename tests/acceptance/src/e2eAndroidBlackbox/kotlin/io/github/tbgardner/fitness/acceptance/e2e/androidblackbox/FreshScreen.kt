package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** How long one look at the screen waits before the kept copy of the screen is dropped. */
private const val LOOK = 2_000L

/**
 * Waits until [selector] is shown, at most [timeout] ms, and tells whether it is.
 *
 * UiAutomator keeps a copy of the accessibility tree and updates it from the app's events. When a tap changes the whole screen, that
 * copy can stay behind: in dev run 52052267504 two lookups missed for their whole wait what the final screenshot and the final tree
 * showed. So both waits here drop the copy after each look and read the screen again. What must be shown, and for how long
 * at most a test waits for it, is unchanged.
 */
internal fun UiDevice.waitToSee(selector: BySelector, timeout: Long): Boolean =
    lookUntil(timeout) { look -> true.takeIf { wait(Until.hasObject(selector), look) == true } } ?: false

/** Waits like [waitToSee] and returns the element, or null when it is not shown in time. */
internal fun UiDevice.waitToFind(selector: BySelector, timeout: Long): UiObject2? =
    lookUntil(timeout) { look -> wait(Until.findObject(selector), look) }

private fun <T : Any> lookUntil(timeout: Long, find: (look: Long) -> T?): T? {
    val deadline = System.currentTimeMillis() + timeout
    while (true) {
        val left = deadline - System.currentTimeMillis()
        find(left.coerceIn(0L, LOOK))?.let { return it }
        if (left <= 0L) return null
        dropKeptScreen()
    }
}

/**
 * Empties the kept copy of the accessibility tree, so the next lookup reads the screen: between two looks of a wait, and before a check
 * that something is not shown, which an old copy could pass (FLC-088). Before Android 14, setting the service info again is what
 * empties it.
 */
internal fun dropKeptScreen() {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        automation.clearCache()
    } else {
        val info = automation.serviceInfo
        automation.serviceInfo = info
    }
}

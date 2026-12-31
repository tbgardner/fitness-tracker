package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.graphics.Rect
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import kotlin.test.fail

/**
 * The phone's own input, as a person uses it (PLAN-010/TASK-8, TST-010 level e2e): the real keyboard's place on the screen, a swipe
 * to the left, and the back button. All read or act through the accessibility windows and UiAutomator, so they see what the phone
 * shows, never the app's own idea of where its keyboard is.
 */
internal object PhoneInput {
    private const val POLL = 100L
    private const val TIMEOUT = 5_000L

    /** The swipe's speed in pixels per second: a finger's, not a fling's. */
    private const val SWIPE_SPEED = 1_500

    /** How far a short swipe goes (the set shows its bin), and a far one (the set is gone), as part of the row's width. */
    const val SHORT_SWIPE = 0.3f
    const val FAR_SWIPE = 0.85f

    private fun device() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** The top edge, in screen pixels, of the keyboard's window; null while the phone shows no keyboard. */
    fun keyboardTop(): Int? {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bounds = Rect()
        return automation.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let {
            it.getBoundsInScreen(bounds)
            bounds.top
        }
    }

    /** Waits until the keyboard is on the screen and returns its top edge; fails when it does not come. */
    fun awaitKeyboardTop(timeout: Long = TIMEOUT): Int {
        val deadline = System.currentTimeMillis() + timeout
        while (true) {
            keyboardTop()?.let { return it }
            if (System.currentTimeMillis() > deadline) fail("the phone's keyboard was not shown within ${timeout / 1000} s")
            Thread.sleep(POLL)
        }
    }

    /**
     * Waits until the element that [find] gives lies wholly above the keyboard: its bottom edge is not below the keyboard's top.
     * The app makes room for the keyboard after it opens, so this looks again until [timeout]; it fails with both numbers.
     */
    fun awaitAbove(what: String, timeout: Long = TIMEOUT, find: () -> Rect?) {
        val deadline = System.currentTimeMillis() + timeout
        var last = "not shown"
        while (true) {
            val top = keyboardTop()
            val box = runCatching { find() }.getOrNull()
            if (top != null && box != null) {
                if (box.bottom <= top) return
                last = "its bottom is at ${box.bottom}, the keyboard's top at $top"
            } else {
                last = if (top == null) "the keyboard is not shown" else "it is not shown"
            }
            if (System.currentTimeMillis() > deadline) fail("$what is not above the phone's keyboard: $last")
            Thread.sleep(POLL)
        }
    }

    /**
     * Swipes [element] to the left with one finger: from near its right edge across [part] of its width (§ short or far), at a
     * finger's speed. A short swipe stays inside the element's own width.
     */
    fun swipeLeft(element: UiObject2, part: Float) = swipeLeft(element.visibleBounds, part)

    /** [swipeLeft] over the area [box] of the screen. */
    fun swipeLeft(box: Rect, part: Float) {
        val y = box.centerY()
        val startX = box.right - (box.width() * 0.05f).toInt()
        val endX = (startX - box.width() * part).toInt().coerceAtLeast(1)
        // A finger's swipe lasts as long as its way takes at this speed: the device wants the number of 5 ms steps.
        val steps = ((startX - endX) * 1000 / SWIPE_SPEED / 5).coerceAtLeast(10)
        device().swipe(startX, y, endX, y, steps)
        device().waitForIdle()
    }

    /** The phone's back button; waits for the screen to settle. */
    fun pressBack() {
        device().pressBack()
        device().waitForIdle()
    }
}

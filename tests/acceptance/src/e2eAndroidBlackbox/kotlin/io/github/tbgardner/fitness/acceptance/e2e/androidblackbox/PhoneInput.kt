package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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

    /** The pause between two moves of the finger, in milliseconds. */
    private const val MOVE_PAUSE = 8L

    /** How far a short swipe goes (the set shows its bin), and a far one (the set is gone), as part of the screen's width. */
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

    /** How far from the right edge of the screen a swipe starts: nearer to it, Android can take it for its own back gesture. */
    private const val EDGE_DP = 40

    /**
     * Swipes the row that holds [element] to the left with one finger, at the height of the element: from near the right edge of the
     * screen across [part] of the screen's width ([SHORT_SWIPE] or [FAR_SWIPE]), at a finger's speed. A row is as
     * wide as the screen; the element can be a short text in it, so its own width says nothing about the way (FLC-231).
     */
    fun swipeRowLeft(element: Rect, part: Float) {
        val width = device().displayWidth
        val y = element.centerY()
        val density = InstrumentationRegistry.getInstrumentation().context.resources.displayMetrics.density
        val startX = width - (EDGE_DP * density).toInt()
        val endX = (startX - width * part).toInt().coerceAtLeast(1)
        // By the clock, not with UiDevice.swipe: that one takes a fixed number of steps, each as long as the phone needs for it. On the
        // emulators of the pipeline a swipe of half a second took four, too slow for a finger (FLC-231).
        val duration = (startX - endX) * 1000L / SWIPE_SPEED
        val down = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, down, down, startX.toFloat(), y.toFloat())
        while (true) {
            val now = SystemClock.uptimeMillis()
            val way = ((now - down).toFloat() / duration).coerceAtMost(1f)
            touch(MotionEvent.ACTION_MOVE, down, now, startX + (endX - startX) * way, y.toFloat())
            if (way == 1f) break
            Thread.sleep(MOVE_PAUSE)
        }
        touch(MotionEvent.ACTION_UP, down, SystemClock.uptimeMillis(), endX.toFloat(), y.toFloat())
        device().waitForIdle()
    }

    private fun touch(action: Int, down: Long, at: Long, x: Float, y: Float) {
        val event = MotionEvent.obtain(down, at, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        val taken = InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(event, true)
        event.recycle()
        if (!taken) fail("the phone did not take the swipe")
    }

    /** The phone's back button; waits for the screen to settle. */
    fun pressBack() {
        device().pressBack()
        device().waitForIdle()
    }
}

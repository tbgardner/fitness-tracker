package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.options.BoundingBox
import com.microsoft.playwright.options.WaitForSelectorState

/*
 * The web app is Compose Multiplatform for wasmJs, which draws every screen on one canvas. Its accessibility nodes can be
 * found by text, role and label, but a DOM click on such a node never reaches the canvas: Playwright's click(), check() and
 * tap() do nothing there (PLAN-001/TASK-29 Q-TASK-29-3, answered (a); FLC-006). A click is therefore a mouse click at the
 * centre of the node's box, which the canvas receives like a user's click.
 */

private const val SETTLE_MS = 5_000.0
private const val POLL_MS = 100.0
private const val MAX_SCROLLS = 10
private const val SEARCH_MS = 1_000.0
private const val MAX_FIELD_LENGTH = 40

/**
 * Clicks this element with the mouse at the centre of its box: waits until the element is attached and its box is
 * non-empty and the same in two polls in a row (just after a screen change, Compose reports a 0×0 box), and scrolls the
 * canvas with the mouse wheel while the centre is outside the window.
 */
fun Locator.clickByMouse() {
    val element = first()
    // Attached, not visible: a control outside the window is reported as hidden until the canvas is scrolled to it (below).
    element.waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
    val page = element.page()
    var scrolls = 0
    var searches = 0
    while (true) {
        val viewport = page.viewportSize()
        val height = viewport?.height?.toDouble() ?: Double.MAX_VALUE
        val box = settledBox(element, if (searches == 0) SETTLE_MS else SEARCH_MS)
        if (box == null) {
            // A control outside the window has an empty box (Compose clips it), so its place is unknown: scroll the canvas
            // down by half a window, up to MAX_SCROLLS times, then up, until it has a box.
            check(searches < 3 * MAX_SCROLLS) { "the element has no box in the window, after scrolling the canvas down and up" }
            page.mouse().move((viewport?.width ?: 800) / 2.0, height.coerceAtMost(800.0) / 2)
            page.mouse().wheel(0.0, (if (searches < MAX_SCROLLS) 1 else -1) * height.coerceAtMost(800.0) / 2)
            page.waitForTimeout(POLL_MS * 2)
            searches++
            continue
        }
        val cx = box.x + box.width / 2
        val cy = box.y + box.height / 2
        if (cy in 0.0..height || scrolls >= MAX_SCROLLS) {
            page.mouse().click(cx, cy)
            return
        }
        // Wheel over the middle of the window, towards the element: the canvas scrolls the list under the pointer.
        page.mouse().move((viewport?.width ?: 800) / 2.0, height / 2)
        page.mouse().wheel(0.0, cy - height / 2)
        scrolls++
    }
}

/** The element's box once it is non-empty and unchanged between two polls; null after [settleMs]. */
private fun settledBox(element: Locator, settleMs: Double): BoundingBox? {
    val page = element.page()
    var waited = 0.0
    var last: BoundingBox? = null
    while (true) {
        val box = element.boundingBox()
        if (box != null && box.width > 0 && box.height > 0 && last != null && box.sameAs(last)) return box
        if (waited >= settleMs) return null
        last = box
        page.waitForTimeout(POLL_MS)
        waited += POLL_MS
    }
}

private fun BoundingBox.sameAs(o: BoundingBox) = x == o.x && y == o.y && width == o.width && height == o.height

/**
 * Replaces the text of this text field with [value] as a user would: a mouse click puts the caret in the field (Compose takes
 * the focus from a click on its canvas, not from the DOM), the keys delete the text around the caret, and [value] is typed.
 * Playwright's fill() adds to the text that is there instead of replacing it, and select-all doesn't reach Compose's field in
 * headless Chromium (FLC-015). Every field of the app is shorter than [MAX_FIELD_LENGTH] characters.
 */
fun Locator.replaceTextByKeyboard(value: String) {
    clickByMouse()
    val keyboard = page().keyboard()
    repeat(MAX_FIELD_LENGTH) { keyboard.press("Backspace") }
    repeat(MAX_FIELD_LENGTH) { keyboard.press("Delete") }
    keyboard.type(value)
}

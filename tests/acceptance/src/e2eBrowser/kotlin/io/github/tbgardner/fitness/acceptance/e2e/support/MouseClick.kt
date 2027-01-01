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
private const val FOCUS_POLL_MS = 20.0
private const val TYPED_MS = 1_000.0
private const val MAX_TYPING = 3

/**
 * Looks at the element that has the page's focus, also inside shadow roots. Compose puts an <input> there for the text field that has
 * its focus: it holds the field's text, and its box is the caret, inside the field. Answers "elsewhere" when the focus is not on such an
 * element inside the field's box, else "holds" or "differs": whether its text is the given one. Never answers the text itself.
 */
private const val FOCUSED_FIELD = """([x, y, width, height, text]) => {
  let active = document.activeElement
  while (active && active.shadowRoot && active.shadowRoot.activeElement) active = active.shadowRoot.activeElement
  if (!active || !['INPUT', 'TEXTAREA'].includes(active.tagName)) return 'elsewhere'
  const caret = active.getBoundingClientRect()
  const middle = caret.y + caret.height / 2
  const inside = caret.height > 0 && caret.x >= x && caret.x <= x + width && middle >= y && middle <= y + height
  return !inside ? 'elsewhere' : active.value === text ? 'holds' : 'differs'
}"""

/** The height that the bar of "Save workout" covers at the bottom of the window, with some margin. */
private const val BOTTOM_BAR_PX = 100.0

/** Lower than this, a box can be only the visible strip of a control (48 dp high), cut off by the window or by a bar. */
private const val CONTROL_PX = 44.0

/**
 * Clicks this element with the mouse at the centre of its box: waits until the element is attached and its box is
 * non-empty and the same in two polls in a row (just after a screen change, Compose reports a 0×0 box), and scrolls the
 * canvas with the mouse wheel while the centre is outside the window. Compose cuts the box at the edge of what is visible, so
 * the centre of a control of which one line shows is inside the window too, and such a control is scrolled further first (FLC-231).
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
        if (scrolls < MAX_SCROLLS && viewport != null && mayBeCutOff(box, height)) {
            page.mouse().move(viewport.width / 2.0, height / 2)
            page.mouse().wheel(0.0, cy - height / 2)
            page.waitForTimeout(POLL_MS * 2)
            scrolls++
            val moved = settledBox(element, SETTLE_MS)
            // It moved: look again. It didn't: it is as low as that, or at the end of the list, and is clicked where it is.
            if (moved == null || !moved.sameAs(box)) continue
        }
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

/** Whether [box] can be only a part of its control: it ends at the window's edge, or is lower than a control is. */
private fun mayBeCutOff(box: BoundingBox, height: Double) = box.y <= 1 || box.y + box.height >= height - 1 || box.height < CONTROL_PX

/**
 * Waits until nothing matches this locator; fails after [SETTLE_MS]. For "is not shown" right after a screen change: the accessibility
 * tree follows the canvas a moment later, so a look at once can still find the screen that was left.
 */
fun Locator.waitForNone(what: String) {
    var waited = 0.0
    while (count() > 0) {
        check(waited < SETTLE_MS) { "still shown after ${SETTLE_MS.toInt() / 1000} s: $what" }
        page().waitForTimeout(POLL_MS)
        waited += POLL_MS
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
    first().clearOfBottomBar()
    val keyboard = page().keyboard()
    repeat(MAX_TYPING) {
        clickByMouse()
        // The canvas gives the field its focus a moment after the click: keys sent at once can be lost (FLC-040).
        check(waitForFocusedField(value, SETTLE_MS) { it != "elsewhere" }) { "the text field did not get the focus after a click on it" }
        repeat(MAX_FIELD_LENGTH) { keyboard.press("Backspace") }
        repeat(MAX_FIELD_LENGTH) { keyboard.press("Delete") }
        keyboard.type(value)
        // "elsewhere": the app took the text and moved on, so there is no field to look at.
        if (waitForFocusedField(value, TYPED_MS) { it != "differs" }) return
    }
    error("the text field does not hold the typed text after $MAX_TYPING tries")
}

/** Polls what [FOCUSED_FIELD] says of this text field until [accept] takes it; false after [limitMs]. */
private fun Locator.waitForFocusedField(value: String, limitMs: Double, accept: (String) -> Boolean): Boolean {
    var waited = 0.0
    while (true) {
        val box = if (count() > 0) first().boundingBox() else null
        val state = if (box == null) "elsewhere" else page().evaluate(FOCUSED_FIELD, listOf(box.x, box.y, box.width, box.height, value))
        if (accept(state.toString())) return true
        if (waited >= limitMs) return false
        page().waitForTimeout(FOCUS_POLL_MS)
        waited += FOCUS_POLL_MS
    }
}

/**
 * Scrolls the canvas until the element is clear of the bottom of the window, where a bar such as the one of "Save workout" covers
 * the screen: a click there lands on the bar, not on the element, and what is typed after it is lost (FLC-040). Stops when the
 * element does not move any more (the end of the list) or after [MAX_SCROLLS] scrolls.
 */
private fun Locator.clearOfBottomBar() {
    val page = page()
    waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
    val viewport = page.viewportSize() ?: return
    val height = viewport.height.toDouble()
    repeat(MAX_SCROLLS) {
        val box = settledBox(this, SETTLE_MS) ?: return
        if (box.y >= 0 && box.y + box.height <= height - BOTTOM_BAR_PX) return
        page.mouse().move(viewport.width / 2.0, height / 2)
        page.mouse().wheel(0.0, box.y + box.height / 2 - height / 2)
        page.waitForTimeout(POLL_MS * 2)
        val moved = settledBox(this, SETTLE_MS)
        if (moved != null && moved.sameAs(box)) return
    }
}

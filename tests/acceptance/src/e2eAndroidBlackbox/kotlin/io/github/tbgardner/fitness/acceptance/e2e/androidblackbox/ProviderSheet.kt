package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import io.github.tbgardner.fitness.acceptance.helper.ProviderSignInForm
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import java.util.regex.Pattern
import kotlin.test.fail
import io.github.tbgardner.fitness.acceptance.helper.TestProviderPageText as Text

/**
 * Drives the stand-in provider's page (ARCH-004 D-8, §3.2 "Test provider page") in the Custom Tab the app opens on Android, the way
 * a user does: by the page's texts, never by an id (PLAN-004/TASK-9). UiAutomator sees the page through the accessibility tree, so
 * a field is the edit field below its label's text, and a checkbox is found by its text. The access code is typed,
 * never printed or logged.
 * After "Sign in", "Cancel" or "Fail" the tab hands the `fiare://auth/callback` address to the app, so [awaitClosed] waits for the
 * page to be gone and the app's package to be in front.
 */
class ProviderSheet(private val appPackage: String = BlackboxApp.APP_PACKAGE) {
    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /**
     * Waits until the page for [provider] is shown, and tells whether the test can read it: true once its first field's label is there.
     * Dismisses the browser's first-run questions on the way. The heading is not enough: the page's title has the same words, and the
     * emulator's Chrome at times draws the whole page but gives the accessibility tree only its title or heading, and stays so (the
     * dev rounds of 2026-12-27). Then the answer is false, and the page must be opened again ([openProviderSheet]).
     */
    fun awaitShown(provider: StandInProvider): Boolean {
        val heading = By.text(Text.heading(provider))
        val firstLabel = By.text(Text.ACCOUNT_ID)
        val deadline = System.currentTimeMillis() + SHEET_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (device.hasObject(heading)) return device.waitToSee(firstLabel, CONTENT_TIMEOUT)
            dismissFirstRun()
            device.waitToSee(heading, POLL)
        }
        fail("the stand-in's page \"${Text.heading(provider)}\" is not shown")
    }

    /** Saves the screen as evidence and leaves the page with Back, as a user would: the app is in front again. */
    fun leave() {
        device.saveScreen()
        device.pressBack()
        awaitClosed()
    }

    /** Fills the page for [form] with [accessCode] and presses "Sign in". "Hide my email" exists on Apple's page only. */
    fun signIn(form: ProviderSignInForm, accessCode: String) {
        type(Text.ACCOUNT_ID, form.accountId)
        type(Text.EMAIL, form.email)
        type(Text.ACCESS_CODE, accessCode)
        // The keyboard covers the page's lower part: on Apple's page, one checkbox longer than Google's, a tap on "Sign in" did not
        // reach the button (FLC-086).
        device.closeKeyboard()
        setChecked(Text.EMAIL_IS_VERIFIED, form.emailVerified, atFirst = true)
        // Google's page has no such checkbox, so only a form that needs it waits for it.
        if (form.hideEmail || checkbox(Text.HIDE_MY_EMAIL, wait = false) != null) {
            setChecked(Text.HIDE_MY_EMAIL, form.hideEmail, atFirst = false)
        }
        press(Text.SIGN_IN)
    }

    /** Presses "Cancel": the callback has `error=access_denied`. */
    fun cancel() = press(Text.CANCEL)

    /** Presses "Fail": the callback has a provider error. */
    fun fail() = press(Text.FAIL)

    /** Waits until the page is gone and the app is in front again: the callback address was handed to the app. */
    fun awaitClosed() {
        if (!device.waitToSee(By.pkg(appPackage).depth(0), SHEET_TIMEOUT)) {
            fail("the app did not come back from the stand-in's page")
        }
    }

    private fun type(label: String, value: String) {
        // Chrome 145 shows a bar of its own above the keyboard, which covers the page's last field (FLC-165).
        device.closeKeyboard()
        fieldBelow(label).setTextQuietly(value)
        device.waitForIdle()
    }

    /** The edit field whose top is nearest below the label's text. */
    private fun fieldBelow(label: String): UiObject2 {
        val text = find(By.text(label)).visibleBounds
        return device.wait(Until.findObjects(By.clazz("android.widget.EditText")), SHEET_TIMEOUT).orEmpty()
            .filter { it.visibleBounds.top >= text.top - TOLERANCE }
            .minByOrNull { it.visibleBounds.top - text.top }
            ?: fail("no field below \"$label\"")
    }

    private fun checkbox(label: String, wait: Boolean = true): UiObject2? {
        val selectors = listOf(
            By.checkable(true).text(label),
            By.checkable(true).desc(label),
            By.checkable(true).textContains(label),
            By.checkable(true).descContains(label),
            By.clazz("android.widget.CheckBox").textContains(label), // Chrome 145 calls no checkbox checkable (FLC-165)
        )
        repeat(if (wait) 2 else 1) {
            selectors.forEach { selector -> device.findObject(selector)?.let { return it } }
            if (wait) device.waitToSee(selectors[0], POLL)
        }
        return null
    }

    /**
     * Sets the checkbox, and returns once the page shows it so: "Sign in" pressed earlier would send the old value. Chrome 145 doesn't
     * tell whether a checkbox is ticked: then the page's own state when it opens ([atFirst]) is what the click changes (FLC-165).
     */
    private fun setChecked(label: String, wanted: Boolean, atFirst: Boolean) {
        val box = checkbox(label) ?: fail("no checkbox \"$label\"")
        if (!box.isCheckable) {
            if (wanted != atFirst) box.click()
            device.waitForIdle()
            Thread.sleep(SETTLE)
            return
        }
        if (box.isChecked == wanted) return
        box.click()
        val deadline = System.currentTimeMillis() + CHECK_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            device.waitForIdle()
            dropKeptScreen()
            if (checkbox(label)?.isChecked == wanted) return
        }
        device.saveScreen()
        fail("the checkbox \"$label\" did not become ${if (wanted) "checked" else "unchecked"}")
    }

    private fun press(name: String) = find(By.clazz("android.widget.Button").text(name)).click()

    /** The object of [selector], scrolling the page down when it is below the keyboard or the screen's edge. */
    private fun find(selector: BySelector): UiObject2 {
        repeat(SCROLLS) {
            device.waitToFind(selector, POLL)?.let { return it }
            device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, SCROLL_PERCENT)
        }
        return device.findObject(selector) ?: run {
            device.saveScreen()
            fail("not shown on the stand-in's page: $selector")
        }
    }

    /** Chrome's first-run screens that can come before the page when the emulator's browser was never opened. */
    private fun dismissFirstRun() {
        BROWSER_FIRST_RUN.forEach { name ->
            device.findObject(byWords(name))?.click()
        }
    }

    private companion object {
        const val SHEET_TIMEOUT = 30_000L
        const val POLL = 2_000L
        const val CONTENT_TIMEOUT = 6_000L
        const val CHECK_TIMEOUT = 5_000L
        const val SETTLE = 500L
        const val SCROLLS = 4
        const val SCROLL_PERCENT = 0.8f
        const val TOLERANCE = 4
    }
}

/** The buttons that answer the browser's first questions when it was never opened before. */
internal val BROWSER_FIRST_RUN =
    listOf("Use without an account", "Stay signed out", "No thanks", "No, thanks", "Accept & continue", "Got it")

/** The button with these words, in capitals or not: Android 8's Chrome shows "ACCEPT & CONTINUE" (FLC-170). */
internal fun byWords(words: String): BySelector = By.text(Pattern.compile(Pattern.quote(words), Pattern.CASE_INSENSITIVE))

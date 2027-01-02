package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.util.Base64
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertTrue
import kotlin.test.fail

private const val LOG_OUT = "Log out"
private const val PROFILE = "Profile"
private const val NAVIGATION_BAR = "Navigation bar"
private const val LOG_WORKOUT = "Log workout"
private const val SAVE_WORKOUT = "Save workout"
private const val KEYBOARD_TIMEOUT = 5_000L
private const val KEYBOARD_OPENING = 3_000L
private const val KEYBOARD_POLL = 200L

/** The texts of the screens (DES-001 §3.2; PLAN-001/TASK-14 Q-TASK-14-1). */
object ScreenText {
    const val LOG_IN = "Log in"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val EMAIL_FIELD = "Email"
    const val PASSWORD_FIELD = "Password"
    const val CODE_FIELD = "Code"
    const val VERIFY_BUTTON = "Verify"
    const val SIGN_UP_BUTTON = "Sign up"
    const val PRIVACY_NOTICE_CHECKBOX = "privacy notice"
}

/**
 * Closes the keyboard when it is shown, and waits until it is gone: the back key would leave the screen when it is not shown. The
 * browser's page needs it too ([ProviderSheet], FLC-086).
 */
internal fun UiDevice.closeKeyboard() {
    fun shown() = executeShellCommand("dumpsys input_method").contains("mInputShown=true")
    if (!shown()) return
    // "Shown" is already said while the keyboard opens, and then the back key goes to the app: wait for the keyboard's window.
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val opened = System.currentTimeMillis() + KEYBOARD_OPENING
    while (automation.windows.none { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } && System.currentTimeMillis() < opened) {
        Thread.sleep(KEYBOARD_POLL)
    }
    waitForIdle()
    executeShellCommand("input keyevent KEYCODE_BACK")
    val deadline = System.currentTimeMillis() + KEYBOARD_TIMEOUT
    while (shown() && System.currentTimeMillis() < deadline) Thread.sleep(KEYBOARD_POLL)
    waitForIdle()
}

/**
 * The texts of the workout screen that PLAN-010 adds or moves (ARCH-010 §3.2). The helpers of [BlackboxApp] use them to open a menu
 * or a closed exercise first, to go back, and to close a hint: each does nothing where the screen has no such thing, so the same
 * helper works on the screen of today and on the new one.
 */
object WorkoutScreenText {
    const val MORE = "More"
    const val BACK = "Back"
    const val CANCEL = "Cancel"
    const val DISCARD_WORKOUT = "Discard workout"
    const val DISCARD_CHANGES = "Discard changes"
    const val DELETE_WORKOUT = "Delete workout"
    const val REMOVE_EXERCISE = "Remove exercise"

    fun moreFor(exercise: String) = "More for $exercise"

    fun remove(exercise: String) = "Remove $exercise"

    fun reps(exercise: String, set: Int) = "$exercise set $set reps"

    /** The five hints, with the words of §3.2: each bubble is a button that says exactly its text. */
    val HINTS = listOf(
        "Drop set. Links this set to the one above, when you go on with less weight and no rest.",
        "Next field. From reps to weight, then on to the next set or exercise.",
        "Add set. Adds one more set to this exercise.",
        "Swipe to remove. Pull a set to the left and it\u2019s gone.",
        "Set done. Closes the keyboard and, with the rest timer on, starts your rest.",
    )
}

private val HINT_TEXT: java.util.regex.Pattern =
    java.util.regex.Pattern.compile(WorkoutScreenText.HINTS.joinToString("|") { java.util.regex.Pattern.quote(it) })

/** "<exercise> set <n> reps" and "<exercise> set <n> weight (kg)": the exercise a set's field belongs to. */
private val SET_FIELD_LABEL = Regex("^(.+) set \\d+ (reps|weight \\(kg\\))$")

/** What a closed exercise's card says under its name: "<n> sets · …", "1 set · …" or "No sets yet" (§3.2). */
private val CLOSED_SUMMARY: java.util.regex.Pattern = java.util.regex.Pattern.compile("^(\\d+ sets? · .*|No sets yet)$")

/**
 * The app under test runs as its own app, so this module sees it only through the shell, UiAutomator and the accessibility tree.
 * [permissions] are given to the app through the shell right after its data is cleared, before it starts (PLAN-006/TASK-8).
 */
class BlackboxApp(private val packageName: String = APP_PACKAGE, permissions: Set<PhonePermission> = emptySet()) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)

    private fun shell(command: String): String = device.executeShellCommand(command).trim()

    init {
        // Each test starts as on a fresh install (FLC-006, PLAN-001/TASK-29 Q-TASK-29-6): since TASK-29 the app keeps its session
        // in a private file, so a test that ends signed in would open the next one on the signed-in screen. These tests run in
        // their own process, so `pm clear` can end the app and empty its data.
        assertTrue(shell("pm clear $packageName") == "Success", "the app's data was cleared")
        // PLAN-004/TASK-33: the Custom Tab of a provider sign-in shares the browser's cookies, so a case would meet the Cognito session
        // of the one before it (ARCH-004 D-11). The browser that shows the sheet is cleared too, next to the app's own data.
        val browser = sheetBrowserPackage()
        assertTrue(shell("pm clear $browser") == "Success", "the data of the browser $browser was cleared")
        waitUntilGone()
        // PLAN-006/TASK-8: `pm clear` took the permissions away, so they are given now, through the shell, before the app starts.
        // A permission that the app does not declare (yet) is not given and is no error.
        if (permissions.isNotEmpty()) PhoneControl().givePermissions(packageName, permissions)
    }

    /**
     * `pm clear` returns before Android has removed the old app's task, and that late clean-up ("remove task") can also end an app
     * that was opened in the meantime. So this waits until neither the process nor the task is there. It checks nothing itself, and
     * the clean-up can still come later than that: [openFromLauncher] opens such an app again.
     */
    private fun waitUntilGone() {
        fun hasTask() = shell("dumpsys activity recents").lineSequence().any { "Recent #" in it && packageName in it }
        val deadline = System.currentTimeMillis() + TIMEOUT
        while ((pid() != null || hasTask()) && System.currentTimeMillis() < deadline) Thread.sleep(STALE_WAIT)
        device.waitForIdle()
    }

    /**
     * The package of the browser that shows the provider's sheet: the one the system opens an https address with (Custom Tabs use
     * the default browser). When the system names no single browser (a chooser), Chrome, which the emulator's images have.
     */
    private fun sheetBrowserPackage(): String {
        val resolved = shell(
            "cmd package resolve-activity --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d https://example.com",
        ).lineSequence().lastOrNull { it.contains('/') }?.substringBefore('/')?.trim()
        return resolved?.takeIf { it.isNotEmpty() && it != "android" && it != packageName } ?: DEFAULT_BROWSER
    }

    /** The app's process id, or null while the process is not running. */
    fun pid(): Int? = shell("pidof $packageName").split(Regex("\\s+")).firstOrNull()?.toIntOrNull()

    /**
     * Opens the app as the launcher does (its launcher activity), without a new instrumentation run. Only when the app has no process
     * after the wait, because Android ended it or never started it, it is opened again: an app that runs and shows nothing fails.
     */
    fun openFromLauncher() {
        repeat(LAUNCH_ATTEMPTS) { attempt ->
            // A launch without a process leaves an empty window in front: leave it before the next one.
            if (attempt > 0) device.pressHome()
            // No system keys among its events: without this, monkey refuses to start on a device that has none (the arm64 emulator).
            shell("monkey --pct-syskeys 0 -p $packageName -c android.intent.category.LAUNCHER 1")
            if (device.waitToSee(By.pkg(packageName), TIMEOUT)) return
            if (pid() != null) failWithScreen("the app was opened from the launcher and shows no window")
        }
        failWithScreen("the app was not opened from the launcher in $LAUNCH_ATTEMPTS attempts")
    }

    /** "The OS ends the app in the background": Home, end the process, check that it ended. Returns nothing; the test compares pids. */
    fun sendToBackgroundAndEndProcess() {
        device.pressHome()
        device.waitForIdle()
        // `am kill` does nothing while Android still counts the app as in front, which it can for a moment after Home: asked again
        // until the process is gone. On Android 8 it did nothing at all (FLC-165): after half the time the process gets the signal that
        // Android itself ends a background process with. The shell may send it as the app, because the tested build is debuggable.
        val start = System.currentTimeMillis()
        do {
            shell("am kill $packageName")
            Thread.sleep(KILL_POLL)
            val left = pid()
            if (left != null && System.currentTimeMillis() > start + TIMEOUT / 2) shell("run-as $packageName kill -9 $left")
        } while (pid() != null && System.currentTimeMillis() < start + TIMEOUT)
        assertTrue(pid() == null, "the app's process ended")
    }

    private fun find(selector: BySelector): UiObject2 {
        device.waitToSee(selector, TIMEOUT)
        return device.findObject(selector) ?: fail("not shown: $selector")
    }

    private fun byLabel(label: String, substring: Boolean = false): BySelector =
        if (substring) By.text(java.util.regex.Pattern.compile("(?i).*$label.*")) else By.text(label)

    /**
     * The edit field of this label. The accessibility tree shows the label as a TextView inside the EditText, with the
     * EditText's own text and description empty (FLC-021), so the lookups by own text and description are fallbacks.
     */
    private fun fieldSelector(label: String): BySelector = By.clazz("android.widget.EditText").hasDescendant(By.text(label))

    /**
     * The edit field whose label is only read, not drawn, such as "Search exercises" and a set's fields (UXD-005 §3): the label is
     * the description of an element inside the EditText.
     */
    private fun describedFieldSelector(label: String): BySelector = By.clazz("android.widget.EditText").hasDescendant(By.desc(label))

    private fun fieldSelectors(label: String) = listOf(fieldSelector(label), describedFieldSelector(label))

    private fun field(label: String): UiObject2 {
        val editText = By.clazz("android.widget.EditText")
        return waitToFindAny(fieldSelectors(label) + listOf(editText.text(label), editText.desc(label)), TIMEOUT)
            ?: failWithScreen("no field $label")
    }

    /** The element of the first of [selectors] that is shown within [timeout], or null. */
    private fun waitToFindAny(selectors: List<BySelector>, timeout: Long): UiObject2? {
        val deadline = System.currentTimeMillis() + timeout
        while (true) {
            selectors.firstNotNullOfOrNull { device.findObject(it) }?.let { return it }
            if (System.currentTimeMillis() >= deadline) return null
            Thread.sleep(STALE_WAIT)
            dropKeptScreen()
        }
    }

    /**
     * Types [value] into the field as a keyboard does (FLC-028). No UiObject2 is held across the screen's redraws: the device is
     * waited idle, the field found, clicked, and the value sent with the shell's `input text`; then the field is looked up again
     * and its text checked (not for the password field). A stale object while looking is retried; a field that does not end up with the value saves the
     * screen and tree through [failWithScreen].
     */
    fun type(label: String, value: String) {
        prepareField(label)
        var shown: String? = null
        repeat(TYPE_ATTEMPTS) {
            device.waitForIdle()
            try {
                field(label).click()
                device.waitForIdle()
                // Only a focused field takes the keys: a field that is leaving the screen takes the click and focuses nothing.
                // A fresh lookup, not the clicked object, which may be stale by now.
                val focused = waitToFindAny(fieldSelectors(label).map { it.focused(true) }, FOCUS_TIMEOUT)
                if (focused != null) {
                    focused.text = ""
                    runShellQuietly("input text ${inputTextArgument(value)}")
                    device.waitForIdle()
                    // Compose reports a password field's masked text to accessibility: its text can never match, so it is not checked.
                    if (label == ScreenText.PASSWORD_FIELD) return
                    shown = field(label).text
                    if (shown == value) return
                }
            } catch (e: StaleObjectException) {
                // Looked up again in the next attempt.
            }
            // Not the same second again: let the screen settle before the next attempt.
            device.waitForIdle()
            Thread.sleep(STALE_WAIT)
        }
        // The values are never printed (D-12): the field and the lengths only.
        failWithScreen("the field $label holds ${shown?.length ?: "no"} characters instead of the ${value.length} typed")
    }

    /** Waits until the screen with this selector is shown: a screen change is finished before the next step looks for a field. */
    private fun waitForScreen(selector: BySelector, what: String) {
        if (!device.waitToSee(selector, TIMEOUT)) failWithScreen("the $what screen was not shown")
        device.waitForIdle()
    }

    /**
     * [value] as the argument of `input text` (a space is `%s` there). No shell quotes: executeShellCommand runs no shell, so
     * quotes would be typed as characters (FLC-031).
     */
    private fun inputTextArgument(value: String): String = value.replace(" ", "%s")

    private fun retryWhenStale(action: () -> Unit) = retryWhenStaleValue(action)

    /**
     * Presses the button with this text or label. Not only clickable nodes: Compose can give the text to a node inside the
     * clickable one, and a click at the text's centre reaches the button like a user's tap (FLC-016).
     */
    fun press(text: String) {
        closeHint()
        retryWhenStale {
            // Text and label at once: an icon has only a label, and waiting for its text first takes the whole wait (FLC-242).
            val button = waitToFindAny(listOf(By.text(text), By.desc(text)), TIMEOUT) ?: failWithScreen("no button $text")
            button.click()
        }
        device.waitForIdle()
    }

    /**
     * Fails with [message] after saving the screen and its accessibility tree to [SCREENS_DIR] on the device, which
     * run-android-e2e.sh pulls into the uploaded results (FLC-016). Saving them is never the failure.
     */
    private fun failWithScreen(message: String): Nothing {
        device.saveScreen()
        fail(message)
    }

    /** Closes the keyboard when it is shown. */
    fun closeKeyboard() = device.closeKeyboard()

    /** Before a field is used: a hint is closed, and the exercise of a set's field is opened when it is closed. */
    private fun prepareField(label: String) {
        closeHint()
        val exercise = SET_FIELD_LABEL.matchEntire(label)?.groupValues?.get(1) ?: return
        dropKeptScreen()
        if (fieldNow(label) == null) openExercise(exercise)
    }

    /** The field now on the screen, or null; no waiting. */
    private fun fieldNow(label: String): UiObject2? {
        val editText = By.clazz("android.widget.EditText")
        return waitToFindAny(fieldSelectors(label) + listOf(editText.text(label), editText.desc(label)), 0)
    }

    /** The bubble of the hint with exactly these words, now on the screen, or null; the screen is read anew, without waiting. */
    private fun hintNow(text: String): UiObject2? {
        dropKeptScreen()
        return device.findObject(By.text(text)) ?: device.findObject(By.desc(text))
    }

    /** The words of the hint on the screen, or null when there is none; the screen is read anew, without waiting. */
    private fun shownHint(): String? = retryWhenStaleValue {
        dropKeptScreen()
        device.findObject(By.text(HINT_TEXT))?.text ?: device.findObject(By.desc(HINT_TEXT))?.contentDescription
    }

    /** The words of the next hint after one was closed, or null when none comes within [NEXT_HINT]. */
    private fun nextHint(): String? {
        val deadline = System.currentTimeMillis() + NEXT_HINT
        while (true) {
            shownHint()?.let { return it }
            if (System.currentTimeMillis() >= deadline) return null
            Thread.sleep(HINT_POLL)
        }
    }

    /**
     * Closes the hint when one is shown, by a tap on its bubble (ARCH-010 D-7: the whole bubble is a button; a tap on it goes nowhere
     * else), and waits until it is gone. The next hint can follow at once, when its moment is there already (D-7): it is closed the
     * same way, until none is left. A closed hint never comes back, so one that does fails the test. Tells whether there was one. It
     * does not wait for a first one to come: every step of this class calls it first, so a hint that has appeared never stands between
     * the user and the control.
     */
    fun closeHint(): Boolean {
        val closed = mutableSetOf<String>()
        var hint = shownHint()
        while (hint != null) {
            val shown: String = hint
            if (!closed.add(shown)) failWithScreen("the hint was closed and is shown again: $shown")
            retryWhenStale { hintNow(shown)?.click() }
            val deadline = System.currentTimeMillis() + TIMEOUT
            while (hintNow(shown) != null) {
                if (System.currentTimeMillis() >= deadline) failWithScreen("the hint was tapped and is still shown: $shown")
                Thread.sleep(HINT_POLL)
            }
            device.waitForIdle()
            hint = nextHint()
        }
        return closed.isNotEmpty()
    }

    /** True when the button or label [text] is on the screen now (no wait). */
    private fun isOnScreen(text: String): Boolean {
        dropKeptScreen()
        return device.hasObject(By.text(text)) || device.hasObject(By.desc(text))
    }

    /**
     * Presses [entry] of a menu: the menu is opened first with the icon named [menu] when [entry] is not shown, as on the new
     * screen; on the screen of today the entry is a button and is pressed at once.
     */
    fun pressInMenu(entry: String, menu: String = WorkoutScreenText.MORE) {
        closeHint()
        if (!isOnScreen(entry)) press(menu)
        press(entry)
    }

    fun discardWorkout() = pressInMenu(WorkoutScreenText.DISCARD_WORKOUT)

    fun discardChanges() = pressInMenu(WorkoutScreenText.DISCARD_CHANGES)

    fun deleteWorkout() = pressInMenu(WorkoutScreenText.DELETE_WORKOUT)

    /** The card of a closed exercise: a button with the exercise's name and the summary of its sets (§3.2). */
    private fun closedExercise(exercise: String): BySelector =
        By.clickable(true).hasDescendant(By.text(exercise)).hasDescendant(By.text(CLOSED_SUMMARY))

    /** Opens the exercise when it is closed (a tap on its card); does nothing when it is open or the screen has no cards. */
    fun openExercise(exercise: String) {
        closeHint()
        dropKeptScreen()
        val card = device.findObject(closedExercise(exercise)) ?: return
        retryWhenStale { card.click() }
        device.waitForIdle()
    }

    /** Removes the exercise: its button on the screen of today, else the entry "Remove exercise" in its menu, after it is opened. */
    fun removeExercise(exercise: String) {
        closeHint()
        if (isOnScreen(WorkoutScreenText.remove(exercise))) {
            press(WorkoutScreenText.remove(exercise))
        } else {
            openExercise(exercise)
            pressInMenu(WorkoutScreenText.REMOVE_EXERCISE, WorkoutScreenText.moreFor(exercise))
        }
    }

    /** Goes back with the icon "Back" where the screen has it (not the muscle group of that name, which has text); else with "Cancel". */
    fun goBack() {
        closeHint()
        dropKeptScreen()
        val icon = device.findObjects(By.clickable(true).desc(WorkoutScreenText.BACK)).firstOrNull { it.text.isNullOrEmpty() }
        if (icon != null) {
            retryWhenStale { icon.click() }
            device.waitForIdle()
        } else {
            press(WorkoutScreenText.CANCEL)
        }
    }

    /** The phone's own back button, once; waits for the screen to settle. */
    fun pressPhoneBack() = PhoneInput.pressBack()

    /** True while the phone's keyboard is on the screen. */
    fun keyboardIsShown(): Boolean = PhoneInput.keyboardTop() != null

    /** Taps the field and waits until the phone's own keyboard is on the screen. */
    fun openKeyboardOn(label: String) {
        prepareField(label)
        retryWhenStale { field(label).click() }
        PhoneInput.awaitKeyboardTop()
        device.waitForIdle()
    }

    /** Waits until the cursor is in the field, without a tap on it; fails when it does not come there (FLC-234). */
    fun seeCursorIn(label: String) {
        dropKeptScreen()
        waitToFindAny(fieldSelectors(label).map { it.focused(true) }, TIMEOUT) ?: failWithScreen("the cursor is not in the field $label")
    }

    /** Waits until the field lies wholly above the phone's keyboard (the keyboard's window, read from the phone). */
    fun seeFieldAboveKeyboard(label: String) =
        PhoneInput.awaitAbove("the field $label") { fieldNow(label)?.visibleBounds }.also { device.waitForIdle() }

    /** Waits until the button or label [name] (a keyboard bar's icon, for one) lies wholly above the phone's keyboard. */
    fun seeAboveKeyboard(name: String) = PhoneInput.awaitAbove("\"$name\"") {
        (device.findObject(By.desc(name)) ?: device.findObject(By.text(name)))?.visibleBounds
    }

    /**
     * Swipes set [n] of [exercise] to the left across the width of the screen: a short swipe ([far] false) shows what the set offers,
     * a far one removes it (§3.2). The swipe is made on the row of the set's reps field, at the height of that field.
     */
    fun swipeSetLeft(exercise: String, n: Int, far: Boolean) {
        retryWhenStale {
            val reps = field(WorkoutScreenText.reps(exercise, n)).visibleBounds
            PhoneInput.swipeRowLeft(reps, if (far) PhoneInput.FAR_SWIPE else PhoneInput.SHORT_SWIPE)
        }
    }

    /**
     * Scrolls the screen down, as a user does, until one of [selectors] is shown: UiAutomator does not see what is below the visible part
     * (FLC-086). It checks nothing itself: the step that follows looks the element up and fails when it is not there.
     */
    private fun scrollDownTo(vararg selectors: BySelector) {
        repeat(SCROLLS) {
            if (waitToFindAny(selectors.toList(), SHORT_TIMEOUT) != null) return
            retryWhenStale { device.findObject(By.pkg(packageName).scrollable(true))?.scroll(Direction.DOWN, SCROLL_PERCENT) }
            device.waitForIdle()
        }
    }

    /** Presses the button [text] of a form: closes the keyboard, which covers the form's lower part, and scrolls down to it. */
    fun pressInForm(text: String) {
        closeKeyboard()
        scrollDownTo(By.text(text), By.desc(text))
        press(text)
    }

    /** Scrolls down to the field [label] when it is below the visible part of the screen. */
    fun scrollToField(label: String) = scrollDownTo(*fieldSelectors(label).toTypedArray())

    /** Scrolls the screen down until it can't scroll any further: the end of the content, with nothing left below (TC-1.3.3). */
    fun scrollToEnd() {
        device.waitForIdle()
        repeat(MAX_SCROLLS_TO_END) {
            val more = retryWhenStaleValue {
                device.findObject(By.pkg(packageName).scrollable(true))?.scroll(Direction.DOWN, SCROLL_PERCENT) ?: false
            }
            device.waitForIdle()
            if (!more) return
        }
        failWithScreen("the screen did not reach its end after $MAX_SCROLLS_TO_END scrolls")
    }

    private fun <T> retryWhenStaleValue(action: () -> T): T {
        repeat(STALE_RETRIES - 1) {
            try {
                return action()
            } catch (e: StaleObjectException) {
                Thread.sleep(STALE_WAIT)
                // The lookup of the next try must read the screen: the kept copy can still hold the element that is gone (FLC-231).
                dropKeptScreen()
            }
        }
        return try {
            action()
        } catch (e: StaleObjectException) {
            device.saveScreen()
            throw e
        }
    }

    fun signUp(email: String, password: String) {
        press(ScreenText.SIGN_UP_BUTTON)
        // The login screen has an Email field too: wait for what only the sign-up screen shows.
        waitForScreen(byLabel(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true), "sign-up")
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        // The keyboard covers the form's lower part since the wordmark moved it down (FLC-040): close it first.
        closeKeyboard()
        find(byLabel(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true)).click()
        press(ScreenText.SIGN_UP_BUTTON)
        waitForScreen(fieldSelector(ScreenText.CODE_FIELD), "code entry")
    }

    fun chooseVerifyYourEmail() {
        press(ScreenText.VERIFY_YOUR_EMAIL)
        // The login screen has an Email field too: wait for the Code field, which only this screen has.
        waitForScreen(fieldSelector(ScreenText.CODE_FIELD), "verify your email")
    }

    fun enterEmailAndCode(email: String, code: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.CODE_FIELD, code)
        press(ScreenText.VERIFY_BUTTON)
    }

    fun logIn(email: String, password: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        // The keyboard covers "Log in" since the Apple and Google buttons moved the form down: close it first, as signUp does.
        closeKeyboard()
        press(ScreenText.LOG_IN)
    }

    /** Waits until an element whose text or accessibility label contains [part] is shown (a calendar day's merged label, for one). */
    fun seeLabelContaining(part: String) {
        val shown = device.waitToSee(By.descContains(part), TIMEOUT) ||
            device.waitToSee(By.textContains(part), SHORT_TIMEOUT)
        if (!shown) failWithScreen("no element is labelled with \"$part\"")
    }

    /**
     * Waits until the button whose label has the parts [first] and [other] is shown, such as a calendar day and its dot. Android gives
     * the parts of a button's merged label as nodes inside the button, never as one text (FLC-086); a screen reader reads them together.
     */
    fun seeButtonLabelled(first: String, other: String) {
        val button = By.clickable(true).hasChild(By.desc(first)).hasChild(By.desc(other))
        if (!device.waitToSee(button, TIMEOUT)) failWithScreen("no button is labelled with \"$first\" and \"$other\"")
    }

    /** Presses the element whose accessibility label contains [part], as a user taps it. */
    fun pressLabelContaining(part: String) {
        retryWhenStale {
            val element = device.waitToFind(By.descContains(part), TIMEOUT)
                ?: failWithScreen("no element is labelled with \"$part\"")
            element.click()
        }
        device.waitForIdle()
    }

    /** Whether a field with this label is shown now (no wait). */
    fun hasField(label: String): Boolean = fieldSelectors(label).any { device.hasObject(it) }

    /** Waits until the notice step ("One more step") or a signed-in screen is shown and tells which; fails with the screen otherwise. */
    fun noticeStepOrSignedIn(noticeHeading: String): Boolean {
        val deadline = System.currentTimeMillis() + NEXT_SCREEN_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (device.hasObject(By.text(noticeHeading))) return true
            if (signedInSelectors.any { device.hasObject(it) }) return false
            Thread.sleep(STALE_WAIT)
            dropKeptScreen()
        }
        failWithScreen("neither the notice step nor a signed-in screen was shown")
    }

    /** Waits until the field [label] shows the number [expected] (its text read as a number: "60" and "60.0" are the same). */
    fun seeFieldNumber(label: String, expected: Double) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        var shown: String? = null
        while (System.currentTimeMillis() < deadline) {
            shown =
                try {
                    field(label).text
                } catch (e: StaleObjectException) {
                    null
                }
            if (shown?.trim()?.toDoubleOrNull() == expected) return
            Thread.sleep(STALE_WAIT)
        }
        failWithScreen("the field $label holds \"$shown\" instead of $expected")
    }

    fun assertLoginScreenShown() {
        find(By.text(ScreenText.LOG_IN))
    }

    private val signedInSelectors = listOf(By.text(PROFILE))

    /** Logged in (DES-002 D-5): the navigation bar's "Profile" entry is shown; waits for it. */
    fun assertLoggedIn() {
        val shown = signedInSelectors.any { device.waitToSee(it, TIMEOUT / signedInSelectors.size) } ||
            signedInSelectors.any { device.hasObject(it) }
        assertTrue(shown, "a signed-in screen is shown")
    }

    /** No signed-in screen is shown: read from the screen itself, never from a kept copy of an earlier one (FLC-088). */
    fun assertNotLoggedIn() {
        dropKeptScreen()
        assertTrue(signedInSelectors.none { device.hasObject(it) }, "no signed-in screen is shown")
    }

    /** Signs out: "Log out" is on Profile (D-5, Q-1), so "Profile" is chosen first. */
    fun signOut() {
        assertLoggedIn()
        press(PROFILE)
        press(LOG_OUT)
    }

    /** Waits for the signed-in screen; when the login screen comes instead (the session ended), logs in again. */
    fun seeSignedInOrLogInAgain(email: String, password: String) {
        val signedIn = By.text(PROFILE)
        val login = By.text(ScreenText.LOG_IN)
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (!device.hasObject(signedIn) && !device.hasObject(login) && System.currentTimeMillis() < deadline) Thread.sleep(200)
        if (!device.hasObject(signedIn)) logIn(email, password)
        assertLoggedIn()
    }

    /**
     * Starts a new workout with the calendar's own "Log workout" button. An empty month and a selected day without a workout each
     * have a button with that text too (ARCH-005 §3.2): the app draws the floating button after the screen's content, so it comes
     * last in the tree's order, and that one is pressed.
     */
    fun startNewWorkout() = pressLast(LOG_WORKOUT)

    /**
     * Waits for the search result row [name] of the exercise picker and chooses it. The search field holds the same text, so the
     * row is waited for by its details button, which no other element has, with the keyboard closed (FLC-086).
     */
    fun chooseResult(name: String) {
        closeKeyboard()
        seeLabelContaining("Details of $name")
        chooseRow(name)
    }

    /**
     * Closes the keyboard, presses "Save workout" and waits until the save has finished. The calendar is shown at once, while the
     * workout is still being saved; "Log workout" can be pressed only after the API stored it (CP-005/US-3, ARCH-005 D-6).
     */
    fun saveWorkout() {
        closeKeyboard()
        press(SAVE_WORKOUT)
        val button = By.clickable(true).enabled(true)
        // Compose can give the text to the button itself or to a node inside it (FLC-016).
        val logWorkout = listOf(By.copy(button).text(LOG_WORKOUT), By.copy(button).hasDescendant(By.text(LOG_WORKOUT)))
        val saved = waitToFindAny(logWorkout, SAVE_TIMEOUT)
        if (saved == null) failWithScreen("\"$LOG_WORKOUT\" can't be pressed after \"$SAVE_WORKOUT\": the save has not finished")
    }

    /** Closes the keyboard when it is shown, so that the buttons below the fields can be reached. */
    fun hideKeyboard() = closeKeyboard()

    /** The text the field [label] holds. */
    fun fieldText(label: String): String = field(label).text.orEmpty()

    /** The text and the accessibility label of the message are shown: each equals [value] (waits for both). */
    fun assertMessage(value: String) {
        assertTrue(device.waitToSee(By.text(value), TIMEOUT), "the message's text is shown")
        assertTrue(device.waitToSee(By.desc(value), TIMEOUT), "the message's accessibility label is shown")
    }

    /** From the login screen to the sign-up screen: waits for what only that screen shows (its privacy-notice checkbox). */
    fun openSignUpScreen() {
        press(ScreenText.SIGN_UP_BUTTON)
        waitForScreen(byLabel(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true), "sign-up")
    }

    /** The sign-up screen is shown (PLAN-004/TASK-25): its privacy-notice checkbox. */
    fun assertSignUpScreenShown() = waitForScreen(byLabel(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true), "sign-up")

    /** The login screen is shown and the sign-up screen is not. */
    fun assertLoginScreenNotSignUp() {
        assertLoginScreenShown()
        dropKeptScreen()
        assertTrue(!device.hasObject(byLabel(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true)), "the sign-up screen is not shown")
    }

    /** The text or the accessibility label [text] is shown (waits for it). */
    fun see(text: String) {
        val shown = device.waitToSee(By.text(text), TIMEOUT) || device.waitToSee(By.desc(text), SHORT_TIMEOUT)
        if (!shown) failWithScreen("not shown: $text")
    }

    /**
     * Waits until the page the app opened in the browser shows [text]. A browser whose data was cleared can ask its first-run [questions]
     * at any moment before the page, so they are answered for as long as the page isn't shown, not looked for once.
     */
    fun seeInBrowser(text: String, questions: List<String>) {
        val deadline = System.currentTimeMillis() + BROWSER_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (waitToFindAny(listOf(By.text(text), By.desc(text)), SHORT_TIMEOUT) != null) return
            for (question in questions) {
                try {
                    device.findObject(byWords(question))?.click()
                } catch (e: StaleObjectException) {
                    // The question has just left the screen; looked for again in the next round.
                }
            }
        }
        failWithScreen("not shown in the browser: $text")
    }

    /** True when the text or label [text] is shown now. */
    fun isShown(text: String): Boolean = device.hasObject(By.text(text)) || device.hasObject(By.desc(text))

    /** An element whose label or text matches [pattern] (the whole value) is shown (waits for it). */
    fun seeMatching(pattern: String) {
        val regex = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.DOTALL)
        val shown = device.waitToSee(By.desc(regex), TIMEOUT) || device.waitToSee(By.text(regex), SHORT_TIMEOUT)
        if (!shown) failWithScreen("nothing shown matches $pattern")
    }

    /** Presses the last element with this text or label: the floating "Log workout" button is drawn after the screen's content. */
    fun pressLast(text: String) {
        retryWhenStale {
            device.waitToSee(By.text(text), TIMEOUT)
            val all = device.findObjects(By.text(text)) + device.findObjects(By.desc(text))
            (all.lastOrNull() ?: failWithScreen("no button $text")).click()
        }
        device.waitForIdle()
    }

    /** Presses the row or button [name] that is not the search field holding the same text. */
    fun chooseRow(name: String) {
        retryWhenStale {
            device.waitToSee(By.text(name), TIMEOUT)
            val row = (device.findObjects(By.text(name)) + device.findObjects(By.desc(name)))
                .firstOrNull { it.className != "android.widget.EditText" && it.parent?.className != "android.widget.EditText" }
                ?: failWithScreen("no row $name")
            row.click()
        }
        device.waitForIdle()
    }

    /** Ticks the checkbox with the text [text] (a click on its text, as a user's tap) and closes the keyboard. */
    fun tick(text: String) {
        closeKeyboard()
        find(byLabel(text, substring = true)).click()
        device.waitForIdle()
    }

    /** A screenshot per case in the test APK's external files folder evidence/<case-id>/. */
    fun screenshot(caseId: String, name: String) {
        val folder = File(instrumentation.context.getExternalFilesDir(null), "evidence/$caseId").also { it.mkdirs() }
        device.takeScreenshot(File(folder, "$name.png"))
    }

    /**
     * The value of an auth message's string resource (DES-001 §3.1), read from the installed app's package: Compose resources
     * keep values/strings.xml as composeResources/<package>/values/strings.commonMain.cvr, lines `string|<key>|<base64 value>`.
     */
    fun message(key: String): String {
        val apk = shell("pm path $packageName").lineSequence().first().removePrefix("package:")
        ZipFile(apk).use { zip ->
            val entry = checkNotNull(zip.getEntry(CVR)) { "the installed app has no $CVR" }
            zip.getInputStream(entry).bufferedReader().readLines().forEach { line ->
                val parts = line.split('|')
                if (parts.size == 3 && parts[0] == "string" && parts[1] == key) {
                    return String(Base64.decode(parts[2], Base64.DEFAULT), Charsets.UTF_8)
                }
            }
        }
        fail("no string resource $key")
    }

    companion object {
        const val APP_PACKAGE = "io.github.tbgardner.fitness"
        private const val DEFAULT_BROWSER = "com.android.chrome"
        private const val TIMEOUT = 10_000L
        private const val SHORT_TIMEOUT = 2_000L

        /** The browser's first start, its questions and the page. */
        private const val BROWSER_TIMEOUT = 30_000L

        /** Above the 15 s after which the app itself gives a save up (ARCH-005 Q-2). */
        private const val SAVE_TIMEOUT = 20_000L
        private const val NEXT_SCREEN_TIMEOUT = 15_000L
        private const val FOCUS_TIMEOUT = 3_000L
        private const val LAUNCH_ATTEMPTS = 3
        private const val STALE_RETRIES = 4
        private const val TYPE_ATTEMPTS = 3
        private const val STALE_WAIT = 300L
        private const val KILL_POLL = 200L

        /** How long the next hint is waited for after one was closed: its window opens a moment after the other one's has gone. */
        private const val NEXT_HINT = 500L
        private const val HINT_POLL = 100L

        private const val SCROLLS = 6
        private const val MAX_SCROLLS_TO_END = 30
        private const val SCROLL_PERCENT = 0.3f

        /** Where a failing step saves the screen; run-android-e2e.sh pulls it (FLC-016). */
        const val SCREENS_DIR = "/data/local/tmp/fitness-e2e-screens"
        private const val CVR = "assets/composeResources/io.github.tbgardner.fitness.app.resources/values/strings.commonMain.cvr"
    }
}

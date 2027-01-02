@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.android

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.test.assertTrue

private const val LOG_OUT = "Log out"
private const val PROFILE = "Profile"
private const val NAVIGATION_BAR = "Navigation bar"

/**
 * A matcher for the day cell of [isoDate] (DES-002 D-6): its label is "Calendar day <date>" followed by nothing or by a comma
 * and more (the dots and ", Today"), so the cell is found with or without ", Today".
 */
fun dayCellMatcher(isoDate: String): SemanticsMatcher {
    val prefix = WorkoutTexts.dayCell(isoDate)
    fun matches(label: String) = label == prefix || label.startsWith("$prefix,")
    return SemanticsMatcher("is the day cell of $isoDate") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any(::matches)
    }
}

/**
 * The texts of the screens that SPEC-001 gives, and the labels of the form fields and buttons that it does not give
 * (PLAN-001/TASK-16 Q-TASK-16-1: proposals until the screen tasks answer). Auth messages are the value of their string resource.
 */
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
 * The value of an auth message's string resource (DES-001 §3.1), read from the app's own assets: Compose resources keep
 * values/strings.xml as composeResources/<package>/values/strings.commonMain.cvr, lines `string|<key>|<base64 of the value>`.
 * The test module has neither the app's `Res` nor the Compose resources library on its classpath.
 */
object Messages {
    private const val CVR = "composeResources/io.github.tbgardner.fitness.app.resources/values/strings.commonMain.cvr"

    private val values: Map<String, String> by lazy {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        assets.open(CVR).bufferedReader().readLines().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size == 3 && parts[0] == "string") {
                parts[1] to String(Base64.decode(parts[2], Base64.DEFAULT), Charsets.UTF_8)
            } else {
                null
            }
        }.toMap()
    }

    val verifiedLogIn: String get() = value("auth_info_verified_log_in")
    val invalidCredentials: String get() = value("auth_error_invalid_credentials")
    val sendNewCode: String get() = value("auth_action_send_new_code")

    private fun value(key: String): String = checkNotNull(values[key]) { "no string resource $key" }
}

/**
 * Waits until a node matching [matcher] is shown, then scrolls to it when it has a scrollable ancestor (performScrollTo throws
 * without one) and returns it. A click is a touch at the node's place, which a node below the window never gets (FLC-028).
 */
fun ComposeTestRule.revealed(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000): SemanticsNodeInteraction {
    waitUntil("a node matching $matcher is shown", timeoutMillis) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    val inScroll = matcher and hasAnyAncestor(hasScrollAction())
    if (onAllNodes(inScroll).fetchSemanticsNodes().isNotEmpty()) {
        onAllNodes(inScroll)[0].performScrollTo()
        waitForIdle()
    }
    return onNode(matcher)
}

/** Scrolls to the node matching [matcher] when it needs it, clicks it, and waits for the screen to settle. */
fun ComposeTestRule.scrollToAndClick(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000) {
    revealed(matcher, timeoutMillis).performClick()
    waitForIdle()
}

/**
 * [scrollToAndClick] for the last of several nodes matching [matcher], such as an option of an open list whose name is also a
 * filter or a value elsewhere on the screen. On a small screen the option can be below the visible list: a touch there lands on
 * whatever is shown at that place (FLC-028).
 */
fun ComposeTestRule.scrollToAndClickLast(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000) {
    waitUntil("a node matching $matcher is shown", timeoutMillis) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    if (onAllNodes(matcher and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) {
        onAllNodes(matcher).onLast().performScrollTo()
        waitForIdle()
    }
    onAllNodes(matcher).onLast().performClick()
    waitForIdle()
}

/**
 * The texts of the workout screen that PLAN-010 adds or moves (ARCH-010 §3.2). The helpers of [AndroidApp] use them to open a
 * menu or a closed exercise first, to go back, and to close a hint: each is a no-op where the screen has no such thing, so the
 * same helper works on the screen of today and on the new one.
 */
object WorkoutScreenText {
    const val MORE = "More"
    const val BACK = "Back"
    const val CANCEL = "Cancel"
    const val DISCARD_WORKOUT = "Discard workout"
    const val DISCARD_CHANGES = "Discard changes"
    const val DELETE_WORKOUT = "Delete workout"
    const val REMOVE_EXERCISE = "Remove exercise"
    const val COLLAPSED = "Collapsed"

    fun moreFor(exercise: String) = "More for $exercise"

    fun remove(exercise: String) = "Remove $exercise"

    /** The five hints, with the words of §3.2: each bubble is a button that says exactly its text. */
    val HINTS = listOf(
        "Drop set. Links this set to the one above, when you go on with less weight and no rest.",
        "Next field. From reps to weight, then on to the next set or exercise.",
        "Add set. Adds one more set to this exercise.",
        "Swipe to remove. Pull a set to the left and it\u2019s gone.",
        "Set done. Closes the keyboard and, with the rest timer on, starts your rest.",
    )
}

/** A node that is named [name] by its text or by its accessibility label (an icon has only the label). */
private fun named(name: String): SemanticsMatcher = hasText(name) or hasContentDescription(name)

/** The bubble of the hint that says [text]: a button. */
private fun hintBubble(text: String): SemanticsMatcher = hasText(text) and hasClickAction()

/** "<exercise> set <n> reps" and "<exercise> set <n> weight (kg)": the exercise a set's field belongs to. */
private val SET_FIELD_LABEL = Regex("^(.+) set \\d+ (reps|weight \\(kg\\))$")

/** The app on the Android emulator, driven through its Compose semantics by what a user sees. */
class AndroidApp(private val rule: ComposeTestRule) : AutoCloseable {
    private var scenario: ActivityScenario<Activity>? = null

    init {
        MainThreadCheck.reset()
        startAsAFreshInstall()
    }

    /**
     * Each test starts as on a fresh install (FLC-006, PLAN-001/TASK-29 Q-TASK-29-6). Since TASK-29 the app keeps its session in
     * a private file, and these tests share the app's process and data, so a test that ends signed in would open the next one on
     * the signed-in screen. `pm clear` would end this process too, so the app's data is emptied here instead: its files, its
     * no-backup files (the encrypted tokens), cache, preferences (through the API, which also drops the copy in memory) and
     * databases. The Keystore key may stay: without its file it holds nothing. code_cache is left alone (the test runner uses it).
     * [closeAndOpen] keeps the data, as a user's restart does.
     */
    private fun startAsAFreshInstall() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        listOf(context.filesDir, context.noBackupFilesDir, context.cacheDir).forEach { dir ->
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach {
            context.getSharedPreferences(it.name.removeSuffix(".xml"), Context.MODE_PRIVATE).edit().clear().commit()
        }
        context.databaseList().forEach { context.deleteDatabase(it) }
        assertTrue(context.noBackupFilesDir.listFiles().isNullOrEmpty(), "the app's stored session was removed")
    }

    fun open() {
        // The app's launcher activity, found by the package under test: the test module does not see the app's classes.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val launch = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)) { "the app has no launcher" }
        scenario = ActivityScenario.launch<Activity>(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        rule.waitForIdle()
    }

    /** "The user closes the app and opens it again". */
    fun closeAndOpen() {
        scenario?.close()
        open()
    }

    /** Before a field is used: a hint is closed, and the exercise of a set's field is opened when it is closed. */
    private fun prepareField(label: String) {
        closeHint()
        val exercise = SET_FIELD_LABEL.matchEntire(label)?.groupValues?.get(1) ?: return
        val field = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        if (!isShown(field)) openExercise(exercise)
    }

    /** The text field with this label, once it is shown. */
    private fun field(label: String): SemanticsNodeInteraction = rule.revealed(hasSetTextAction() and hasText(label))

    fun type(label: String, value: String) {
        prepareField(label)
        val field = field(label)
        field.performTextClearance()
        field.performTextInput(value)
    }

    /** Presses the button with this text, once it is shown: a screen that loads over the network comes later (FLC-016). */
    fun press(text: String) {
        closeHint()
        // By text, or by the name of an icon (PLAN-010: the top bar's icons have only a name).
        rule.scrollToAndClick(named(text) and hasClickAction())
    }

    private fun isShown(matcher: SemanticsMatcher): Boolean {
        rule.waitForIdle()
        return rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    /** The words of the hint on the screen, or null when there is none. */
    private fun shownHint(): String? = WorkoutScreenText.HINTS.firstOrNull { isShown(hintBubble(it)) }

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
            check(closed.add(shown)) { "the hint was closed and is shown again: $shown" }
            rule.onAllNodes(hintBubble(shown))[0].performClick()
            rule.waitUntil("the hint is closed: $shown", 5_000) { rule.onAllNodes(hintBubble(shown)).fetchSemanticsNodes().isEmpty() }
            hint = shownHint()
        }
        return closed.isNotEmpty()
    }

    /**
     * Presses [entry] of a menu: the menu is opened first with the icon named [menu] when [entry] is not shown, as on the new
     * screen; on the screen of today the entry is a button and is pressed at once.
     */
    fun pressInMenu(entry: String, menu: String = WorkoutScreenText.MORE) {
        closeHint()
        if (!isShown(named(entry) and hasClickAction())) press(menu)
        press(entry)
    }

    fun discardWorkout() = pressInMenu(WorkoutScreenText.DISCARD_WORKOUT)

    fun discardChanges() = pressInMenu(WorkoutScreenText.DISCARD_CHANGES)

    fun deleteWorkout() = pressInMenu(WorkoutScreenText.DELETE_WORKOUT)

    /** The card of a closed exercise: a button named by the exercise, with the state "Collapsed" (§3.2). */
    private fun closedExercise(exercise: String): SemanticsMatcher = hasClickAction() and
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, WorkoutScreenText.COLLAPSED) and
        (hasText(exercise, substring = true) or hasContentDescription(exercise, substring = true))

    /** Opens the exercise [exercise] when it is closed (a tap on its card); does nothing when it is open or the screen has no cards. */
    fun openExercise(exercise: String) {
        closeHint()
        if (isShown(closedExercise(exercise))) rule.scrollToAndClick(closedExercise(exercise))
    }

    /** Removes the exercise: its button on the screen of today, else the entry "Remove exercise" in its menu, after it is opened. */
    fun removeExercise(exercise: String) {
        closeHint()
        if (isShown(named(WorkoutScreenText.remove(exercise)) and hasClickAction())) {
            press(WorkoutScreenText.remove(exercise))
        } else {
            openExercise(exercise)
            pressInMenu(WorkoutScreenText.REMOVE_EXERCISE, WorkoutScreenText.moreFor(exercise))
        }
    }

    /** Goes back with the icon "Back" where the screen has it (not the muscle group of that name, which has text); else with "Cancel". */
    fun goBack() {
        closeHint()
        val icon = hasClickAction() and hasContentDescription(WorkoutScreenText.BACK) and !hasText(WorkoutScreenText.BACK)
        if (isShown(icon)) rule.scrollToAndClick(icon) else press(WorkoutScreenText.CANCEL)
    }

    /**
     * Starts a new workout with the calendar's own "Log workout" button. An empty month and a selected day without a workout each
     * have a button with that text too, inside the groups "Empty month" and "Day panel" (DES-002 §3.2): those are not pressed (FLC-040).
     */
    fun startNewWorkout() {
        rule.scrollToAndClick(
            hasText(LOG_WORKOUT) and hasClickAction() and isEnabled() and
                !hasAnyAncestor(hasContentDescription(EMPTY_MONTH)) and
                !hasAnyAncestor(hasContentDescription(DAY_PANEL)),
        )
    }

    /**
     * Presses "Save workout" and waits until the save has finished. The calendar home is shown at once, while the workout is still
     * being saved; "Log workout" can be pressed only after the API stored it (CP-005/US-3, ARCH-005 D-6). Fails after
     * [SAVE_TIMEOUT], with the screen saved by [close]: after a failed save the button says "Continue workout".
     */
    fun saveWorkout() {
        // The keyboard covers the screen's lower part: close it first, so the last screen shows an error if the save fails (FLC-023).
        closeKeyboard()
        press(SAVE_WORKOUT)
        try {
            rule.waitUntil("\"Log workout\" can be pressed after Save workout", SAVE_TIMEOUT) {
                rule.onAllNodes(hasText(LOG_WORKOUT) and hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() &&
                    rule.onAllNodes(named(SAVE_WORKOUT)).fetchSemanticsNodes().isEmpty()
            }
        } catch (e: Throwable) {
            signUpEvidence("save-not-finished")
            throw e
        }
    }

    /** Closes the keyboard and presses "Save workout", without waiting for the save to end (TC-3.2.1 waits for the mark itself). */
    fun pressSaveWithoutWaiting() {
        closeKeyboard()
        press(SAVE_WORKOUT)
    }

    /**
     * Closes the keyboard without the back key: a keyboard that is still opening does not take the key, which then ends the app
     * (TC-3.1.1 in deploy run 52071351739). Hiding does nothing when the keyboard is not shown.
     */
    private fun closeKeyboard() {
        rule.waitForIdle()
        scenario?.onActivity { activity ->
            val keyboard = activity.getSystemService(InputMethodManager::class.java)
            keyboard.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        val deadline = System.currentTimeMillis() + KEYBOARD_TIMEOUT
        while (shell("dumpsys input_method").contains("mInputShown=true") && System.currentTimeMillis() < deadline) {
            Thread.sleep(KEYBOARD_POLL)
        }
        rule.waitForIdle()
    }

    private fun shell(command: String): String {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    fun signUp(email: String, password: String) {
        press(ScreenText.SIGN_UP_BUTTON) // from the login screen to the sign-up form
        // The login screen has "Email" and "Password" fields too: wait for what only the sign-up form has before typing.
        val privacyNotice = hasText(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true, ignoreCase = true) and hasClickAction()
        waitFor(privacyNotice)
        signUpEvidence("sign-up-form")
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        // The keyboard and the Apple and Google buttons above the form leave the box below the visible part: close the one, scroll past
        // the others.
        closeKeyboard()
        rule.scrollToAndClick(privacyNotice)
        signUpEvidence("sign-up-filled")
        press(ScreenText.SIGN_UP_BUTTON)
        try {
            waitFor(hasSetTextAction() and hasText(ScreenText.CODE_FIELD))
        } finally {
            signUpEvidence("sign-up-after-submit")
        }
    }

    fun chooseVerifyYourEmail() {
        waitFor(hasText(ScreenText.VERIFY_YOUR_EMAIL))
        rule.onNode(hasText(ScreenText.VERIFY_YOUR_EMAIL)).performClick()
        rule.waitForIdle()
    }

    fun enterEmailAndCode(email: String, code: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.CODE_FIELD, code)
        press(ScreenText.VERIFY_BUTTON)
    }

    fun enterCode(code: String) {
        type(ScreenText.CODE_FIELD, code)
        press(ScreenText.VERIFY_BUTTON)
    }

    fun logIn(email: String, password: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        press(ScreenText.LOG_IN)
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil("a node matching $matcher is shown", 10_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The text and the accessibility label of the message are shown. */
    fun assertMessage(value: String) {
        waitFor(hasText(value))
        waitFor(hasContentDescription(value))
    }

    /** Waits for the search result row of [name] and chooses it (not the search field, which holds the same text). */
    fun chooseResult(name: String) {
        // Scrolls first, as press() does: on a small screen with the keyboard and the navigation bar shown, the first result can be
        // below the visible list, and a touch there lands on the bar or the keyboard (FLC-028).
        rule.scrollToAndClick(hasText(name) and hasClickAction() and !hasSetTextAction())
    }

    /** Waits until the element labelled [container] holds an element labelled [child] (looks in the unmerged tree). */
    fun seeInside(container: String, child: String) {
        val inner = hasText(child) or hasContentDescription(child)
        val matcher = hasContentDescription(container) and hasAnyDescendant(inner)
        rule.waitUntil("\"$child\" is shown inside \"$container\"", 10_000) {
            rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Waits until no node has this text or accessibility label. */
    fun seeNone(text: String) {
        rule.waitUntil("no node is named \"$text\"", 10_000) { rule.onAllNodes(named(text)).fetchSemanticsNodes().isEmpty() }
    }

    /** A text or an accessibility label, shown (waits for it). */
    fun see(text: String) = waitFor(hasText(text) or hasContentDescription(text))

    /** Types into the field with this label (its text or its accessibility label). */
    fun typeInto(label: String, value: String) {
        prepareField(label)
        val matcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        val field = rule.revealed(matcher)
        field.performTextClearance()
        field.performTextInput(value)
    }

    /** The login screen: its "Log in" button is shown. */
    fun assertLoginScreenShown() = waitFor(hasText(ScreenText.LOG_IN) and hasClickAction())

    /** The selected day's workout: the group "Workout <HH:mm>" (ARCH-005 §3.2), whatever the time. */
    private val workoutGroup =
        SemanticsMatcher("is the group \"Workout <HH:mm>\"") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.matches(Regex("Workout \\d{2}:\\d{2}")) }
        }

    private val signedInMatcher = hasText(PROFILE) and hasClickAction()

    /** Logged in (DES-002 D-5): the navigation bar's "Profile" entry is shown; waits for it to appear. */
    fun assertLoggedIn() {
        try {
            waitFor(signedInMatcher)
        } finally {
            signUpEvidence("logged-in-check") // shows the screen when no sign of a signed-in user comes
        }
    }

    /** Not logged in: no navigation entry is shown. */
    fun assertNotLoggedIn() {
        assertTrue(rule.onAllNodes(signedInMatcher).fetchSemanticsNodes().isEmpty(), "no signed-in screen is shown")
    }

    /** Signs out: "Log out" is on Profile (D-5, Q-1), so "Profile" is chosen first. */
    fun signOut() {
        waitFor(signedInMatcher)
        press(PROFILE)
        press(LOG_OUT)
    }

    /** The calendar is shown: the month header's two buttons, labelled "Previous month" and "Next month" (ARCH-005 §3.2). */
    fun seeCalendarMonth() {
        // Drawn as text today, a label that is not drawn once the header changes (ARCH-005 §3.2): match either.
        listOf(PREVIOUS_MONTH, NEXT_MONTH).forEach { waitFor((hasText(it) or hasContentDescription(it)) and hasClickAction()) }
    }

    /** Taps the day cell of [isoDate] and waits for the group "Workout <HH:mm>" of that day. */
    fun selectDay(isoDate: String) {
        pressDay(isoDate)
        waitFor(workoutGroup)
    }

    /** Opens the selected day's workout: the group "Workout <HH:mm>" is what can be pressed, not the texts inside it. */
    fun openWorkoutOfSelectedDay() = rule.scrollToAndClick(workoutGroup)

    /** The text of a set (for example "5 × 105", "8 reps") is shown inside the selected day's workout (waits for it). */
    fun seeSetOfSelectedDay(text: String) {
        val matcher = workoutGroup and hasAnyDescendant(hasText(text))
        rule.waitUntil("\"$text\" is shown inside the selected day's workout", 10_000) {
            rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Selects [isoDate] and waits for each set text in [sets] in its workout. */
    fun seeSetsOfDay(isoDate: String, vararg sets: String) {
        selectDay(isoDate)
        sets.forEach(::seeSetOfSelectedDay)
    }

    /** The group "Drop set" is shown around a set and its drops, on the selected day. */
    fun seeDropSetOfSelectedDay() {
        val matcher = workoutGroup and hasAnyDescendant(hasContentDescription(DROP_SET))
        rule.waitUntil("the group \"$DROP_SET\" is shown inside the selected day's workout", 10_000) {
            rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dropButtonMatcher(exercise: String, n: Int) = hasContentDescription("$exercise set $n is a drop of set ${n - 1}")

    /** Presses the drop button of set [n] of [exercise] on the log-workout screen (from set 2 on). */
    fun pressDrop(exercise: String, n: Int) {
        rule.scrollToAndClick(dropButtonMatcher(exercise, n) and hasClickAction())
    }

    /** The drop button of set [n] of [exercise] is on (waits for it). */
    fun seeDropOn(exercise: String, n: Int) {
        val on = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On)
        waitFor(dropButtonMatcher(exercise, n) and on)
    }

    /** The day cell of [isoDate] is shown, with or without dots and ", Today" (waits for it). */
    fun seeDay(isoDate: String) = waitFor(dayCellMatcher(isoDate))

    /** Waits until the day cell of [isoDate] holds an element labelled [child] (looks in the unmerged tree). */
    fun seeInsideDay(isoDate: String, child: String) {
        val matcher = dayCellMatcher(isoDate) and hasAnyDescendant(hasText(child) or hasContentDescription(child))
        rule.waitUntil("\"$child\" is shown inside the day cell of $isoDate", 10_000) {
            rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Taps the day cell of [isoDate], whichever of its label forms it has. */
    fun pressDay(isoDate: String) {
        rule.scrollToAndClick(dayCellMatcher(isoDate) and hasClickAction())
    }

    /** A screenshot per case, in the app's external files folder evidence/<case-id>/ (pulled by the job with the results). */
    fun screenshot(caseId: String, name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "evidence/$caseId").also { it.mkdirs() }
        File(folder, "$name.png").outputStream().use { out ->
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        // PLAN-002/TASK-29: the same screen, as the whole device screen, through the shell so that the file outlives the app, which the
        // run uninstalls; run-android-e2e.sh pulls it. The store screenshots are these files (collect-store-screenshots.sh).
        // Saving it is never the case's failure.
        runCatching {
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            val shotFolder = "$SCREENS_DIR/evidence/$caseId"
            listOf("mkdir -p $shotFolder", "screencap -p $shotFolder/$name.png").forEach { command ->
                ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command)).use { it.readBytes() }
            }
        }
    }

    private companion object {
        /** The evidence folder of the sign-up screenshots, which every test's Given shares. */
        const val SIGN_UP_EVIDENCE = "sign-up"

        /** Where [close] saves the screen each case ended on; run-android-e2e.sh pulls it (FLC-016). */
        const val SCREENS_DIR = "/data/local/tmp/fitness-e2e-screens"
        const val KEYBOARD_TIMEOUT = 5_000L

        /** Above the 15 s after which the app itself gives a save up (ARCH-005 Q-2). */
        const val SAVE_TIMEOUT = 20_000L
        const val KEYBOARD_POLL = 200L
        private val TYPED_VALUE = Regex("(EditableText|InputText) = '(.*)'")

        /** Screenshot file names stay short: the test names are long sentences. */
        const val MAX_NAME = 80
        const val SAVE_WORKOUT = "Save workout"
        const val LOG_WORKOUT = "Log workout"
        const val EMPTY_MONTH = "Empty month"
        const val DAY_PANEL = "Day panel"
        const val PREVIOUS_MONTH = "Previous month"
        const val NEXT_MONTH = "Next month"
        const val DROP_SET = "Drop set"
    }

    /**
     * A sign-up or logged-in screenshot in the shared folder, named by the time it was taken so that no later test overwrites it.
     * A failure to take it is never the test's failure: it must not hide the one being reported.
     */
    private fun signUpEvidence(name: String) {
        try {
            screenshot(SIGN_UP_EVIDENCE, "${System.currentTimeMillis()}-$name")
        } catch (e: Exception) {
            println("no screenshot $name: ${e.message}")
        }
    }

    /** The test case that made this app: the first `tc_` (or smoke) method on the stack (the tests create the app in the case itself). */
    private val caseName: String =
        Throwable().stackTrace
            .firstOrNull { it.methodName.startsWith("tc_") || it.methodName.startsWith("smoke") }
            ?.methodName?.take(MAX_NAME) ?: "unknown"

    /** The root's semantics tree as text (unmerged) next to the last screen: what the screen holds below the window too. */
    private fun saveTree() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val tree = redactTyped(rule.onRoot(useUnmergedTree = true).printToString(Int.MAX_VALUE))
        // mkdir first, then `tee` directly: executeShellCommand runs no shell, so `sh -c '… && tee …'` left no file (FLC-031).
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand("mkdir -p $SCREENS_DIR")).use { it.readBytes() }
        val (output, input) = uiAutomation.executeShellCommandRw("tee $SCREENS_DIR/$caseName-last-tree.txt")
        ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write(tree.toByteArray()) }
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    /** The tree with the values of EditableText and InputText replaced, so that no typed value reaches the results (D-12). */
    private fun redactTyped(tree: String): String = tree.replace(TYPED_VALUE) { match ->
        "${match.groupValues[1]} = '<typed, ${match.groupValues[2].length} characters>'"
    }

    /**
     * Saves the screen the case ended on to [SCREENS_DIR] (through the shell's screencap, so the file outlives the app, which
     * the run uninstalls), then closes the app. run-android-e2e.sh pulls the folder into the uploaded results, so a failed case
     * shows where it stopped (FLC-016). Saving it is never the case's failure.
     */
    override fun close() {
        runCatching { saveTree() }
        runCatching {
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            listOf("mkdir -p $SCREENS_DIR", "screencap -p $SCREENS_DIR/$caseName-last-screen.png").forEach { command ->
                ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command)).use { it.readBytes() }
            }
        }
        scenario?.close()
        // The thread check (FLC-023): Compose applied a change off the main thread, in this case.
        MainThreadCheck.failure()?.let { throw AssertionError("$caseName: Compose applied a change off the main thread", it) }
    }
}

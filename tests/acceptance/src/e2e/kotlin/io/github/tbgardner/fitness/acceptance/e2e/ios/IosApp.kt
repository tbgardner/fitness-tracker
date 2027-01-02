@file:OptIn(ExperimentalTestApi::class, ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.App
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSDate
import kotlin.test.assertTrue

private const val LOG_OUT = "Log out"
private const val PROFILE = "Profile"
private const val NAVIGATION_BAR = "Navigation bar"

/** FLC-051: how long the first log-in of a case may take. TC-3.1.1 logged in after 10 s on the CI simulator (run 50515069237). */
private const val LOG_IN_LIMIT_MS = 30_000L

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
 * The texts of the workout screen that PLAN-010 adds or moves (ARCH-010 §3.2). The helpers of [IosApp] use them to open a menu or a
 * closed exercise first, to go back, and to close a hint: each does nothing where the screen has no such thing, so the same helper
 * works on the screen of today and on the new one.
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

/** The full app on the iOS simulator (real Cognito client and API client, built with the dev stack's values), driven by what a user sees. */
class IosApp(private val test: ComposeUiTest) {
    private var generation by mutableStateOf(-1)

    /** Starts the app; a second call is "the user closes the app and opens it again": a new app, with its in-memory state lost. */
    fun open() {
        if (generation < 0) {
            // FLC-051: each case starts logged out. Since FLC-050 the Keychain works, so the tokens a case stores outlive it and
            // the next case's app restored them (run 50515069237). Only on the first open: a second one is a restart (TC-1.6.2).
            runBlocking { SecureTokenStorage().clear() }
            test.setContent { key(generation) { App() } }
        }
        generation += 1
        test.waitForIdle()
    }

    private fun field(label: String) = test.onNode(hasSetTextAction() and hasText(label))

    fun type(label: String, value: String) {
        prepareField(label)
        field(label).performTextClearance()
        field(label).performTextInput(value)
    }

    fun press(text: String) {
        closeHint()
        // By text, or by the name of an icon (PLAN-010: the top bar's icons have only a name).
        test.onNode(named(text) and hasClickAction()).performClick()
        test.waitForIdle()
    }

    private fun isShown(matcher: SemanticsMatcher): Boolean {
        test.waitForIdle()
        return test.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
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
            check(closed.add(shown)) { "the hint was closed and is shown again: $shown" }
            test.onAllNodes(hintBubble(shown))[0].performClick()
            test.waitUntil("the hint is closed: $shown", 5_000) { test.onAllNodes(hintBubble(shown)).fetchSemanticsNodes().isEmpty() }
            hint = shownHint()
        }
        return closed.isNotEmpty()
    }

    /** The words of the hint on the screen, or null when there is none. */
    private fun shownHint(): String? = WorkoutScreenText.HINTS.firstOrNull { isShown(hintBubble(it)) }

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

    /** Opens the exercise when it is closed (a tap on its card); does nothing when it is open or the screen has no cards. */
    fun openExercise(exercise: String) {
        closeHint()
        if (!isShown(closedExercise(exercise))) return
        test.onAllNodes(closedExercise(exercise))[0].performClick()
        test.waitForIdle()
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
        if (isShown(icon)) {
            test.onAllNodes(icon)[0].performClick()
            test.waitForIdle()
        } else {
            press(WorkoutScreenText.CANCEL)
        }
    }

    /** Before a field is used: a hint is closed, and the exercise of a set's field is opened when it is closed. */
    private fun prepareField(label: String) {
        closeHint()
        val exercise = SET_FIELD_LABEL.matchEntire(label)?.groupValues?.get(1) ?: return
        if (!isShown(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))) openExercise(exercise)
    }

    private fun waitFor(matcher: SemanticsMatcher, timeoutMs: Long = 10_000) {
        test.waitUntil("a node matching $matcher is shown", timeoutMs) { test.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /**
     * Starts a new workout with the calendar's own "Log workout" button. An empty month and a selected day without a workout each
     * have a button with that text too, inside the groups "Empty month" and "Day panel" (DES-002 §3.2): those are not pressed (FLC-040).
     */
    fun startNewWorkout() {
        test.onNode(
            hasText(LOG_WORKOUT) and hasClickAction() and isEnabled() and
                !hasAnyAncestor(hasContentDescription(EMPTY_MONTH)) and
                !hasAnyAncestor(hasContentDescription(DAY_PANEL)),
        ).performClick()
        test.waitForIdle()
    }

    /**
     * Presses "Save workout" and waits until the save has finished. The calendar home is shown at once, while the workout is still
     * being saved; "Log workout" can be pressed only after the API stored it (CP-005/US-3, ARCH-005 D-6). The limit is above the
     * 15 s after which the app itself gives a save up (ARCH-005 Q-2).
     */
    fun saveWorkout() {
        press(SAVE_WORKOUT)
        test.waitUntil("\"Log workout\" can be pressed after Save workout", 20_000) {
            test.onAllNodes(hasText(LOG_WORKOUT) and hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() &&
                test.onAllNodes(named(SAVE_WORKOUT)).fetchSemanticsNodes().isEmpty()
        }
    }

    /** Opens the selected day's workout: the group "Workout <HH:mm>" is what can be pressed, not the texts inside it. */
    fun openWorkoutOfSelectedDay() {
        val group = SemanticsMatcher("is the group \"Workout <HH:mm>\"") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.matches(Regex("Workout \\d{2}:\\d{2}")) }
        }
        waitFor(group)
        test.onNode(group).performClick()
        test.waitForIdle()
    }

    fun signUp(email: String, password: String) {
        press(ScreenText.SIGN_UP_BUTTON) // from the login screen to the sign-up form
        // The login screen has "Email" and "Password" fields too: wait for what only the sign-up form has, or the typing goes to
        // the login screen and the form is submitted empty.
        val privacyNotice = hasText(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true, ignoreCase = true) and hasClickAction()
        waitFor(privacyNotice)
        signUpEvidence("sign-up-form")
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        test.onNode(privacyNotice).performClick()
        signUpEvidence("sign-up-filled")
        press(ScreenText.SIGN_UP_BUTTON)
        try {
            waitFor(hasSetTextAction() and hasText(ScreenText.CODE_FIELD))
        } finally {
            signUpEvidence("sign-up-after-submit")
        }
    }

    private companion object {
        /** The evidence folder of the sign-up screenshots, which every test's Given shares. */
        const val SIGN_UP_EVIDENCE = "sign-up"
        const val SAVE_WORKOUT = "Save workout"
        const val LOG_WORKOUT = "Log workout"
        const val EMPTY_MONTH = "Empty month"
        const val DAY_PANEL = "Day panel"
    }

    /**
     * A sign-up or logged-in screenshot in the shared folder, named by the time it was taken so that no later test overwrites it.
     * A failure to take it is never the test's failure: it must not hide the one being reported.
     */
    private fun signUpEvidence(name: String) {
        try {
            screenshot(SIGN_UP_EVIDENCE, "${(NSDate().timeIntervalSinceReferenceDate * 1000).toLong()}-$name")
        } catch (e: Exception) {
            println("no screenshot $name: ${e.message}")
        }
    }

    fun chooseVerifyYourEmail() {
        test.onNode(hasText(ScreenText.VERIFY_YOUR_EMAIL)).performClick()
        test.waitForIdle()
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

    /** The text and the accessibility label of the message are shown. A log-in may have to answer first, so it gets that time (FLC-051). */
    fun assertMessage(value: String) {
        waitFor(hasText(value), LOG_IN_LIMIT_MS)
        waitFor(hasContentDescription(value))
    }

    /** Waits for the search result row of [name] and chooses it (not the search field, which holds the same text). */
    fun chooseResult(name: String) {
        val row = hasText(name) and hasClickAction() and !hasSetTextAction()
        waitFor(row)
        test.onNode(row).performClick()
        test.waitForIdle()
    }

    /** Waits until the element labelled [container] holds an element labelled [child] (looks in the unmerged tree). */
    fun seeInside(container: String, child: String) {
        val inner = hasText(child) or hasContentDescription(child)
        val matcher = hasContentDescription(container) and hasAnyDescendant(inner)
        test.waitUntil("\"$child\" is shown inside \"$container\"", 10_000) {
            test.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** A text or an accessibility label, shown (waits for it). */
    fun see(text: String) = waitFor(hasText(text) or hasContentDescription(text))

    /** Types into the field with this label (its text or its accessibility label); waits for it first. */
    fun typeInto(label: String, value: String) {
        prepareField(label)
        val matcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        waitFor(matcher)
        val field = test.onNode(matcher)
        field.performTextClearance()
        field.performTextInput(value)
    }

    /** The login screen: its "Log in" button is shown. */
    fun assertLoginScreenShown() = waitFor(hasText(ScreenText.LOG_IN) and hasClickAction())

    private val signedInMatcher = hasText(PROFILE) and hasClickAction()

    /** The day cell of [isoDate] is shown, with or without dots and ", Today" (waits for it). */
    fun seeDay(isoDate: String) = waitFor(dayCellMatcher(isoDate))

    /** Waits until the day cell of [isoDate] holds an element labelled [child] (looks in the unmerged tree). */
    fun seeInsideDay(isoDate: String, child: String) {
        val matcher = dayCellMatcher(isoDate) and hasAnyDescendant(hasText(child) or hasContentDescription(child))
        test.waitUntil("\"$child\" is shown inside the day cell of $isoDate", 10_000) {
            test.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Taps the day cell of [isoDate], whichever of its label forms it has. */
    fun pressDay(isoDate: String) {
        val control = dayCellMatcher(isoDate) and hasClickAction()
        waitFor(control)
        test.onNode(control).performClick()
        test.waitForIdle()
    }

    /** Signs out: "Log out" is on Profile (D-5, Q-1), so "Profile" is chosen first. */
    fun signOut() {
        waitFor(signedInMatcher)
        press(PROFILE)
        waitFor(hasText(LOG_OUT) and hasClickAction())
        press(LOG_OUT)
    }

    /** Logged in (DES-002 D-5): the navigation bar's "Profile" entry is shown; waits for it to appear. */
    fun assertLoggedIn() {
        val start = NSDate().timeIntervalSinceReferenceDate
        try {
            waitFor(signedInMatcher, LOG_IN_LIMIT_MS)
        } catch (e: Throwable) {
            lateLoginEvidence(start)
            throw e // the 30 s limit (FLC-051) stays the case's limit
        } finally {
            signUpEvidence("logged-in-check") // shows the screen when no sign of a signed-in user comes
        }
    }

    /**
     * FLC-030: after the log-in wait failed (30 s since FLC-051), keeps waiting up to 70 s in all, saving the redacted semantics trees and a screenshot at
     * +30 s and at the end, and records "logged in after N s" or "not logged in after 70 s" in the case's evidence folder.
     * Never the case's failure.
     */
    private fun lateLoginEvidence(start: Double) {
        val caseId = currentCaseId
        fun elapsed() = NSDate().timeIntervalSinceReferenceDate - start
        fun snapshot(name: String) {
            try {
                saveSemanticsTrees(test, caseId, name)
                screenshot(caseId, name)
            } catch (e: Throwable) {
                println("$caseId: no $name evidence: ${e.message}")
            }
        }
        try {
            val loggedIn = { test.onAllNodes(signedInMatcher).fetchSemanticsNodes().isNotEmpty() }
            var saved30 = false
            var result: String? = null
            while (result == null) {
                val seconds = elapsed()
                if (loggedIn()) {
                    result = "logged in after ${seconds.toLong()} s"
                } else if (seconds >= 70) {
                    result = "not logged in after 70 s"
                } else {
                    if (!saved30 && seconds >= 40) {
                        saved30 = true
                        snapshot("late-login-plus-30s")
                    }
                    try {
                        test.waitUntil("late log-in", 1_000) { loggedIn() }
                    } catch (_: Throwable) {
                        // not yet: check the time and look again
                    }
                }
            }
            snapshot("late-login-end")
            saveText(result, caseId, "late-login.txt")
            println("$caseId: $result")
        } catch (e: Throwable) {
            println("$caseId: no late log-in evidence: ${e.message}")
        }
    }

    /** Not logged in: no navigation entry is shown. */
    fun assertNotLoggedIn() {
        assertTrue(test.onAllNodes(signedInMatcher).fetchSemanticsNodes().isEmpty(), "no signed-in screen is shown")
    }

    /** A screenshot per case in build/evidence/<case-id>/ of the simulator's working folder. */
    fun screenshot(caseId: String, name: String) {
        saveScreenshot(test.onRoot().captureToImage(), caseId, name)
    }
}

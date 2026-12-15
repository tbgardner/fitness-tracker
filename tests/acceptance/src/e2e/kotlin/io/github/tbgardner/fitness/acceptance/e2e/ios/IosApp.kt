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
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.App
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import kotlin.test.assertTrue

/**
 * The texts of the screens that SPEC-001 gives, and the labels of the form fields and buttons that it does not give
 * (PLAN-001/TASK-16 Q-TASK-16-1: proposals until the screen tasks answer). Auth messages are the value of their string resource.
 */
object ScreenText {
    const val LOG_IN = "Log in"
    const val LOG_OUT = "Log out"
    const val PROFILE = "Profile"
    const val NAVIGATION_BAR = "Navigation bar"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val EMAIL_FIELD = "Email"
    const val PASSWORD_FIELD = "Password"
    const val CODE_FIELD = "Code"
    const val VERIFY_BUTTON = "Verify"
    const val SIGN_UP_BUTTON = "Sign up"
    const val PRIVACY_NOTICE_CHECKBOX = "privacy notice"
}

/**
 * The day cell of [isoDate] (yyyy-MM-dd) by its accessibility label: "Calendar day <date>" with or without the dots and the last
 * part ", Today" of today's cell (DES-002 §3.2, D-6): the label is the prefix, followed by the end or a comma.
 */
fun hasDayCell(isoDate: String): SemanticsMatcher {
    val prefix = "Calendar day $isoDate"
    return SemanticsMatcher("has the day cell label of $isoDate") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == prefix || it.startsWith("$prefix,") }
    }
}

/** The full app on the iOS simulator (real Cognito client and API client, built with the dev stack's values), driven by what a user sees. */
class IosApp(private val test: ComposeUiTest) {
    private var generation by mutableStateOf(-1)

    /** Starts the app; a second call is "the user closes the app and opens it again": a new app, with its in-memory state lost. */
    fun open() {
        if (generation < 0) test.setContent { key(generation) { App() } }
        generation += 1
        test.waitForIdle()
    }

    private fun field(label: String) = test.onNode(hasSetTextAction() and hasText(label))

    fun type(label: String, value: String) {
        field(label).performTextClearance()
        field(label).performTextInput(value)
    }

    fun press(text: String) {
        test.onNode(hasText(text) and hasClickAction()).performClick()
        test.waitForIdle()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        test.waitUntil("a node matching $matcher is shown", 10_000) { test.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /**
     * Presses "Save workout" and waits until the save has finished: the app shows the calendar home only after the API stored the
     * workout (FLC-019), so "Log workout" is shown and "Save workout" is gone.
     */
    fun saveWorkout() {
        press(SAVE_WORKOUT)
        test.waitUntil("the calendar home is shown after Save workout", 10_000) {
            test.onAllNodes(hasText(LOG_WORKOUT) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() &&
                test.onAllNodes(hasText(SAVE_WORKOUT)).fetchSemanticsNodes().isEmpty()
        }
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

    /** The text and the accessibility label of the message are shown. */
    fun assertMessage(value: String) {
        waitFor(hasText(value))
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
    fun seeInside(container: String, child: String) = seeInside(hasContentDescription(container), child, container)

    /** As [seeInside] for a container found by [container] (a day cell: [hasDayCell]); [name] is only for the failure message. */
    fun seeInside(container: SemanticsMatcher, child: String, name: String = container.description) {
        val inner = hasText(child) or hasContentDescription(child)
        val matcher = container and hasAnyDescendant(inner)
        test.waitUntil("\"$child\" is shown inside \"$name\"", 10_000) {
            test.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** A text or an accessibility label, shown (waits for it). */
    fun see(text: String) = waitFor(hasText(text) or hasContentDescription(text))

    /** The day cell of [isoDate], with or without ", Today" (waits for it). */
    fun seeDayCell(isoDate: String) = waitFor(hasDayCell(isoDate))

    /** Types into the field with this label (its text or its accessibility label). */
    fun typeInto(label: String, value: String) {
        val field = test.onNode(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))
        field.performTextClearance()
        field.performTextInput(value)
    }

    /** The login screen: its "Log in" button is shown. */
    fun assertLoginScreenShown() = waitFor(hasText(ScreenText.LOG_IN) and hasClickAction())

    /** "Log out" (DES-001 §3.2) or, since DES-002 D-5, a navigation entry ("Profile"); TASK-23 removes the "Log out" branch. */
    private val signedIn get() = hasText(ScreenText.LOG_OUT) or (hasText(ScreenText.PROFILE) and hasClickAction())

    /** Logged in: the signed-in screen offers "Log out" or a navigation entry (D-5); waits for it to appear. */
    fun assertLoggedIn() {
        val start = NSDate().timeIntervalSinceReferenceDate
        try {
            waitFor(signedIn)
        } catch (e: Throwable) {
            lateLoginEvidence(start)
            throw e // the 10 s limit stays the case's limit
        } finally {
            signUpEvidence("logged-in-check") // shows the screen when "Log out" never comes
        }
    }

    /**
     * FLC-030: after the 10 s wait failed, keeps waiting up to 60 s more, saving the redacted semantics trees and a screenshot at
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
            val loggedIn = { test.onAllNodes(signedIn).fetchSemanticsNodes().isNotEmpty() }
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

    /** Not logged in: no screen offers "Log out" and no navigation entry is shown. */
    fun assertNotLoggedIn() {
        assertTrue(test.onAllNodes(signedIn).fetchSemanticsNodes().isEmpty(), "no signed-in screen is shown")
    }

    /** Logs out: where the navigation bar is shown (DES-002 D-5) "Profile" is chosen first; then "Log out". */
    fun signOut() {
        waitFor(signedIn)
        if (test.onAllNodes(hasContentDescription(ScreenText.NAVIGATION_BAR)).fetchSemanticsNodes().isNotEmpty()) press(ScreenText.PROFILE)
        press(ScreenText.LOG_OUT)
    }

    /** A screenshot per case in build/evidence/<case-id>/ of the simulator's working folder. */
    fun screenshot(caseId: String, name: String) {
        saveScreenshot(test.onRoot().captureToImage(), caseId, name)
    }
}

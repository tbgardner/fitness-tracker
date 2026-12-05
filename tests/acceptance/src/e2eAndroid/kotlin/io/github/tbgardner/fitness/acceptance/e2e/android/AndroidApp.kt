@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.android

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.test.assertTrue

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
    val sendNewCode: String get() = value("auth_action_send_new_code")

    private fun value(key: String): String = checkNotNull(values[key]) { "no string resource $key" }
}

/** The app on the Android emulator, driven through its Compose semantics by what a user sees. */
class AndroidApp(private val rule: ComposeTestRule) : AutoCloseable {
    private var scenario: ActivityScenario<Activity>? = null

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

    /** "The OS ends the app in the background and the user opens it again": the activity is stopped, destroyed, then created anew. */
    fun endInBackgroundAndOpen() {
        val current = checkNotNull(scenario)
        current.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        current.moveToState(androidx.lifecycle.Lifecycle.State.DESTROYED)
        open()
    }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

    fun type(label: String, value: String) {
        field(label).performTextClearance()
        field(label).performTextInput(value)
    }

    fun press(text: String) {
        rule.onNode(hasText(text) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    fun signUp(email: String, password: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        rule.onNode(hasText(ScreenText.PRIVACY_NOTICE_CHECKBOX, substring = true, ignoreCase = true) and hasClickAction()).performClick()
        press(ScreenText.SIGN_UP_BUTTON)
        waitFor(hasSetTextAction() and hasText(ScreenText.CODE_FIELD))
    }

    fun chooseVerifyYourEmail() {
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

    fun assertLoginScreenShown() = waitFor(hasText(ScreenText.VERIFY_YOUR_EMAIL))

    /** Logged in: the login screen is gone (Q-TASK-16-1). */
    fun assertLoggedIn() {
        rule.waitUntil("the login screen is gone", 10_000) {
            rule.onAllNodes(hasText(ScreenText.VERIFY_YOUR_EMAIL)).fetchSemanticsNodes().isEmpty()
        }
        assertTrue(rule.onAllNodes(hasText(ScreenText.VERIFY_YOUR_EMAIL)).fetchSemanticsNodes().isEmpty())
    }

    /** A screenshot per case, in the app's external files folder evidence/<case-id>/ (pulled by the job with the results). */
    fun screenshot(caseId: String, name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "evidence/$caseId").also { it.mkdirs() }
        File(folder, "$name.png").outputStream().use { out ->
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    override fun close() {
        scenario?.close()
    }
}

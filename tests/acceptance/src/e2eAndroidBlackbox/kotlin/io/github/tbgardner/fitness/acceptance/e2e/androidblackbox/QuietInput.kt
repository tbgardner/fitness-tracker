package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.io.ByteArrayOutputStream
import kotlin.test.fail

private const val FOCUS_LIMIT = 5_000L
private const val FOCUS_LOOK = 100L

/** A `node` of UiAutomator's dump that is a password field, and the value of its `text` attribute. */
private val passwordNode = Regex("<node\\b(?=[^>]*\\bpassword=\"true\")[^>]*>")
private val textValue = Regex("(\\btext=\")[^\"]*")

/**
 * Clicks this field and sets [value] as its text without writing it to the log: UiObject2 logs every text it sets, and CI uploads
 * the log with the results, which anyone can download. The accessibility action is the one UiObject2 uses.
 */
internal fun UiObject2.setTextQuietly(value: String) {
    click()
    val deadline = System.currentTimeMillis() + FOCUS_LIMIT
    while (true) {
        dropKeptScreen()
        // Only once this field has the focus: until then the focused node can be the field typed before.
        val field = if (isFocused) focusedField() else null
        if (field != null) {
            val text = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
            if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) fail("the field did not take the text")
            return
        }
        if (System.currentTimeMillis() > deadline) {
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).saveScreen()
            fail("the field did not take the focus")
        }
        Thread.sleep(FOCUS_LOOK)
    }
}

/** The edit field with the focus. Looked up in the tree: a browser's page does not answer UiAutomation.findFocus. */
private fun focusedField(): AccessibilityNodeInfo? {
    fun search(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
        node == null -> null
        node.isFocused && node.isEditable -> node
        else -> (0 until node.childCount).firstNotNullOfOrNull { search(node.getChild(it)) }
    }
    return search(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow)
}

/** Runs [command] like UiDevice.executeShellCommand, which logs the command, and so a password that it types. */
internal fun runShellQuietly(command: String) {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
}

/**
 * Saves the screen and its accessibility tree to [BlackboxApp.SCREENS_DIR] on the device, which run-android-e2e.sh pulls into the
 * uploaded results (FLC-016). Saving them is never the failure. The tree leaves out what a password field holds.
 */
internal fun UiDevice.saveScreen() {
    val path = "${BlackboxApp.SCREENS_DIR}/blackbox-${System.currentTimeMillis()}"
    runCatching {
        executeShellCommand("mkdir -p ${BlackboxApp.SCREENS_DIR}")
        executeShellCommand("screencap -p $path.png")
        val tree = ByteArrayOutputStream().also { dumpWindowHierarchy(it) }.toString("UTF-8")
        val shown = passwordNode.replace(tree) { node -> textValue.replace(node.value) { it.groupValues[1] } }
        writeAsShell("$path.xml", shown.toByteArray())
    }
}

/** Writes [bytes] to [path] as the shell user (this test process may not write to /data/local/tmp), through `tee`. */
private fun writeAsShell(path: String, bytes: ByteArray) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val (output, input) = automation.executeShellCommandRw("tee $path")
    ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write(bytes) }
    ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
}

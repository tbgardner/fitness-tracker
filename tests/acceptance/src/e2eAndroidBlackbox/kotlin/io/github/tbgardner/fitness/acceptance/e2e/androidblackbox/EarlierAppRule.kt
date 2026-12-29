package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.rules.ExternalResource
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Puts the earlier Android app in the place of the current one for the tests of a class, and puts the current app back afterwards
 * (PLAN-007/TASK-20; TST-007 e2e: "an app built from the last commit before the move"; ARCH-007 D-6; CP-007/US-5.AC-3).
 *
 * The earlier app is the debug app of the commit in `.github/earlier-app-commit.txt`, built with the dev settings by
 * `.github/scripts/earlier-app.sh` (PLAN-007/TASK-19). The run puts its file at [EARLIER_APP_ON_DEVICE] before the Android part starts
 * (this is the one thing the workflow has to add: see the open question of this task). The rule copies the installed (current) app
 * to [CURRENT_APP_COPY], uninstalls it, installs the earlier one, and does the reverse after the last test of the class, so the
 * other tests of the module still run on the current app. A test of the class opens the app with `BlackboxApp()`, as the others do.
 */
class EarlierAppRule : ExternalResource() {
    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** The output of one command. No shell runs it (FLC-031), so `&&`, `2>&1` and quotes would be arguments of the command. */
    private fun shell(command: String): String = device.executeShellCommand(command).trim()

    private fun isOnDevice(path: String) = shell("ls $path") == path

    override fun before() {
        assertTrue(
            isOnDevice(EARLIER_APP_ON_DEVICE),
            "the earlier app is not on the device at $EARLIER_APP_ON_DEVICE: the Android run must put the APK of " +
                ".github/scripts/earlier-app.sh there before the tests start",
        )
        val installed = shell("pm path ${BlackboxApp.APP_PACKAGE}").lineSequence().firstOrNull { it.startsWith("package:") }
            ?.removePrefix("package:") ?: fail("the current app is not installed")
        shell("rm -f $CURRENT_APP_COPY")
        shell("cp $installed $CURRENT_APP_COPY")
        assertTrue(isOnDevice(CURRENT_APP_COPY), "the current app was copied to $CURRENT_APP_COPY")
        shell("pm uninstall ${BlackboxApp.APP_PACKAGE}")
        // -t allows a debug build, -d the older version number of the earlier build
        val result = shell("pm install -t -d $EARLIER_APP_ON_DEVICE")
        if (result != "Success") {
            restoreCurrentApp()
            fail("the earlier app was not installed: $result")
        }
    }

    override fun after() = restoreCurrentApp()

    private fun restoreCurrentApp() {
        shell("pm uninstall ${BlackboxApp.APP_PACKAGE}")
        val result = shell("pm install -t -d $CURRENT_APP_COPY")
        shell("rm -f $CURRENT_APP_COPY")
        assertTrue(result == "Success", "the current app was installed again: $result")
    }

    companion object {
        /** Where the run puts the earlier app's APK. */
        const val EARLIER_APP_ON_DEVICE = "/data/local/tmp/earlier-app-debug.apk"
        private const val CURRENT_APP_COPY = "/data/local/tmp/current-app-debug.apk"
    }
}

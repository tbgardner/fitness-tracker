package io.github.tbgardner.fitness.acceptance.e2e.android.blackbox

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** FLC-002 definition-of-done probe (throwaway branch only, never merged): the app's process ends while this test keeps running. */
class ProcessDeathProbeTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private fun shell(command: String): String = device.executeShellCommand(command).trim()

    private fun appPid(): String = shell("pidof $APP")

    private fun activityRecords(): Int = shell("dumpsys activity activities").lines().count { "ActivityRecord{" in it && "$APP/" in it }

    private fun openFromLauncher() {
        shell("monkey -p $APP -c android.intent.category.LAUNCHER 1")
        assertTrue(device.wait(Until.hasObject(By.pkg(APP)), TIMEOUT_MS), "the app is in front")
    }

    private fun awaitNoProcess(): Boolean {
        val end = System.currentTimeMillis() + TIMEOUT_MS
        while (System.currentTimeMillis() < end) {
            if (appPid().isEmpty()) return true
            Thread.sleep(200)
        }
        return false
    }

    @Test
    fun endsTheAppsProcessFromOutsideAndOpensItAgain() {
        val myPid = android.os.Process.myPid()
        openFromLauncher()
        val before = appPid()
        assertTrue(before.isNotEmpty(), "the app has a process")
        assertNotEquals(myPid.toString(), before, "the probe runs in its own process")

        device.pressHome()
        device.wait(Until.gone(By.pkg(APP)), TIMEOUT_MS)
        shell("am kill $APP")
        assertTrue(awaitNoProcess(), "am kill ended the app's process")
        val kept = activityRecords()

        openFromLauncher()
        val after = appPid()
        assertTrue(after.isNotEmpty(), "the app has a process again")
        assertNotEquals(before, after, "a new process")
        assertEquals(myPid, android.os.Process.myPid(), "the probe kept running")
        assertTrue(kept > 0, "the app's activity record was kept after am kill (records: $kept)")
    }

    @Test
    fun failsOnPurpose() {
        fail("FLC002-MARKER: this failure message must not reach the CI log")
    }

    private companion object {
        const val APP = "io.github.tbgardner.fitness"
        const val TIMEOUT_MS = 10_000L
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.app.KeyguardManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.rules.ExternalResource
import kotlin.test.assertTrue
import kotlin.test.fail

/** What a user can allow Fiare on the phone for the rest alert (ARCH-006 D-3). */
enum class PhonePermission {
    /** "Notifications": the runtime permission of Android 13 and later (`POST_NOTIFICATIONS`). */
    NOTIFICATIONS,

    /** "Alarms & reminders": `SCHEDULE_EXACT_ALARM`, an app operation of Android 12 and later. */
    EXACT_ALARMS,
}

/**
 * The phone around the app (PLAN-006/TASK-8, TST-006 level e2e): gives the two permissions through `adb`, locks and unlocks the
 * screen, opens another app, and turns airplane mode on and off, all with the shell, as a person would with the phone's own buttons.
 * Every step waits for its result before it returns. A test that changes the phone uses [PhoneState], which undoes it after the
 * test, also when it failed.
 */
class PhoneControl {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)

    private fun shell(command: String): String = device.executeShellCommand(command).trim()

    /**
     * Gives [permissions] to [packageName] through the shell, before the app starts. Answers which of them are now given. A
     * permission that the app does not declare (yet), or that this Android version does not have, is no error: it stays not given.
     * Android 14 and later only let the app's operation be set, so "Alarms & reminders" is set as an operation (`appops`), where
     * Android 12 and 13 have it given at installation.
     */
    fun givePermissions(packageName: String, permissions: Set<PhonePermission>): Set<PhonePermission> {
        val given = mutableSetOf<PhonePermission>()
        if (PhonePermission.NOTIFICATIONS in permissions && grantRuntimePermission(packageName, POST_NOTIFICATIONS)) {
            given += PhonePermission.NOTIFICATIONS
        }
        if (PhonePermission.EXACT_ALARMS in permissions && allowExactAlarms(packageName)) given += PhonePermission.EXACT_ALARMS
        return given
    }

    /** `pm grant`: true when the permission is given afterwards; false, without an error, when it is not declared or unknown. */
    fun grantRuntimePermission(packageName: String, permission: String): Boolean {
        shell("pm grant $packageName $permission") // "has not requested permission" and "Unknown permission" are answers, not errors
        return isGranted(packageName, permission)
    }

    /** Whether [permission] is a runtime permission that [packageName] has been given (`dumpsys package`). */
    fun isGranted(packageName: String, permission: String): Boolean = shell("dumpsys package $packageName").lineSequence().any { line ->
        line.trim().startsWith("$permission: granted=true")
    }

    /** Whether [packageName] asks for [permission] in its manifest (`requested permissions:` of `dumpsys package`). */
    fun requests(packageName: String, permission: String): Boolean {
        val lines = shell("dumpsys package $packageName").lines()
        val start = lines.indexOfFirst { it.trim() == "requested permissions:" }
        if (start < 0) return false
        val indent = lines[start].takeWhile { it == ' ' }.length
        return lines.drop(start + 1).takeWhile { line -> line.takeWhile { it == ' ' }.length > indent }
            .any { it.trim().substringBefore(':') == permission }
    }

    /** Sets the "Alarms & reminders" operation; false, without an error, when the app does not declare the permission. */
    private fun allowExactAlarms(packageName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!requests(packageName, SCHEDULE_EXACT_ALARM)) return false
        shell("appops set $packageName SCHEDULE_EXACT_ALARM allow")
        return shell("appops get $packageName SCHEDULE_EXACT_ALARM").contains("allow")
    }

    /** Whether the keyguard (the lock screen) is shown. The dumps' words differ by Android version; the manager's answer doesn't. */
    fun isLocked(): Boolean {
        if (instrumentation.context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return true
        return KEYGUARD_DELEGATE_SHOWING.containsMatchIn(shell("dumpsys window policy")) ||
            "isKeyguardShowing=true" in shell("dumpsys window")
    }

    /**
     * An emulator image can have its lock screen turned off, so that the power key leaves no lock screen behind. The first lock turns
     * it on (the phone still has no PIN: a swipe unlocks it), and [restore] turns it off again, so that the phone is as it was. A
     * version whose shell can't say whether it is off (FLC-165) gets it turned on in any case, and it stays on.
     */
    private fun ensureLockScreenIsOn() {
        val off = shell("locksettings get-disabled")
        if (off == "true") {
            lockScreenWasOff = true
            shell("locksettings set-disabled false")
            waitFor("the lock screen is turned on") { shell("locksettings get-disabled") != "true" }
        } else if (off != "false") {
            shell("locksettings set-disabled false")
        }
    }

    private fun isAwake(): Boolean = shell("dumpsys power").contains("mWakefulness=Awake")

    /** Locks the phone as the power button does (the screen goes off, the lock screen is up) and waits until it is. */
    fun lock() {
        ensureLockScreenIsOn()
        device.sleep()
        waitFor("the phone is locked") { !isAwake() && isLocked() }
    }

    /** Turns the screen on without unlocking: the lock screen is shown. */
    fun wake() {
        device.wakeUp()
        waitFor("the screen is on") { isAwake() }
    }

    /** Unlocks the phone (it has no PIN) and waits until the lock screen is gone. Safe to call when it is not locked. */
    fun unlock() {
        device.wakeUp()
        waitFor("the screen is on") { isAwake() }
        if (isLocked()) {
            shell("wm dismiss-keyguard")
            if (isLocked()) shell("input keyevent KEYCODE_MENU")
        }
        waitFor("the lock screen is gone") { !isLocked() }
        device.waitForIdle()
    }

    /**
     * Opens another app (the phone's Settings unless [packageName] is given) in front, as a user does, and waits until it is shown:
     * Fiare is in the background after this.
     */
    fun openOtherApp(packageName: String = SETTINGS_PACKAGE) {
        if (packageName == SETTINGS_PACKAGE) {
            shell("am start -a android.settings.SETTINGS")
        } else {
            shell("monkey --pct-syskeys 0 -p $packageName -c android.intent.category.LAUNCHER 1")
        }
        assertTrue(device.wait(androidx.test.uiautomator.Until.hasObject(By.pkg(packageName).depth(0)), TIMEOUT), "$packageName is shown")
        device.waitForIdle()
    }

    /** Leaves the app in front with the Home key and waits for the launcher. */
    fun goHome() {
        device.pressHome()
        device.waitForIdle()
    }

    /** Whether airplane mode is on. */
    fun isAirplaneModeOn(): Boolean = shell("settings get global airplane_mode_on") == "1"

    /**
     * Turns airplane mode on or off and waits for the result: the setting changed and, when it is off again, the phone has a default
     * network. The tests reach the helper through the phone's network, so a test makes its calls to the helper before it goes on.
     * Before Android 11 the shell can only change the setting: only the system may announce it, so the radios are switched here (FLC-165).
     */
    fun setAirplaneMode(on: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            shell("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
        } else {
            shell("settings put global airplane_mode_on ${if (on) 1 else 0}")
            val radios = if (on) "disable" else "enable"
            shell("svc wifi $radios")
            shell("svc data $radios")
        }
        waitFor("airplane mode is ${if (on) "on" else "off"}") { isAirplaneModeOn() == on }
        if (on) {
            waitFor("the phone has no network") { defaultNetwork() == null }
        } else {
            waitFor("the phone has a network again", NETWORK_TIMEOUT) { defaultNetwork() != null }
        }
    }

    /** The id of the default network in `dumpsys connectivity`, or null when there is none (or the dump does not name it). */
    private fun defaultNetwork(): String? {
        val line = shell("dumpsys connectivity").lineSequence().firstOrNull { it.trim().startsWith("Active default network:") }
            ?: return "unknown" // an Android version whose dump has no such line: the wait does not apply
        val value = line.substringAfter(':').trim()
        return value.takeIf { it.isNotEmpty() && !value.equals("none", ignoreCase = true) }
    }

    /** Waits up to [timeout] ms until [condition] holds; fails with [what] otherwise. */
    fun waitFor(what: String, timeout: Long = TIMEOUT, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeout
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) fail("not reached within ${timeout / 1000} s: $what")
            Thread.sleep(POLL)
        }
    }

    /** Saves a screenshot in the test app's external files folder evidence/<group>/<name>.png (the harness smoke tests have no case id). */
    fun screenshot(group: String, name: String) {
        val folder = java.io.File(instrumentation.context.getExternalFilesDir(null), "evidence/$group").also { it.mkdirs() }
        device.takeScreenshot(java.io.File(folder, "$name.png"))
    }

    /** Puts the phone back: airplane mode off, unlocked. Every step is tried; the first failure is thrown after the last one. */
    fun restore() {
        val failures = mutableListOf<Throwable>()
        fun attempt(step: () -> Unit) {
            try {
                step()
            } catch (e: Throwable) {
                failures += e
            }
        }
        attempt { if (isAirplaneModeOn()) setAirplaneMode(false) }
        attempt { unlock() }
        attempt {
            if (lockScreenWasOff) {
                shell("locksettings set-disabled true")
                lockScreenWasOff = false
            }
        }
        failures.firstOrNull()?.let { first ->
            failures.drop(1).forEach(first::addSuppressed)
            throw first
        }
    }

    companion object {
        const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        const val SCHEDULE_EXACT_ALARM = "android.permission.SCHEDULE_EXACT_ALARM"
        const val SETTINGS_PACKAGE = "com.android.settings"
        private const val TIMEOUT = 10_000L
        private const val NETWORK_TIMEOUT = 30_000L
        private const val POLL = 250L

        private val KEYGUARD_DELEGATE_SHOWING = Regex("""KeyguardServiceDelegate\s+showing=true""")

        /** Whether this run turned the phone's lock screen on, which [restore] turns off again. Process-wide: a test ends before the next starts. */
        @Volatile
        private var lockScreenWasOff = false
    }
}

/**
 * A JUnit rule for the tests that lock the phone or turn airplane mode on: after each test, also after a failed one, airplane mode
 * is off and the phone is unlocked, so the next test finds the phone as it was. Use it as `@get:Rule val phone = PhoneState()`.
 */
class PhoneState : ExternalResource() {
    val control = PhoneControl()

    override fun before() {
        // A test that was cut off before its rule could undo anything must not leave the phone changed for this one.
        control.restore()
    }

    override fun after() {
        control.restore()
    }
}

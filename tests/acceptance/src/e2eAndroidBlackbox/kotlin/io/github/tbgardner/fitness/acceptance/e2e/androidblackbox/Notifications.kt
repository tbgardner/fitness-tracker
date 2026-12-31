package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.fail

/**
 * The phone's notifications as a user sees them (PLAN-006/TASK-8): counted from the system's list, found and tapped in the
 * notification shade (also from the lock screen). It reads the app only through the system: nothing of the app is known to it
 * but its package name.
 */
class Notifications(private val phone: PhoneControl = PhoneControl()) {
    private val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private fun shell(command: String): String = device.executeShellCommand(command)

    /** The keys of the notifications that [packageName] has now, from `dumpsys notification` (the same list the shade is drawn from). */
    fun keys(packageName: String): Set<String> {
        val pattern = Regex("""NotificationRecord\([^\n]*? pkg=${Regex.escape(packageName)} [^\n]*?key=([^\s:]+)""")
        return pattern.findAll(shell("dumpsys notification --noredact")).map { it.groupValues[1] }.toSet()
    }

    /** How many notifications [packageName] has now. */
    fun count(packageName: String): Int = keys(packageName).size

    /** Waits until [packageName] has exactly [expected] notifications; fails with the count it has when the wait is over. */
    fun awaitCount(packageName: String, expected: Int, timeout: Long = TIMEOUT) {
        var seen = -1
        val deadline = System.currentTimeMillis() + timeout
        while (true) {
            seen = count(packageName)
            if (seen == expected) return
            if (System.currentTimeMillis() > deadline) fail("$packageName has $seen notification(s) instead of $expected")
            Thread.sleep(POLL)
        }
    }

    /**
     * Pulls the notification shade down and waits for the notification with [text] (its title or text), which stays in the shade
     * until [closeShade] or [tap]. From the lock screen, the shade shows what the lock screen shows. When it isn't there, the shade is
     * closed and pulled down once more, as a user does: on Android 8 the first pull showed nothing while the alert was new (FLC-165).
     */
    fun find(text: String): UiObject2 {
        val inShade = By.pkg(SYSTEM_UI).textContains(text)
        repeat(PULLS) {
            if (!device.openNotification()) fail("the notification shade did not open")
            device.wait(Until.findObject(inShade), TIMEOUT)?.let { return it }
            closeShade()
        }
        fail("no notification shows \"$text\"")
    }

    /** Taps the notification with [text], as a user does, and waits until the shade is gone. */
    fun tap(text: String) {
        find(text).click()
        device.wait(Until.gone(By.pkg(SYSTEM_UI).textContains(text)), TIMEOUT)
        device.waitForIdle()
    }

    /** Closes the shade when it is open. */
    fun closeShade() {
        shell("cmd statusbar collapse")
        device.waitForIdle()
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val TIMEOUT = 10_000L
        const val PULLS = 2
        const val POLL = 250L
    }
}

/**
 * A notification of the test's own (PLAN-006/TASK-8): posted from the test app, with a channel of high importance as the rest alert's
 * ("Rest timer", ARCH-006 D-3), so the harness is proven with something that is not Fiare. A tap on it is counted. Needs the
 * notification permission, which [PhoneControl.givePermissions] gives the test app. [close] removes it.
 */
class OwnNotification(private val title: String, private val text: String = "Posted by the end-to-end test") : AutoCloseable {
    private val context: Context = InstrumentationRegistry.getInstrumentation().context
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val taps = AtomicInteger()
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                taps.incrementAndGet()
            }
        }

    /** The test app's package: the one whose notifications [Notifications.count] counts. */
    val packageName: String get() = context.packageName

    /** How often the notification was tapped. */
    val tapCount: Int get() = taps.get()

    /** Posts the notification (visible on the lock screen, removed by a tap). */
    fun post() {
        val action = "$packageName.OWN_NOTIFICATION_TAPPED"
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "End-to-end test", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val tap = PendingIntent.getBroadcast(
            context,
            0,
            Intent(action).setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Waits until the notification has been tapped [expected] times. */
    fun awaitTaps(expected: Int, timeout: Long = TIMEOUT) {
        val deadline = System.currentTimeMillis() + timeout
        while (taps.get() < expected) {
            if (System.currentTimeMillis() > deadline) fail("the notification was tapped ${taps.get()} time(s) instead of $expected")
            Thread.sleep(POLL)
        }
    }

    override fun close() {
        manager.cancel(ID)
        runCatching { context.unregisterReceiver(receiver) }
    }

    private companion object {
        const val CHANNEL = "fiare-e2e-own"
        const val ID = 4242
        const val TIMEOUT = 10_000L
        const val POLL = 100L
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.Page
import java.util.Collections

/*
 * The browser's notifications and tabs for the rest timer's e2e cases (PLAN-006/TASK-8, TST-006 level e2e): a record of every request
 * for the notification permission and every notification the page shows, the permission given or taken away, and another tab for a
 * while. The web app's address is DevStack.WEB_APP_URL, which [Visitor] opens: nothing here names an address.
 */

/** What the page asked of the browser's notifications: a request for the permission, or a notification it showed. */
data class NotificationEvent(val kind: Kind, val detail: String) {
    enum class Kind { PERMISSION_REQUEST, SHOWN }
}

/**
 * The record of one browser context (every tab in it, also tabs opened later and the ones open now): `Notification.requestPermission`
 * calls, and notifications made with `new Notification(...)` or a service worker's `showNotification`. The page works as before:
 * each call goes on to the browser, so a permission that is given or denied is answered as the browser does.
 */
class NotificationRecord internal constructor(context: BrowserContext) {
    private val events = Collections.synchronizedList(mutableListOf<NotificationEvent>())

    init {
        context.exposeFunction(BINDING) { args ->
            val kind = if (args[0] == "request-permission") NotificationEvent.Kind.PERMISSION_REQUEST else NotificationEvent.Kind.SHOWN
            events += NotificationEvent(kind, args[1].toString())
            ""
        }
        context.addInitScript(SCRIPT)
        context.pages().forEach { it.evaluate(SCRIPT) }
    }

    /** Everything recorded so far, oldest first. */
    fun all(): List<NotificationEvent> = synchronized(events) { events.toList() }

    /** How often a page asked for the notification permission. */
    fun permissionRequests(): Int = all().count { it.kind == NotificationEvent.Kind.PERMISSION_REQUEST }

    /** The titles of the notifications the pages showed, oldest first. */
    fun shownTitles(): List<String> = all().filter { it.kind == NotificationEvent.Kind.SHOWN }.map { it.detail }

    private companion object {
        const val BINDING = "__fiareNotificationRecord"

        /** Idempotent: the init script runs in each new document, `evaluate` in the ones that are open already. */
        val SCRIPT =
            """
            (() => {
              if (window.__fiareNotificationsRecorded) return;
              window.__fiareNotificationsRecorded = true;
              const send = (kind, detail) => { try { window.$BINDING(kind, String(detail)); } catch (e) {} };
              const Original = window.Notification;
              if (Original) {
                const request = Original.requestPermission.bind(Original);
                Original.requestPermission = function (callback) { send('request-permission', ''); return request(callback); };
                class Recorded extends Original {
                  constructor(title, options) { super(title, options); send('shown', title); }
                  static get permission() { return Original.permission; }
                  static get maxActions() { return Original.maxActions; }
                }
                window.Notification = Recorded;
              }
              if (window.ServiceWorkerRegistration) {
                const show = ServiceWorkerRegistration.prototype.showNotification;
                ServiceWorkerRegistration.prototype.showNotification = function (title, options) {
                  send('shown', title);
                  return show.call(this, title, options);
                };
              }
            })();
            """.trimIndent()
    }
}

private val records = java.util.Collections.synchronizedMap(java.util.WeakHashMap<BrowserContext, NotificationRecord>())

/**
 * The record of this visitor's notifications; the same record each time it is asked for, because one browser context takes the
 * recording only once. Ask again after [Visitor.restartInTimeZone], which makes a new browser context.
 */
fun Visitor.recordNotifications(): NotificationRecord = records.getOrPut(context) { NotificationRecord(context) }

/**
 * Gives the web app the notification permission, as if the user had allowed it. It is given for the origin the web app's tab is on
 * (read from the tab, never written here), which every tab of that origin shares.
 */
fun Visitor.allowNotifications() {
    val origin = page.evaluate("location.origin") as String
    context.grantPermissions(listOf("notifications"), BrowserContext.GrantPermissionsOptions().setOrigin(origin))
}

/** Takes the permissions away again: the page sees `denied` or `default` as a browser without the user's answer does. */
fun Visitor.resetNotificationPermission() = context.clearPermissions()

/**
 * The notification permission the browser has given the page now: `granted`, `denied` or `prompt`. Read from the permissions API, not
 * from `Notification.permission`, which headless Chromium keeps at `denied` also for a permission that is given.
 */
fun Visitor.notificationPermission(): String =
    page.evaluate("async () => (await navigator.permissions.query({ name: 'notifications' })).state") as String

/**
 * Shows a notification of the test's own from the page (`new Notification(title)`), which a test uses to prove the record and the
 * permission without the rest timer. Fails when the page cannot show it.
 */
fun Visitor.showOwnNotification(title: String) {
    page.evaluate("title => { new Notification(title); }", title)
}

/**
 * The visitor goes to another tab for [millis] ms: it opens a new tab in the same browser, brings it to the front, waits there (the
 * web app's tab is behind it) and closes it, and the web app's tab is in front again when this returns. The time is the browser's
 * own clock, as a user's time away is. Returns the web app's `document.visibilityState` as it was read while away.
 */
fun Visitor.stayInOtherTab(millis: Long): String {
    val away = page
    val other: Page = context.newPage()
    try {
        other.navigate("about:blank")
        other.bringToFront()
        val whileAway = away.evaluate("document.visibilityState") as String
        other.waitForTimeout(millis.toDouble())
        return whileAway
    } finally {
        other.close()
        away.bringToFront()
    }
}

package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.Request
import com.microsoft.playwright.Response
import java.util.Collections

/*
 * Support for the cases of PLAN-007 (TST-007 e2e, ARCH-007 D-7): a browser tab that keeps the list of pages it went through, the
 * requests of each page and what each page drew. "Not shown on the way" and "at any moment" are asserted on this list.
 */

/**
 * One page a tab went through: a redirect's answer, a document or a change of address inside the document. [drew] holds each text the
 * page showed, once, in the order it appeared: the visible text and the accessibility labels. A page that was not shown, such as a
 * redirect's answer, drew nothing.
 */
data class VisitedPage(
    val address: String,
    val status: Int?,
    val location: String?,
    val sameDocument: Boolean,
    val requests: List<LoggedRequest>,
    val drew: List<String>,
) {
    /** True when some text this page drew contains [text]. */
    fun drewText(text: String): Boolean = drew.any { it.contains(text) }
}

/** The pages and requests of one tab, from the moment it is attached (before its first request). */
class TabTrail internal constructor(private val page: Page) {
    private class Entry(val address: String, val sameDocument: Boolean) {
        var status: Int? = null
        var location: String? = null
        val requests = mutableListOf<LoggedRequest>()
        val drew = linkedSetOf<String>()
    }

    private val entries = Collections.synchronizedList(mutableListOf<Entry>())

    init {
        // The page calls this from the script below, each time its text changed; the first argument is the address of the document.
        page.exposeFunction(DREW_FUNCTION) { args ->
            val address = args.getOrNull(0)?.toString().orEmpty()
            val lines = args.getOrNull(1)?.toString().orEmpty().split('\n').filter { it.isNotBlank() }
            record(address, lines)
            ""
        }
        page.addInitScript(DREW_SCRIPT)
        page.onRequest { request ->
            if (request.isMainNavigation()) {
                entries += Entry(request.url(), sameDocument = false)
            } else {
                synchronized(entries) { entries.lastOrNull()?.requests?.add(LoggedRequest(request.method(), request.url(), null)) }
            }
        }
        page.onResponse { response -> answered(response) }
        page.onFrameNavigated { frame ->
            if (frame == page.mainFrame()) {
                synchronized(entries) {
                    // A change of address inside the document (history.pushState): no request started it.
                    if (entries.lastOrNull()?.address?.withoutFragment() != frame.url().withoutFragment()) {
                        entries += Entry(frame.url(), sameDocument = true)
                    }
                }
            }
        }
        // With JavaScript off the script above does not run: what the document holds is read once it is parsed.
        page.onDOMContentLoaded { loaded ->
            val text = runCatching { loaded.locator("body").innerText() }.getOrNull().orEmpty()
            record(loaded.url(), text.lines().filter { it.isNotBlank() })
        }
    }

    private fun Request.isMainNavigation(): Boolean = runCatching { isNavigationRequest && frame() == page.mainFrame() }.getOrDefault(false)

    private fun answered(response: Response) {
        val request = response.request()
        synchronized(entries) {
            if (request.isMainNavigation()) {
                entries.lastOrNull { it.status == null && it.address == response.url() }?.let {
                    it.status = response.status()
                    it.location = response.headers()["location"]
                }
            } else {
                val entry = entries.lastOrNull { e -> e.requests.any { it.status == null && it.url == response.url() } } ?: return
                val i = entry.requests.indexOfLast { it.status == null && it.url == response.url() && it.method == request.method() }
                if (i >= 0) entry.requests[i] = entry.requests[i].copy(status = response.status())
            }
        }
    }

    private fun record(address: String, lines: List<String>) {
        synchronized(entries) {
            val entry = entries.lastOrNull { it.address.withoutFragment() == address.withoutFragment() } ?: entries.lastOrNull() ?: return
            entry.drew += lines.map { it.trim() }
        }
    }

    /** The pages the tab went through so far, oldest first, with what each drew. */
    fun pages(): List<VisitedPage> {
        // Playwright hands out what the page reported only while one of its calls runs.
        runCatching { page.waitForTimeout(150.0) }
        return synchronized(entries) {
            entries.map { VisitedPage(it.address, it.status, it.location, it.sameDocument, it.requests.toList(), it.drew.toList()) }
        }
    }

    /** The addresses of [pages], in order. */
    fun addresses(): List<String> = pages().map { it.address }

    private fun String.withoutFragment(): String = substringBefore('#')

    private companion object {
        const val DREW_FUNCTION = "__tabDrew"

        // Collects the visible text and the accessibility labels of the page, each once, after every change of the document. The web app
        // keeps its accessibility tree in the open shadow root of <body>, so every open shadow root is read and watched too.
        val DREW_SCRIPT =
            """
            (() => {
              if (window.top !== window || typeof window.$DREW_FUNCTION !== 'function') return;
              const seen = new Set();
              const watched = new WeakSet();
              let timer = null;
              const labelOf = (e) => (e.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim();
              const inShadow = (root, lines) => {
                for (const e of root.querySelectorAll('*')) {
                  if (['STYLE', 'SCRIPT', 'NOSCRIPT'].includes(e.tagName)) continue;
                  lines.push(labelOf(e));
                  for (const n of e.childNodes) if (n.nodeType === 3) lines.push(n.textContent.replace(/\s+/g, ' ').trim());
                }
              };
              const read = (root, lines, light) => {
                if (light) {
                  for (const line of (root.innerText || '').split('\n')) lines.push(line.trim());
                } else {
                  inShadow(root, lines);
                }
                root.querySelectorAll('[aria-label]').forEach((e) => lines.push(labelOf(e)));
                for (const e of root.querySelectorAll('*')) {
                  if (e.shadowRoot) {
                    watch(e.shadowRoot);
                    read(e.shadowRoot, lines, false);
                  }
                }
              };
              const watch = (root) => {
                if (watched.has(root)) return;
                watched.add(root);
                new MutationObserver(schedule).observe(root, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: ['aria-label'] });
              };
              const collect = () => {
                timer = null;
                const root = document.body || document.documentElement;
                if (!root) return;
                const lines = [];
                read(document.documentElement, lines, true);
                const fresh = lines.filter((t) => t && !seen.has(t));
                if (fresh.length === 0) return;
                fresh.forEach((t) => seen.add(t));
                window.$DREW_FUNCTION(location.href, fresh.join('\n'));
              };
              function schedule() { if (timer === null) timer = setTimeout(collect, 40); }
              watch(document);
              // A shadow root that is attached later has no change to report: look again now and then.
              setInterval(schedule, 250);
              schedule();
            })();
            """.trimIndent()
    }
}

/** One browser tab of a visitor: its page, the log of its requests and the trail of the pages it went through. */
class Tab internal constructor(val page: Page) {
    internal val log: RequestLog
    val trail: TabTrail

    init {
        // Both are attached before the first request.
        trail = TabTrail(page)
        log = RequestLog(page)
    }

    /** The requests the tab made, from its first load. */
    fun requestLog(): RequestLog = log

    /** The pages the tab went through, with what each drew ([TabTrail.pages]). */
    fun pages(): List<VisitedPage> = trail.pages()

    /** What the tab's page shows now, as the JavaScript of the page reads it: the time in milliseconds since 1970 (the page's clock). */
    fun clockNow(): Long = (page.evaluate("Date.now()") as Number).toLong()

    /** Closes the tab. */
    fun close() = page.close()
}

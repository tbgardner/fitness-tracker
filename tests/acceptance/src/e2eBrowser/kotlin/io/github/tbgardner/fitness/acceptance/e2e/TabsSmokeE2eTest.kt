package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.waitUntil
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Smoke test of the browser e2e harness for PLAN-007 (PLAN-007/TASK-3, no case id): the app's address, the page's clock, a second tab,
 * a new browser process on the same profile folder, JavaScript off, and the list of pages and requests of a tab with what each page
 * drew. It proves the helpers work on the stand-in and on dev; it asserts no product behaviour of a case, so it does not check
 * whether the login is remembered.
 */
class TabsSmokeE2eTest {
    @Test
    fun `smoke the browser harness logs in, moves the clock, opens a second tab, restarts the browser and turns JavaScript off`() =
        e2eTest("tabs-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("tabs-smoke")
            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.screenshot("signed-in")

            // The tab's trail: the page of the app's address, answered, and what it drew (the signed-in screen)
            val first = visitor.tab
            val appPage = first.pages().first()
            assertAnswered(appPage.status, "the app's address is answered")
            assertTrue(appPage.address.startsWith(DevStack.APP_URL), "the first page is at the app's address (${appPage.address})")
            assertTrue(first.pages().any { it.drewText("Profile") }, "a page of the tab drew the navigation entry \"Profile\"")
            assertTrue(first.pages().flatMap { it.requests }.any { it.isApiRequest() }, "the log-in's API requests are listed")

            // The clock: 3 days on, in the page, in a page loaded later and in a new tab
            val before = Instant.now()
            visitor.passDays(3)
            assertShifted(first.clockNow(), before, "the open page")
            visitor.page.reload()
            assertShifted(first.clockNow(), before, "the reloaded page")

            // Both tabs share local storage; each has its own session storage
            visitor.page.evaluate("() => { localStorage.setItem('tabs-smoke', 'kept'); sessionStorage.setItem('tabs-smoke', 'tab') }")
            val second = visitor.openTab()
            assertEquals(2, visitor.tabs.size, "two tabs are open")
            assertShifted(second.clockNow(), before, "the second tab")
            assertEquals("kept", second.page.evaluate("localStorage.getItem('tabs-smoke')"), "local storage is shared by the tabs")
            assertNull(second.page.evaluate("sessionStorage.getItem('tabs-smoke')"), "session storage is the tab's own")
            visitor.waitUntil("the second tab's page drew something") { second.pages().any { it.drew.isNotEmpty() } }
            assertAnswered(second.pages().first().status, "the second tab's page is answered")
            visitor.useTab(second)
            visitor.screenshot("second-tab")
            second.close()
            assertEquals(1, visitor.tabs.size, "the closed tab is no longer listed")
            visitor.useTab(first)

            // A new browser process on the same profile folder: local storage stays, session storage and the tabs are gone, the clock stays
            val oldPage = first.page
            val restarted = visitor.restartBrowser()
            assertTrue(oldPage.isClosed, "the old browser's page is gone")
            assertEquals(1, visitor.tabs.size, "one tab is open in the new browser")
            assertEquals("kept", restarted.page.evaluate("localStorage.getItem('tabs-smoke')"), "local storage stays")
            assertNull(restarted.page.evaluate("sessionStorage.getItem('tabs-smoke')"), "session storage does not")
            assertShifted(restarted.clockNow(), before, "the new browser")
            assertAnswered(restarted.pages().first().status, "the new browser's page is answered")
            visitor.screenshot("restarted")

            // JavaScript off: the page is answered and no script is loaded, so nothing is drawn by it and no API request is made
            val withoutScripts = visitor.restartBrowser(javaScript = false)
            assertEquals("kept", withoutScripts.page.evaluate("localStorage.getItem('tabs-smoke')"), "the same profile is used")
            val pages = withoutScripts.pages()
            assertAnswered(pages.first().status, "the page is answered with JavaScript off")
            val loaded = pages.flatMap { it.requests }
            assertTrue(
                loaded.none {
                    it.url.substringBefore('?').let { u -> u.endsWith(".js") || u.endsWith(".wasm") }
                },
                "no script is loaded: $loaded",
            )
            assertTrue(loaded.none { it.isApiRequest() }, "no API request is made")
            visitor.screenshot("javascript-off")
            visitor.restartBrowser()
            visitor.waitUntil("the page draws again, JavaScript being on after the next restart") {
                visitor.tab.pages().any { it.drew.isNotEmpty() }
            }
        }

    /** 200, or 304: a browser that asks again for a page it holds gets "not modified" (WebKit does, FLC-163). */
    private fun assertAnswered(status: Int?, what: String) = assertTrue(status in setOf(200, 304), "$what (status $status)")

    private fun assertShifted(pageNow: Long, before: Instant, what: String) {
        val moved = Duration.ofMillis(pageNow - before.toEpochMilli())
        assertTrue(moved >= Duration.ofDays(3) && moved < Duration.ofDays(3).plusMinutes(5), "$what shows a time 3 days on (moved $moved)")
    }
}
